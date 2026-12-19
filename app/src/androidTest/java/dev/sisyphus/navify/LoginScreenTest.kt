package dev.sisyphus.navify

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pure UI: injected example endpoints and callbacks; no production ViewModel/network. */
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val home = "http://192.168.0.100:4533"
    private val tail = "http://100.64.0.10:4533"

    @Test fun presetButtonsAutofillOneFieldWithoutChangingUsername() {
        compose.setContent {
            MaterialTheme { LoginScreen(LibraryState(), { _, _ -> }, {}, {}, home, tail) }
        }
        compose.onNodeWithContentDescription("Navify app icon").assertIsDisplayed()
        compose.onNodeWithText("Username").performScrollTo().performTextInput("test-user")
        compose.onNodeWithText("Home Wi-Fi").performScrollTo().performClick()
        compose.onNodeWithText("Navidrome server").assertTextContains(home)
        compose.onNodeWithText("Tailscale").performClick()
        compose.onNodeWithText("Navidrome server").assertTextContains(tail)
        compose.onNodeWithText("Username").assertTextContains("test-user")
        compose.onNodeWithContentDescription("Save login on this phone").performScrollTo().assertIsOff()
    }

    @Test fun savingIsOptionalAndHttpConsentResetsWhenAddressChanges() {
        var submitted: Account? = null
        var remember: Boolean? = null
        compose.setContent {
            MaterialTheme { LoginScreen(LibraryState(), { account, save -> submitted = account; remember = save }, {}, {}, home, tail) }
        }
        compose.onNodeWithText("Username").performScrollTo().performTextInput("test-user")
        compose.onNodeWithText("Password").performScrollTo().performTextInput("dummy-test-password")
        compose.onNodeWithText("Connect to my music").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Trust this HTTP network").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Save login on this phone").performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Connect to my music").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(tail, submitted?.server)
            assertEquals(true, remember)
        }
        compose.onNodeWithText("Home Wi-Fi").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Trust this HTTP network").performScrollTo().assertIsOff()
        compose.onNodeWithContentDescription("Save login on this phone").performScrollTo().performClick().assertIsOff()
        compose.onNodeWithContentDescription("Trust this HTTP network").performScrollTo().performClick()
        compose.onNodeWithText("Connect to my music").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(home, submitted?.server)
            assertEquals(false, remember)
        }
    }
}
