package dev.sisyphus.navify

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AppUpdateUiTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val release = UpdateRelease("v9.0.0", "Fixture update notes", 12_345_678, "a".repeat(64))
    @Test fun dailyCheckingDefaultsOffAndManualCheckingRequiresATap() {
        var checked = 0; var enabled = false
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            AppUpdateSettings(AppUpdateState(), { enabled = it }, { checked++ }, {}, {}, {}, {})
        } } }
        compose.onNodeWithContentDescription("Check for app updates daily").assertIsOff().performClick()
        compose.runOnIdle { assertTrue(enabled); assertEquals(0, checked) }
        compose.onNodeWithText("Check for updates").performClick()
        compose.runOnIdle { assertEquals(1, checked) }
    }
    @Test fun availableReleaseShowsNotesButDoesNotDownloadOrInstallAutomatically() {
        var downloaded = 0
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            AppUpdateSettings(AppUpdateState(release = release), {}, {}, { downloaded++ }, {}, {}, {})
        } } }
        compose.runOnIdle { assertEquals(0, downloaded) }
        compose.onNodeWithText("Install update").assertDoesNotExist()
        compose.onNodeWithText("Release notes").performScrollTo().performClick()
        compose.onNodeWithText("Fixture update notes").assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Download update").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, downloaded) }
    }
    @Test fun verifiedApkStillRequiresExplicitInstallerConfirmation() {
        var installed = 0
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            AppUpdateSettings(AppUpdateState(release = release, ready = true), {}, {}, {}, {}, { installed++ }, {})
        } } }
        compose.onNodeWithText("Install update").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, installed) }
        compose.onNodeWithText("Not now").performClick()
        compose.runOnIdle { assertEquals(0, installed) }
        compose.onNodeWithText("Install update").performClick()
        compose.onNodeWithText("Continue to Android").performClick()
        compose.runOnIdle { assertEquals(1, installed) }
    }
    @Test fun activeDownloadCanBeCancelledAndDisablesAnotherCheck() {
        var cancelled = 0
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            AppUpdateSettings(AppUpdateState(release = release, downloading = true, downloadedBytes = 1024), {}, {}, {}, { cancelled++ }, {}, {})
        } } }
        compose.onNodeWithText("Check for updates").assertIsNotEnabled()
        compose.onNodeWithText("Cancel update download").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, cancelled) }
    }
}
