package dev.sisyphus.navify

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import android.content.ComponentName
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Collections
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Run on an emulator/test install. Never reads or modifies a real music library. */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class BackgroundPlaybackTest {
    @Test fun nativeQueueAdvancesTwiceWithActivityStopped() = verifyQueue(shuffle = false)

    @Test fun nativeShuffleTraversesWholeQueueWithActivityStopped() = verifyQueue(shuffle = true)

    private fun verifyQueue(shuffle: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val files = (0..2).map { index ->
            File(context.cacheDir, "navify-silence-${System.nanoTime()}-$index.wav").also { it.writeBytes(silentWav()) }
        }
        val scenario = ActivityScenario.launch(PlaybackTestActivity::class.java)
        var future: ListenableFuture<MediaController>? = null
        var controller: MediaController? = null
        var screenSlept = false
        try {
            instrumentation.runOnMainSync {
                future = MediaController.Builder(context, SessionToken(context,
                    ComponentName(context, PlaybackService::class.java))).buildAsync()
            }
            val player = future!!.get(15, TimeUnit.SECONDS)
            controller = player
            val transitions = CountDownLatch(2)
            val activityStopped = AtomicBoolean(false)
            val played = Collections.synchronizedSet(mutableSetOf<String>())
            instrumentation.runOnMainSync {
                player.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        mediaItem?.mediaId?.let { played.add(it) }
                        if (activityStopped.get() && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) transitions.countDown()
                    }
                })
                player.shuffleModeEnabled = shuffle
                player.setMediaItems(files.mapIndexed { index, file ->
                    MediaItem.Builder().setMediaId("background-test-$index").setUri(Uri.fromFile(file))
                        .setMediaMetadata(MediaMetadata.Builder().setTitle("Silent test ${index + 1}").build()).build()
                })
                player.prepare()
                player.play()
            }
            // Stop the UI lifecycle without terminating the foreground media service.
            scenario.moveToState(Lifecycle.State.CREATED)
            assertEquals(Lifecycle.State.CREATED, scenario.state)
            shell("input keyevent 223") // KEYCODE_SLEEP, only on the owned test emulator
            screenSlept = true
            val power = context.getSystemService(PowerManager::class.java)
            val deadline = SystemClock.uptimeMillis() + 2_000
            while (power.isInteractive && SystemClock.uptimeMillis() < deadline) Thread.sleep(50)
            assertFalse("The emulator display must be off during the queue test", power.isInteractive)
            instrumentation.runOnMainSync {
                assertTrue("Switching the display off must not cancel playback intent", player.playWhenReady)
                // Reset position after lifecycle/screen setup so slow emulator setup
                // cannot accidentally count transitions that happened beforehand.
                val first = player.currentTimeline.getFirstWindowIndex(shuffle)
                player.seekToDefaultPosition(first)
                played.clear()
                played.add(player.getMediaItemAt(first).mediaId)
                activityStopped.set(true)
            }
            assertTrue("The native queue must advance across two tracks while the activity is stopped",
                transitions.await(15, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                if (!shuffle) assertEquals(2, player.currentMediaItemIndex)
                assertNull(player.playerError)
            }
            assertEquals(setOf("background-test-0", "background-test-1", "background-test-2"), played.toSet())
        } finally {
            if (screenSlept) {
                shell("input keyevent 224") // KEYCODE_WAKEUP
                shell("wm dismiss-keyguard")
            }
            instrumentation.runOnMainSync { controller?.run { stop(); clearMediaItems(); release() } }
            scenario.close()
            files.forEach { it.delete() }
        }
    }

    private fun shell(command: String) {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }

    private fun silentWav(): ByteArray {
        val rate = 8_000
        val size = rate * 2 * 2 // two seconds, mono PCM16, deliberately silent
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + size); put("WAVEfmt ".toByteArray())
            putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(size)
            put(ByteArray(size))
        }.array()
    }
}
