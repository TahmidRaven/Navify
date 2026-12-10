package dev.sisyphus.navify

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Same player window/dismiss path as production; no account, network or player service. */
@RunWith(AndroidJUnit4::class)
class PlayerNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()

    @Test fun dismissalReturnsToLibraryWithin180ms() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                var open by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize()) {
                    Button(onClick = { open = true }) { Text("Open song") }
                    NowPlayingOverlay({ open = false }, visible = open) {
                        NowPlayingContent(PlaybackState(song = Song("fixture", "Evening stillness", "Sample artist")),
                            null, false, {}, {}, {}) {}
                    }
                }
            }
        }
        compose.onNodeWithText("Open song").performClick()
        compose.onNodeWithTag("now-playing-sheet").assertIsDisplayed()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.Dismiss) { it() }
        compose.mainClock.advanceTimeBy(180)
        compose.onNodeWithTag("now-playing-sheet").assertDoesNotExist()
        compose.onNodeWithText("Open song").assertIsDisplayed()
        compose.mainClock.autoAdvance = true
    }
}
