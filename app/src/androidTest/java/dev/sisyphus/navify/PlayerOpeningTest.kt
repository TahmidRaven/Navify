package dev.sisyphus.navify

import android.os.SystemClock
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Choreographer frames, not Compose test-clock/idling wall time. No server/account. */
@RunWith(AndroidJUnit4::class)
class PlayerOpeningTest {
    @androidx.annotation.OptIn(UnstableApi::class)
    @Test fun selectionIsVisibleBeforeQueuePreparation() {
        val scenario = ActivityScenario.launch(PlaybackTestActivity::class.java)
        try {
            scenario.onActivity { activity ->
                val model = ViewModelProvider(activity)[MusicViewModel::class.java]
                val song = Song("pending-fixture", "Selected immediately", "Sample artist", offlineKey = "not-downloaded")
                model.play(listOf(song))
                assertEquals("Selection must not wait for the audio service or download checks", song, model.playback.value.song)
                assertTrue(model.playback.value.buffering)
                model.tickPosition()
                assertEquals("Old controller ticks must not replace the pending selection", song, model.playback.value.song)
                val next = song.copy(id = "newer-request", title = "Latest tap wins")
                model.play(listOf(next))
                assertEquals(next, model.playback.value.song)
                model.stopPlayback()
                assertNull(model.playback.value.song)
            }
        } finally { scenario.close() }
    }

    @Test fun miniPlayerTapDrawsPlayerWithin100ms() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = CountDownLatch(1)
        val firstDraw = CountDownLatch(1)
        val tapped = AtomicLong()
        val drawn = AtomicLong()
        var target = Offset.Zero
        val song = Song("opening-fixture", "Evening stillness", "Sample artist")
        val playback = PlaybackState(song = song, queue = listOf(song))
        val legacy = InstrumentationRegistry.getArguments().getString("legacyOpening") == "true"
        val scenario = ActivityScenario.launch(PlaybackTestActivity::class.java)
        try {
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme(colorScheme = NavifyColors) {
                        var open by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxSize().drawWithContent { drawContent(); ready.countDown() }) {
                            Column(Modifier.fillMaxSize().safeDrawingPadding().then(nowPlayingBackdropModifier(open))) {
                                Text("Sample library", Modifier.weight(1f))
                                Box(Modifier.onGloballyPositioned { target = it.boundsInWindow().center }) {
                                    MiniPlayer(playback, null, { tapped.set(System.nanoTime()); open = true }, {}, {})
                                }
                            }
                            val playerContent: @Composable ColumnScope.() -> Unit = {
                                Box(Modifier.drawWithContent {
                                    drawContent()
                                    if (drawn.compareAndSet(0, System.nanoTime())) firstDraw.countDown()
                                }) {
                                    NowPlayingContent(playback, null, false, {}, {}, {},
                                        lyrics = LyricsState(song.id, loading = true), onExpandLyrics = {}) {
                                        PlayerControls(playback, {}, {}, {}, {}, {})
                                    }
                                }
                            }
                            if (legacy) {
                                if (open) Dialog({ open = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                                    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
                                    SideEffect { window?.setWindowAnimations(0); window?.setDimAmount(0f) }
                                    NowPlayingOverlay({ open = false }, content = playerContent)
                                }
                            } else NowPlayingOverlay({ open = false }, visible = open, content = playerContent)
                        }
                    }
                }
            }
            assertTrue("Fixture must draw before tapping", ready.await(10, TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            val now = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(now, now, action, target.x, target.y, 0)
                try { scenario.onActivity { it.window.decorView.dispatchTouchEvent(event) } } finally { event.recycle() }
            }
            assertTrue("Player must draw after actual mini-player tap", firstDraw.await(5, TimeUnit.SECONDS))
            val elapsedMs = (drawn.get() - tapped.get()) / 1_000_000.0
            println("PLAYER_OPEN_REAL_FRAME_MS=$elapsedMs")
            instrumentation.sendStatus(2, Bundle().apply {
                putString("player_open_real_frame_ms", elapsedMs.toString())
                putString("legacy_window_per_tap", legacy.toString())
            })
            assertTrue("Tap-to-first-draw measured ${elapsedMs}ms on owned emulator", elapsedMs in 0.0..100.0)
        } finally { scenario.close() }
    }
}
