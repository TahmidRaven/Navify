package dev.sisyphus.navify

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ListeningReportingUiTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()

    @Test fun toggleAndManualSyncRemainExplicitUserActions() {
        var enabled = true; var synced = 0
        compose.setContent { MaterialTheme { ListeningReportingSettings(ListeningReportState(pending = 2), { enabled = it }, { synced++ }, {}) } }
        compose.onNodeWithContentDescription("Report plays to Navidrome").performClick()
        compose.onNodeWithText("Sync pending plays").performClick()
        compose.runOnIdle { assertFalse(enabled); assertEquals(1, synced) }
    }

    @Test fun clearingRequiresConfirmationAndPausedSyncIsDisabled() {
        var cleared = 0
        compose.setContent { MaterialTheme { ListeningReportingSettings(ListeningReportState(enabled = false, pending = 3), {}, {}, { cleared++ }) } }
        compose.onNodeWithText("Sync pending plays").assertIsNotEnabled()
        compose.onNodeWithText("Clear pending").performClick()
        compose.runOnIdle { assertEquals(0, cleared) }
        compose.onNodeWithText("Clear", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals(1, cleared) }
    }
}
