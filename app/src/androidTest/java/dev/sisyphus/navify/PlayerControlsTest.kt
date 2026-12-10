package dev.sisyphus.navify

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated UI only: no ViewModel, credentials, server requests or production queue. */
@RunWith(AndroidJUnit4::class)
class PlayerControlsTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()

    @Test fun whitePlayControlsKeepAllTransportCallbacks() {
        var previous = 0
        var next = 0
        var play = 0
        var shuffle = 0
        compose.setContent {
            MaterialTheme { PlayerControls(PlaybackState(), { shuffle++ }, { previous++ }, { play++ }, { next++ }, {}) }
        }
        compose.onNodeWithContentDescription("Previous").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Shuffle").performClick()
        compose.runOnIdle {
            assertEquals(1, previous); assertEquals(1, next); assertEquals(1, play); assertEquals(1, shuffle)
            assertEquals(Color.White, NowPlayingPlayButtonColor)
        }
    }

    @Test fun bufferingStillOffersAnAccessiblePauseButton() {
        var pauses = 0
        compose.setContent {
            MaterialTheme { PlayerControls(PlaybackState(buffering = true, wantsPlayback = true), {}, {}, { pauses++ }, {}, {}) }
        }
        compose.onNodeWithContentDescription("Pause").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals(1, pauses) }
    }

    @Test fun repeatKeepsItsModesAndFarRightPositionOnNarrowScreen() {
        val mode = mutableStateOf(Player.REPEAT_MODE_OFF)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.requiredWidth(320.dp).padding(horizontal = 28.dp)) {
                    PlayerControls(PlaybackState(repeatMode = mode.value), {}, {}, {}, {}, {
                        mode.value = when (mode.value) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    })
                }
            }
        }
        val repeat = compose.onNodeWithContentDescription("Cycle repeat mode")
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Repeat off"))
        for (expected in listOf("Repeat all", "Repeat one", "Repeat off")) {
            repeat.performClick()
            repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected))
        }
        val nextBounds = compose.onNodeWithContentDescription("Next").fetchSemanticsNode().boundsInRoot
        val repeatBounds = repeat.fetchSemanticsNode().boundsInRoot
        assertTrue("Repeat must remain to the right of Next", repeatBounds.left >= nextBounds.right)
    }

    @Test fun expandedPopupUsesDarkAlphaSurfaceWithoutChangingMainScreenTheme() {
        compose.setContent {
            MaterialTheme {
                Text("Underlying library")
                NowPlayingOverlay({}) { Text("NOW PLAYING") }
            }
        }
        compose.onNodeWithTag("now-playing-sheet").assertIsDisplayed()
        compose.onNodeWithText("NOW PLAYING").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(NowPlayingSheetColor.alpha > 0f && NowPlayingSheetColor.alpha < 1f)
            assertTrue(NowPlayingSheetColor.red < 0.1f && NowPlayingSheetColor.green < 0.1f && NowPlayingSheetColor.blue < 0.1f)
            assertEquals(1f, NowPlayingPlayButtonColor.alpha)
        }
    }
}
