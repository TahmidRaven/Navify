package dev.sisyphus.navify

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic playback only: gestures must not skip, change play/pause, or outlive their press. */
class HoldSeekUiTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val song = Song("hold-fixture", "Any audio", "Fixture", duration = 180)
    private fun controls(next: () -> Unit = {}, previous: () -> Unit = {}, seek: (Long) -> Unit) {
        compose.setContent {
            MaterialTheme { PlayerControls(PlaybackState(song = song), {}, previous, {}, next, {}, seekBy = seek) }
        }
    }
    private fun startHold(description: String) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(description).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1500)
    }
    private fun release(description: String) {
        compose.onNodeWithContentDescription(description).performTouchInput { up() }
        compose.mainClock.advanceTimeBy(32)
    }
    @After fun restoreClock() { compose.mainClock.autoAdvance = true }

    @Test fun holdingNextRepeatsSeekingWithoutSkippingAndStopsOnRelease() {
        var skips = 0
        val seeks = mutableListOf<Long>()
        controls(next = { skips++ }, seek = { seeks.add(it) })
        startHold("Next"); release("Next")
        val count = seeks.size
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle {
            assertTrue("A hold must repeat, not just perform one long-click seek", count >= 3)
            assertEquals(count, seeks.size)
            assertTrue(seeks.all { it == HOLD_SEEK_STEP_MS })
            assertEquals(0, skips)
        }
        compose.onNodeWithContentDescription("Next").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(32)
        compose.runOnIdle { assertEquals(1, skips) }
    }

    @Test fun previousHoldRewindsUsingCurrentPositionAcrossRecompositionAndKeepsPausedState() {
        var skips = 0
        val playback = mutableStateOf(PlaybackState(song = song.copy(duration = 7200), positionMs = 3_601_000, durationMs = 7_200_000))
        compose.setContent {
            MaterialTheme {
                PlayerControls(playback.value, {}, { skips++ }, {}, {}, {}, seekBy = { delta ->
                    playback.value = playback.value.copy(positionMs = seekPosition(playback.value.positionMs, delta, playback.value.durationMs))
                })
            }
        }
        startHold("Previous"); release("Previous")
        compose.runOnIdle {
            assertTrue(playback.value.positionMs < 3_597_000)
            assertFalse(playback.value.wantsPlayback)
            assertEquals(0, skips)
        }
    }

    @Test fun pointerCancellationAndHiddenPlayerStopSeekingWithoutSkipping() {
        val enabled = mutableStateOf(true)
        var seeks = 0
        var skips = 0
        compose.setContent {
            MaterialTheme { PlayerControls(PlaybackState(song = song), {}, {}, {}, { skips++ }, {},
                seekBy = { seeks++ }, seekEnabled = enabled.value) }
        }
        startHold("Next")
        compose.onNodeWithContentDescription("Next").performTouchInput { cancel() }
        compose.mainClock.advanceTimeBy(32)
        val cancelledAt = seeks
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(cancelledAt, seeks) }
        startHold("Next")
        compose.runOnUiThread { enabled.value = false }
        compose.mainClock.advanceTimeBy(32)
        val hiddenAt = seeks
        compose.mainClock.advanceTimeBy(1000)
        release("Next")
        compose.runOnIdle { assertEquals(hiddenAt, seeks); assertEquals(0, skips) }
    }

    @Test fun aTrackChangeCancelsHeldSeekingBeforeItCanSeekTheNewAudio() {
        val playback = mutableStateOf(PlaybackState(song = song, queueIndex = 0))
        val sought = mutableListOf<String>()
        compose.setContent {
            MaterialTheme { PlayerControls(playback.value, {}, {}, {}, {}, {},
                seekBy = { sought.add(playback.value.song!!.id) }) }
        }
        startHold("Next")
        compose.runOnUiThread { playback.value = PlaybackState(song = song.copy(id = "different"), queueIndex = 1) }
        compose.mainClock.advanceTimeBy(32)
        val count = sought.size
        compose.mainClock.advanceTimeBy(1000)
        release("Next")
        compose.runOnIdle {
            assertTrue(sought.isNotEmpty())
            assertEquals(count, sought.size)
            assertTrue(sought.all { it == song.id })
        }
    }

    @Test fun miniPlayerNextSupportsHoldWithoutOpeningPlayer() {
        var seeks = 0
        var skips = 0
        var opens = 0
        compose.setContent {
            MaterialTheme { MiniPlayer(PlaybackState(song = song, queue = listOf(song)), null, { opens++ }, {},
                { skips++ }, seekBy = { seeks++ }) }
        }
        startHold("Next"); release("Next")
        compose.runOnIdle { assertTrue(seeks >= 3); assertEquals(0, skips); assertEquals(0, opens) }
    }

    @Test fun accessibilityLongClickSeeksOnceWithoutStartingUnboundedRepeat() {
        var seeks = 0
        var skips = 0
        controls(next = { skips++ }, seek = { seeks++ })
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Next").performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        compose.mainClock.advanceTimeBy(1500)
        compose.runOnIdle { assertEquals(1, seeks); assertEquals(0, skips) }
    }

    @Test fun lifecyclePauseCancelsHoldAndResumingDoesNotRestartIt() {
        val owner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        var seeks = 0
        var skips = 0
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                MaterialTheme { PlayerControls(PlaybackState(song = song), {}, {}, {}, { skips++ }, {}, seekBy = { seeks++ }) }
            }
        }
        startHold("Next")
        val count = seeks
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.STARTED }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        compose.mainClock.advanceTimeBy(1000)
        release("Next")
        compose.runOnIdle { assertTrue(count >= 3); assertEquals(count, seeks); assertEquals(0, skips) }
    }
}
