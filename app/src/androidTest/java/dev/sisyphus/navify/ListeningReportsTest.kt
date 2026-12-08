package dev.sisyphus.navify

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.*
import org.junit.Test

@UnstableApi
class ListeningReportsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val ok get() = MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}""")
    private fun account(server: MockWebServer, user: String = "fixture-user") = Account(server.url("/").toString(), user, "fixture-password")
    private fun event(account: Account, id: String = "visit-1") = ListeningEvent(id, offlineOwner(account), "fixture-song", 1_700_000_000_123)

    @Test fun outboxSurvivesReopenRetriesOriginalTimeAndDoesNotResendAcknowledgedVisits() = runBlocking {
        val namespace = "listening-test-${System.nanoTime()}"
        MockWebServer().use { server ->
            val account = account(server); val listen = event(account)
            var reports = ListeningReports(context, namespace, false) { null }
            try {
                reports.signedIn(account); reports.enqueue(listen)
                server.enqueue(MockResponse().setResponseCode(503))
                assertTrue(reports.sync())
                assertEquals(1, reports.state.value.pending); assertEquals(0, reports.state.value.submitted)
                val first = server.takeRequest().requestUrl!!
                reports.releaseForTest()
                reports = ListeningReports(context, namespace, false) { account }
                server.enqueue(ok)
                assertFalse(reports.sync())
                val retry = server.takeRequest().requestUrl!!
                assertEquals(first.queryParameter("time"), retry.queryParameter("time"))
                assertEquals("1700000000123", retry.queryParameter("time"))
                assertEquals(0, reports.state.value.pending); assertEquals(1, reports.state.value.submitted)
                reports.enqueue(listen); reports.sync()
                assertEquals(2, server.requestCount)
                val files = context.databaseList().filter { it.startsWith(namespace) }.map { context.getDatabasePath(it) }
                files.forEach { file ->
                    val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
                    listOf("fixture-password", "fixture-user", "/rest/scrobble", server.url("/").toString()).forEach {
                        assertFalse("Outbox must not persist authentication or server URLs", bytes.contains(it))
                    }
                }
            } finally { reports.releaseForTest() }
        }
    }

    @Test fun anotherAccountAndExplicitLogoutCannotSubmitQueuedPlays() = runBlocking {
        MockWebServer().use { server ->
            val a = account(server, "account-a"); val b = account(server, "account-b")
            val reports = ListeningReports(context, "listening-account-${System.nanoTime()}", false) { a }
            try {
                reports.enqueue(event(a)); reports.signedIn(b)
                assertFalse(reports.sync()); assertEquals(0, server.requestCount)
                reports.signedIn(a); reports.signedOut()
                assertFalse(reports.sync()); assertEquals(0, server.requestCount)
                reports.signedIn(a); server.enqueue(ok)
                assertFalse(reports.sync()); assertEquals(1, server.requestCount)
                assertEquals("account-a", server.takeRequest().requestUrl!!.queryParameter("u"))
            } finally { reports.releaseForTest() }
        }
    }

    @Test fun disablingIsPersistentAndClearPendingDoesNotSubmitAnything() = runBlocking {
        MockWebServer().use { server ->
            val a = account(server); val namespace = "listening-disable-${System.nanoTime()}"
            var reports = ListeningReports(context, namespace, false) { a }
            try {
                reports.enqueue(event(a)); reports.setEnabled(false)
                reports.enqueue(event(a, "visit-2")); assertFalse(reports.sync())
                assertEquals(1, reports.state.value.pending); assertEquals(0, server.requestCount)
                reports.clearPending()
                withTimeout(5_000) { reports.state.first { it.pending == 0 } }
                reports.releaseForTest(); reports = ListeningReports(context, namespace, false) { a }
                assertFalse(reports.enabled); assertFalse(reports.sync()); assertEquals(0, server.requestCount)
            } finally { reports.releaseForTest() }
        }
    }

    @Test fun actualPlaybackServiceReportsAQualifiedLocalListenWithActivityStoppedAndDisplayOff() = runBlocking {
        MockWebServer().use { server ->
            val online = AtomicBoolean(false)
            val accepted = AtomicInteger()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = if (online.get()) {
                    accepted.incrementAndGet(); ok
                } else MockResponse().setResponseCode(503)
            }
            val account = account(server); val reports = ListeningReports.get(context)
            val originalEnabled = reports.enabled
            reports.setEnabled(true); reports.signedIn(account)
            val file = File(context.cacheDir, "listening-fixture-${System.nanoTime()}.wav").apply { writeBytes(wav()) }
            val scenario = ActivityScenario.launch(PlaybackTestActivity::class.java)
            var player: MediaController? = null
            try {
                lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
                instrumentation.runOnMainSync { future = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync() }
                val controller = future.get(15, TimeUnit.SECONDS); player = controller
                val before = System.currentTimeMillis()
                instrumentation.runOnMainSync {
                    controller.repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
                    controller.setMediaItem(MediaItem.Builder().setMediaId("fixture-song").setUri(Uri.fromFile(file))
                        .setMediaMetadata(MediaMetadata.Builder().setTitle("Listening fixture").setExtras(Bundle().apply {
                            putInt("duration_seconds", 34); putString(PlaybackListeningTracker.OWNER_EXTRA, offlineOwner(account))
                        }).build()).build())
                    controller.prepare(); controller.play()
                }
                scenario.moveToState(Lifecycle.State.CREATED)
                shell("input keyevent 223")
                assertFalse(context.getSystemService(PowerManager::class.java).isInteractive)
                val request = server.takeRequest(40, TimeUnit.SECONDS) ?: throw AssertionError("Service must report a qualified listen without UI ticking")
                assertEquals("/rest/scrobble.view", request.requestUrl!!.encodedPath)
                assertEquals("fixture-song", request.requestUrl!!.queryParameter("id"))
                assertEquals("true", request.requestUrl!!.queryParameter("submission"))
                assertTrue(request.requestUrl!!.queryParameter("time")!!.toLong() in before..System.currentTimeMillis())
                instrumentation.runOnMainSync { controller.pause() }
                withTimeout(5_000) { reports.state.first { it.pending > 0 && it.message != null } }
                // A local/cache listen survives a server outage. Retry while the UI/display
                // remain stopped and preserve the first request's original start timestamp.
                online.set(true)
                reports.requestSync()
                reports.sync()
                val retry = server.takeRequest(10, TimeUnit.SECONDS) ?: throw AssertionError("Pending play must sync after the mock server recovers")
                assertEquals(request.requestUrl!!.queryParameter("time"), retry.requestUrl!!.queryParameter("time"))
                reports.sync()
                assertEquals("A qualified queue visit must be accepted exactly once after recovery", 1, accepted.get())
            } finally {
                shell("input keyevent 224"); shell("wm dismiss-keyguard")
                instrumentation.runOnMainSync { player?.run { stop(); clearMediaItems(); release() } }
                reports.signedOut(); reports.setEnabled(originalEnabled)
                scenario.close(); file.delete()
            }
        }
    }

    private fun shell(command: String) { ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() } }
    private fun wav(): ByteArray {
        val size = 8_000 * 2 * 34
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(8_000); putInt(16_000); putShort(2); putShort(16); put("data".toByteArray()); putInt(size); put(ByteArray(size))
        }.array()
    }
}
