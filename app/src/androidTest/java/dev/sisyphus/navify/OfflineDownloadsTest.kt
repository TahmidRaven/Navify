package dev.sisyphus.navify

import android.content.ComponentName
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.offline.Download
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Owned emulator only. All network data comes from a loopback mock server. */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class OfflineDownloadsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(message: String, condition: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(40)
        while (System.nanoTime() < end) { if (condition()) return; Thread.sleep(100) }
        fail(message)
    }
    private fun server(bytes: ByteArray, sawRange: AtomicBoolean = AtomicBoolean(), slow: Boolean = false): MockWebServer = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.requestUrl?.encodedPath != "/rest/stream.view") return MockResponse().setResponseCode(404)
                val start = request.getHeader("Range")?.substringAfter("bytes=")?.substringBefore('-')?.toIntOrNull() ?: 0
                if (start > 0) sawRange.set(true)
                return MockResponse().setResponseCode(if (start > 0) 206 else 200)
                    .setHeader("Content-Type", "audio/wav").setHeader("Accept-Ranges", "bytes")
                    .apply { if (start > 0) setHeader("Content-Range", "bytes $start-${bytes.size - 1}/${bytes.size}") }
                    .setBody(Buffer().write(bytes, start, bytes.size - start))
                    .apply { if (slow) throttleBody(256 * 1024, 150, TimeUnit.MILLISECONDS) }
            }
        }
        start()
    }
    private fun read(store: OfflineLibrary, key: String): ByteArray {
        val source = store.offlineDataSource().createDataSource()
        try {
            source.open(DataSpec.Builder().setUri("navify-offline://audio/$key").setKey(key).build())
            val out = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
            while (true) { val count = source.read(buffer, 0, buffer.size); if (count == -1) break; out.write(buffer, 0, count) }
            return out.toByteArray()
        } finally { source.close() }
    }

    @Test fun completedDownloadReopensWithoutLoginOrServerAndNeverPersistsAuthentication() {
        val bytes = wav()
        val server = server(bytes)
        val namespace = "offline-test-${System.nanoTime()}"
        val account = Account(server.url("/").toString(), "fixture-user", "fixture-password")
        val track = OfflineTrack(offlineOwner(account), Song("restart", "Offline track", "Fixture artist", duration = 2))
        var store: OfflineLibrary? = null
        try {
            main { store = OfflineLibrary(context, namespace) { null }; store!!.signedIn(account); store!!.configure(false); store!!.manager.addDownload(store!!.request(track)); store!!.manager.resumeDownloads() }
            await("Mock audio must download completely") { store!!.manager.downloadIndex.getDownload(track.key)?.state == Download.STATE_COMPLETED }
            server.shutdown()
            main { store!!.releaseForTest(); store = OfflineLibrary(context, namespace) { null } }
            await("Reopened local catalog must mark completed audio ready") { store!!.state.value.entries.any { it.track.key == track.key && it.ready } }
            assertArrayEquals(bytes, read(store!!, track.key))
            kotlinx.coroutines.runBlocking {
                val owner = store!!.ownerFor(track.key)
                assertEquals(offlineOwner(account), owner)
                val item = store!!.mediaItem(track.song, track.key, owner)
                assertEquals(offlineOwner(account), item.mediaMetadata.extras!!.getString(PlaybackListeningTracker.OWNER_EXTRA))
                assertNull(store!!.ownerFor("missing-download"))
            }
            val request = store!!.manager.downloadIndex.getDownload(track.key)!!.request
            assertEquals("navify-download", request.uri.scheme)
            assertFalse(request.uri.toString().contains("http"))
            assertEquals(null, request.uri.query)
            val requestText = String(request.data)
            assertFalse(requestText.contains(account.password)); assertFalse(requestText.contains(account.username))
            // Neither Media3's cache redirect metadata nor its SQLite index may retain a signed URI.
            val files = File(context.filesDir, namespace).walkTopDown().filter { it.isFile }.toList() +
                context.databaseList().filter { it.startsWith(namespace) }.map { context.getDatabasePath(it) }
            files.forEach { file ->
                val data = file.readBytes().toString(Charsets.ISO_8859_1)
                assertFalse(file.name, data.contains("fixture-password"))
                assertFalse(file.name, data.contains("fixture-user"))
                assertFalse(file.name, data.contains("/rest/stream.view"))
            }
            main { store!!.manager.removeDownload(track.key) }
            await("Removing a download must delete its cache and index entry") { store!!.manager.downloadIndex.getDownload(track.key) == null }
            assertEquals(0L, store!!.cache.cacheSpace)
        } finally { main { store?.releaseForTest() }; runCatching { server.shutdown() } }
    }

    @Test fun pausedPartialDownloadResumesWithRangeAndIsNeverPlayableBeforeCompletion() {
        val bytes = ByteArray(6 * 1024 * 1024) { (it % 127).toByte() }
        val range = AtomicBoolean()
        val server = server(bytes, range, true)
        val account = Account(server.url("/").toString(), "fixture-user", "fixture-password")
        val track = OfflineTrack(offlineOwner(account), Song("resume", "Resume fixture", "Fixture"))
        lateinit var store: OfflineLibrary
        try {
            main { store = OfflineLibrary(context, "offline-resume-${System.nanoTime()}") { null }; store.signedIn(account); store.configure(false); store.manager.addDownload(store.request(track)); store.manager.resumeDownloads() }
            await("First cache fragment must be committed") { store.cache.cacheSpace >= 2 * 1024 * 1024 }
            main { store.manager.setStopReason(track.key, OfflineLibrary.STOP_USER) }
            await("Partial track must pause") { store.manager.downloadIndex.getDownload(track.key)?.stopReason == OfflineLibrary.STOP_USER }
            assertFalse(store.state.value.entries.any { it.track.key == track.key && it.ready })
            main { store.manager.addDownload(store.request(track)) }
            await("Resume must finish the file") { store.manager.downloadIndex.getDownload(track.key)?.state == Download.STATE_COMPLETED }
            assertTrue("Resuming should request only missing byte ranges", range.get())
            assertArrayEquals(bytes, read(store, track.key))
        } finally { main { store.releaseForTest() }; server.shutdown() }
    }

    @Test fun downloadedQueueAdvancesInActualServiceWithServerStoppedAndAirplaneMode() {
        val bytes = wav()
        val server = server(bytes)
        val account = Account(server.url("/").toString(), "fixture-user", "fixture-password")
        val tracks = (0..2).map { OfflineTrack(offlineOwner(account), Song("offline-$it", "Offline fixture $it", "Fixture", duration = 2)) }
        lateinit var store: OfflineLibrary
        var player: MediaController? = null
        val scenario = ActivityScenario.launch(PlaybackTestActivity::class.java)
        val initialAirplane = android.provider.Settings.Global.getInt(context.contentResolver, "airplane_mode_on", 0)
        try {
            main { store = OfflineLibrary.get(context); store.configure(false) }
            kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    // Exercise the real foreground DownloadService enqueue path, not only the manager.
                    store.download(account, tracks.map { it.song }, "fixture-collection", "Offline fixture collection")
                }
            }
            await("All three mock tracks must download") { tracks.all { store.manager.downloadIndex.getDownload(it.key)?.state == Download.STATE_COMPLETED } }
            await("Collection order must be durable") { store.state.value.collections.any { it.trackKeys == tracks.map { track -> track.key } } }
            server.shutdown()
            // A recreated ViewModel must expose saved login without pinging the stopped server
            // when complete local audio is present. It can start an offline queue immediately.
            AccountVault(context).save(account)
            PlaybackResumeStore(context).save(PlaybackCheckpoint(tracks.map {
                ResumeTrack(it.owner, it.song.copy(offlineKey = it.key))
            }, 1, 500, true, Player.REPEAT_MODE_ONE))
            lateinit var startup: MusicViewModel
            val viewModels = androidx.lifecycle.ViewModelStore()
            main { startup = MusicViewModel(context.applicationContext as android.app.Application); viewModels.put("offline-startup", startup) }
            await("Offline startup must not wait for a server ping") { !startup.library.value.connecting }
            assertNull(startup.library.value.account)
            assertTrue(startup.library.value.savedLoginAvailable)
            assertNull(startup.library.value.error)
            await("Startup must restore the checkpoint using local audio with the server stopped") {
                startup.playback.value.song?.id == tracks[1].song.id
            }
            assertEquals(500L, startup.playback.value.positionMs)
            assertEquals(1, startup.playback.value.queueIndex)
            assertEquals(3, startup.playback.value.queue.size)
            assertTrue(startup.playback.value.shuffle)
            assertEquals(Player.REPEAT_MODE_ONE, startup.playback.value.repeatMode)
            assertFalse(startup.playback.value.wantsPlayback)
            main { viewModels.clear() }
            AccountVault(context).clear()
            shell("cmd connectivity airplane-mode enable")
            assertEquals(1, android.provider.Settings.Global.getInt(context.contentResolver, "airplane_mode_on"))
            lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
            main { future = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync() }
            player = future.get(15, TimeUnit.SECONDS)
            val transitions = CountDownLatch(2)
            val stopped = AtomicBoolean(false)
            main {
                player.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { if (stopped.get() && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) transitions.countDown() }
                })
                player.shuffleModeEnabled = false; player.repeatMode = Player.REPEAT_MODE_OFF
                player.setMediaItems(tracks.map { store.mediaItem(it.song, it.key) }); player.prepare(); player.play()
            }
            scenario.moveToState(Lifecycle.State.CREATED)
            shell("input keyevent 223")
            await("Display must be off") { !context.getSystemService(PowerManager::class.java).isInteractive }
            main { player.seekToDefaultPosition(0); stopped.set(true) }
            assertTrue("Offline queue must advance twice with activity stopped and display off", transitions.await(20, TimeUnit.SECONDS))
            main { assertNull(player.playerError); assertEquals(2, player.currentMediaItemIndex) }
        } finally {
            shell("input keyevent 224"); shell("wm dismiss-keyguard")
            if (initialAirplane == 0) shell("cmd connectivity airplane-mode disable")
            main { player?.run { stop(); clearMediaItems(); release() }; tracks.forEach { store.manager.removeDownload(it.key) };
                store.removeCollection(offlineKey(offlineOwner(account), "playlist:fixture-collection")); store.signedOut(); store.configure(true) }
            scenario.close(); runCatching { server.shutdown() }
        }
    }

    private fun shell(command: String) { ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() } }
    private fun wav(): ByteArray {
        val size = 8_000 * 2 * 2
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8_000); putInt(16_000); putShort(2); putShort(16); put("data".toByteArray()); putInt(size); put(ByteArray(size))
        }.array()
    }
}
