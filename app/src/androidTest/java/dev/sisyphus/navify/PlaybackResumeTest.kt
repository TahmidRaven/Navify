package dev.sisyphus.navify

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.RecordedRequest

@UnstableApi
class PlaybackResumeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val owner = "b".repeat(64)
    private val tracks = (0..2).map { ResumeTrack(owner, Song("resume-$it", "Audio $it", "Fixture", duration = 7200)) }
    private fun item(track: ResumeTrack) = MediaItem.Builder().setMediaId(track.song.id)
        .setUri("https://example.invalid/stream?token=fixture-secret")
        .setMediaMetadata(MediaMetadata.Builder().setTitle(track.song.title).setArtist(track.song.artist)
            .setArtworkUri(android.net.Uri.parse("https://example.invalid/art?token=fixture-secret"))
            .setExtras(Bundle().apply {
                putInt("duration_seconds", track.song.duration)
                putString(PlaybackListeningTracker.OWNER_EXTRA, track.owner)
            }).build()).build()

    @Test fun serviceRecorderSurvivesPlayerRecreationAndRestoresPausedWithoutFetchingAudio() = runBlocking {
        val namespace = "resume-test-${System.nanoTime()}"
        val store = PlaybackResumeStore(context, namespace)
        withContext(Dispatchers.Main) {
            var player = ExoPlayer.Builder(context).build()
            var recorder = PlaybackResumeRecorder(player, store)
            try {
                player.setMediaItems(tracks.map(::item), 1, 3_661_123)
                player.shuffleModeEnabled = true
                player.repeatMode = Player.REPEAT_MODE_ALL
                // Events and the periodic sampler are independent of any Activity/tickPosition.
                kotlinx.coroutines.delay(100)
                recorder.release(); player.release()
                val saved = PlaybackResumeStore(context, namespace).load()!!
                assertEquals(1, saved.index)
                assertEquals(3_661_123L, saved.positionMs)
                assertTrue(saved.shuffle)
                assertEquals(Player.REPEAT_MODE_ALL, saved.repeatMode)
                val values = context.getSharedPreferences(namespace, 0).all.toString()
                assertFalse(values.contains("fixture-secret"))
                assertFalse(values.contains("example.invalid"))

                player = ExoPlayer.Builder(context).build()
                recorder = PlaybackResumeRecorder(player, PlaybackResumeStore(context, namespace))
                assertNotNull("Empty service startup must preserve the checkpoint", store.load())
                assertTrue(restorePlaybackCheckpoint(player, saved, { true }, ::item))
                assertEquals(3, player.mediaItemCount)
                assertEquals("resume-1", player.currentMediaItem!!.mediaId)
                assertEquals(3_661_123L, player.currentPosition)
                assertTrue(player.shuffleModeEnabled)
                assertEquals(Player.REPEAT_MODE_ALL, player.repeatMode)
                assertFalse(player.playWhenReady)
                assertEquals(Player.STATE_IDLE, player.playbackState)

                player.clearMediaItems()
                kotlinx.coroutines.delay(100)
                assertNull("Explicitly clearing the queue must clear resumption", store.load())
            } finally { recorder.release(); player.release(); store.clear() }
        }
    }

    @Test fun restoreNeverOverwritesLiveSelectionOrPartiallyResolvableQueue() = runBlocking {
        val checkpoint = PlaybackCheckpoint(tracks, 1, 999, false, Player.REPEAT_MODE_ONE)
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            try {
                assertFalse(restorePlaybackCheckpoint(player, checkpoint, { true }) {
                    if (it == tracks[1]) null else item(it)
                })
                assertEquals(0, player.mediaItemCount)
                var valid = true
                assertFalse(restorePlaybackCheckpoint(player, checkpoint, { valid }) {
                    valid = false // Simulates logout/new playback while resolution is suspended.
                    item(it)
                })
                assertEquals(0, player.mediaItemCount)
                player.setMediaItem(item(tracks[2]))
                assertFalse(restorePlaybackCheckpoint(player, checkpoint, { true }, ::item))
                assertEquals("resume-2", player.currentMediaItem!!.mediaId)
            } finally { player.release() }
        }
    }

    @Test fun corruptStateIsIgnoredAndExplicitClearSurvivesStoreReopen() {
        val namespace = "resume-corrupt-${System.nanoTime()}"
        val store = PlaybackResumeStore(context, namespace)
        try {
            context.getSharedPreferences(namespace, 0).edit().putString("queue", "broken").commit()
            assertNull(store.load())
            store.save(PlaybackCheckpoint(tracks, 0, 12, false, 0))
            assertNotNull(PlaybackResumeStore(context, namespace).load())
            store.clear()
            assertNull(PlaybackResumeStore(context, namespace).load())
        } finally { store.clear() }
    }

    @Test fun onlineResumeRequiresOriginalLoginAndOfflineItemsNeverFallBackToStreaming() {
        val account = Account("https://example.invalid/", "fixture-user", "fixture-password")
        val client = NavidromeApi(account)
        val online = ResumeTrack(client.ownerKey, tracks[0].song)
        assertNull(online.streamingItem(null)) // Session-only credentials disappeared with the process.
        assertNull(online.streamingItem(NavidromeApi(account.copy(username = "another-user"))))
        assertNull(online.streamingItem(NavidromeApi(account.copy(server = "https://another.invalid/"))))
        val restored = online.streamingItem(client)!!
        assertEquals(online.song, restored.song())
        assertEquals(client.ownerKey, restored.mediaMetadata.extras!!.getString(PlaybackListeningTracker.OWNER_EXTRA))
        val offline = online.copy(song = online.song.copy(offlineKey = offlineKey(client.ownerKey, online.song.id)))
        assertNull(offline.streamingItem(client))
    }

    @Test fun progressIsSampledWithoutAnyUiOrShutdownCallback() = runBlocking {
        val namespace = "resume-sampling-${System.nanoTime()}"
        val store = PlaybackResumeStore(context, namespace)
        val rate = 8000
        val size = rate * 2 * 15
        val audio = File(context.cacheDir, "$namespace.wav")
        audio.writeBytes(ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(size); put(ByteArray(size))
        }.array())
        try {
            withContext(Dispatchers.Main) {
                val player = ExoPlayer.Builder(context).build()
                val recorder = PlaybackResumeRecorder(player, store)
                try {
                    player.setMediaItem(item(tracks[0]).buildUpon().setUri(android.net.Uri.fromFile(audio)).build())
                    player.prepare(); player.play()
                    kotlinx.coroutines.withTimeout(15_000) {
                        while ((store.load()?.positionMs ?: 0) < 4000) kotlinx.coroutines.delay(100)
                    }
                    player.pause(); player.seekTo(8000)
                    kotlinx.coroutines.withTimeout(5000) {
                        while (store.load()?.positionMs != 8000L) kotlinx.coroutines.delay(50)
                    }
                    assertEquals(8000L, store.load()!!.positionMs)
                } finally { recorder.release(); player.release() }
            }
        } finally { store.clear(); audio.delete() }
    }

    @Test fun sessionOnlyQueueWaitsForMatchingSignInThenViewModelRestoresItPaused() = runBlocking {
        MockWebServer().use { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = MockResponse().setBody(
                    """{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
            }
            server.start()
            val account = Account(server.url("/").toString(), "resume-user", "resume-password")
            val song = Song("session-restore", "Session audio", "Fixture", duration = 7200)
            val store = PlaybackResumeStore(context)
            val viewModels = androidx.lifecycle.ViewModelStore()
            var controller: androidx.media3.session.MediaController? = null
            try {
                AccountVault(context).clear()
                val future = withContext(Dispatchers.Main) {
                    androidx.media3.session.MediaController.Builder(context, androidx.media3.session.SessionToken(context,
                        android.content.ComponentName(context, PlaybackService::class.java))).buildAsync()
                }
                val player = future.get(15, java.util.concurrent.TimeUnit.SECONDS)
                controller = player
                withContext(Dispatchers.Main) { player.stop(); player.clearMediaItems(); kotlinx.coroutines.delay(100) }
                store.save(PlaybackCheckpoint(listOf(ResumeTrack(offlineOwner(account), song)), 0, 3_661_123, false, 0))
                val model = withContext(Dispatchers.Main) {
                    MusicViewModel(context.applicationContext as android.app.Application).also { viewModels.put("resume", it) }
                }
                suspend fun await(condition: () -> Boolean) = kotlinx.coroutines.withTimeout(15_000) {
                    while (!condition()) kotlinx.coroutines.delay(50)
                }
                await { !model.library.value.connecting }
                assertNull(model.playback.value.song)
                withContext(Dispatchers.Main) { model.connect(account.copy(username = "another-user"), false) }
                await { model.library.value.account?.username == "another-user" }
                assertNull(model.playback.value.song)
                withContext(Dispatchers.Main) { model.connect(account, false) }
                // MediaController can deliver metadata before the remote seek acknowledgement.
                // Wait for the whole restored state, not only the first track-title event.
                await {
                    val restored = model.playback.value
                    restored.song?.id == song.id && restored.positionMs == 3_661_123L
                }
                assertEquals(3_661_123L, model.playback.value.positionMs)
                assertFalse(model.playback.value.wantsPlayback)
                withContext(Dispatchers.Main) {
                    model.seekBy(HOLD_SEEK_STEP_MS)
                    model.seekBy(HOLD_SEEK_STEP_MS)
                }
                await { model.playback.value.positionMs == 3_665_123L }
                assertFalse(model.playback.value.wantsPlayback)
                withContext(Dispatchers.Main) { model.seekBy(-2 * HOLD_SEEK_STEP_MS) }
                await { model.playback.value.positionMs == 3_661_123L }
                assertNull(AccountVault(context).load())
                while (true) {
                    val request = server.takeRequest(100, java.util.concurrent.TimeUnit.MILLISECONDS) ?: break
                    assertFalse("Restoring must not fetch audio", request.path.orEmpty().contains("/stream"))
                }
                withContext(Dispatchers.Main) { model.logout() }
                await { model.library.value.account == null && !model.library.value.connecting }
                assertNull(store.load())
            } finally {
                withContext(Dispatchers.Main) { viewModels.clear(); controller?.run { stop(); clearMediaItems(); release() } }
                store.clear(); AccountVault(context).clear()
            }
        }
    }
}
