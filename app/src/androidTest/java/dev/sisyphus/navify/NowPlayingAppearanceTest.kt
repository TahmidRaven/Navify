package dev.sisyphus.navify

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real popup body with local sample state, no account or server. */
@RunWith(AndroidJUnit4::class)
class NowPlayingAppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val playback = PlaybackState(song = Song("preview", "Evening stillness", "Your music library"),
        positionMs = 92_000, durationMs = 240_000, wantsPlayback = true, repeatMode = 2)

    @Test fun compactArtworkMatchesApprovedLayout() {
        var queueClicks = 0
        var downloadClicks = 0
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Box(Modifier.requiredWidth(320.dp)) {
                    NowPlayingContent(playback, null, true, {}, {}, { queueClicks++ }, onDownload = { downloadClicks++ }) {
                        PlayerControls(playback, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        val artwork = compose.onNodeWithTag("now-playing-artwork").fetchSemanticsNode().boundsInRoot
        assertTrue("Artwork should be compact like the approved mockup, not square: ratio=${artwork.width / artwork.height}",
            artwork.width / artwork.height >= 1.35f)
        val queue = compose.onNodeWithContentDescription("Your queue · 0 tracks")
        val download = compose.onNodeWithContentDescription("Download song")
        val queueBounds = queue.fetchSemanticsNode().boundsInRoot
        val downloadBounds = download.fetchSemanticsNode().boundsInRoot
        assertEquals("Actions must share one row at narrow widths", queueBounds.top, downloadBounds.top, 1f)
        assertTrue("Download must sit beside queue without overlap", downloadBounds.left >= queueBounds.right)
        compose.onNodeWithText("Download").assertIsDisplayed()
        queue.performClick(); download.performClick()
        compose.runOnIdle { assertEquals(1, queueClicks); assertEquals(1, downloadClicks) }
    }

    @Test fun seekBarMatchesThinRoundMockupAndKeepsNativeSeeking() {
        var sought = -1L
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Box(Modifier.requiredWidth(400.dp)) {
                    NowPlayingContent(playback, null, true, {}, { sought = it }, {}) {}
                }
            }
        }
        compose.onNodeWithTag("now-playing-seek-track", useUnmergedTree = true).assertHeightIsEqualTo(3.dp)
        compose.onNodeWithTag("now-playing-seek-thumb", useUnmergedTree = true)
            .assertWidthIsEqualTo(14.dp).assertHeightIsEqualTo(14.dp)
        compose.onNodeWithTag("now-playing-seekbar").performSemanticsAction(SemanticsActions.SetProgress) { it(120_000f) }
        compose.runOnIdle { assertEquals(120_000L, sought) }
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test fun backdropTreatmentIsScopedToPopupAndHasOlderAndroidFallback() {
        assertEquals(Modifier, nowPlayingBackdropModifier(false))
        assertTrue(nowPlayingSheetSurfaceForApi(26).alpha > nowPlayingSheetSurfaceForApi(36).alpha)
        assertTrue(nowPlayingSheetSurfaceForApi(26).alpha < 1f)
    }

    @Test fun captureActualNativePopup() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0B0F12))) {
                    Column(Modifier.fillMaxSize().then(nowPlayingBackdropModifier(true)).padding(24.dp)) {
                        Text("Made for your ears", color = Color.White)
                        Text("Navify · Home", color = Color(0xFF9BAAB0))
                        Spacer(Modifier.height(32.dp))
                        Box(Modifier.fillMaxWidth().height(220.dp).background(Brush.linearGradient(
                            listOf(Color(0xFF2F8061), Color(0xFF244257)))))
                        Spacer(Modifier.height(24.dp))
                        Text("Your playlists", color = Color.White)
                        Text("Locally generated preview · no server connection", color = Color.White)
                    }
                    NowPlayingOverlay({}) {
                        NowPlayingContent(playback, null, true, {}, {}, {}, onDownload = {}) {
                            PlayerControls(playback, {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("now-playing-artwork").assertIsDisplayed()
        compose.onNodeWithText("NAVIFY · NOW PLAYING").assertIsDisplayed()
        compose.waitForIdle()
        exportCapture("now-playing-native")
    }

    @Test fun captureActualNativeLoginWithExampleAddresses() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Surface(Modifier.fillMaxSize(), color = NavifyColors.background) {
                    LoginScreen(LibraryState(), { _, _ -> }, {}, {},
                        homePreset = "http://192.168.0.100:4533", tailscalePreset = "http://100.64.0.10:4533", onDownloads = {}, downloadedCount = 3, onUpdates = {})
                }
            }
        }
        compose.onNodeWithText("Navify").assertIsDisplayed()
        compose.onNodeWithText("Tailscale").assertIsDisplayed()
        compose.waitForIdle()
        exportCapture("login-native")
    }

    @Test fun captureActualNativeDownloadsWithoutAccount() {
        val owner = "0".repeat(64)
        val songs = listOf("Evening stillness", "Morning light", "Open skies").mapIndexed { index, title ->
            OfflineTrack(owner, Song("preview-$index", title, "Your music library", offlineKey = offlineKey(owner, "preview-$index")))
        }
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Surface(Modifier.fillMaxSize(), color = NavifyColors.background) {
                    Box(Modifier.padding(top = 32.dp)) {
                        DownloadsScreen(OfflineState(entries = listOf(
                            OfflineEntry(songs[0], "Downloaded · ready offline", bytes = 12_000_000, ready = true),
                            OfflineEntry(songs[1], "Downloading", percent = 62f, bytes = 6_000_000, active = true),
                            OfflineEntry(songs[2], "Waiting for Wi-Fi / unmetered network", active = true)),
                            collections = listOf(OfflineCollection("preview", "Evening playlist", songs.map { it.key })),
                            usedBytes = 18_000_000, loading = false), { _, _ -> }, {}, {}, {}, {}, { _, _ -> })
                    }
                }
            }
        }
        compose.onNodeWithText("Your downloads").assertIsDisplayed()
        compose.onNodeWithText("Play all downloaded · 1").assertIsDisplayed()
        compose.waitForIdle()
        exportCapture("downloads-native")
    }

    @Test fun captureActualNativeListeningSettings() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Surface(Modifier.fillMaxSize(), color = NavifyColors.background) {
                    Column(Modifier.padding(horizontal = 26.dp, vertical = 48.dp)) {
                        Text("Your connection", color = Color.White)
                        Spacer(Modifier.height(24.dp))
                        ListeningReportingSettings(ListeningReportState(pending = 3, submitted = 12), {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithText("Listening history").assertIsDisplayed()
        compose.onNodeWithText("3 plays waiting to sync · 12 reported from this phone").assertIsDisplayed()
        compose.waitForIdle()
        exportCapture("listening-native")
    }

    @Test fun captureActualNativeAppUpdateSettings() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Surface(Modifier.fillMaxSize(), color = NavifyColors.background) {
                    Column(Modifier.padding(horizontal = 26.dp, vertical = 48.dp)) {
                        AppUpdateSettings(AppUpdateState(release = UpdateRelease("v0.5.0", "Illustrative release notes", 23_000_000, "a".repeat(64))),
                            {}, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithText("App updates").assertIsDisplayed()
        compose.onNodeWithText("Navify 0.5.0 is available").assertIsDisplayed()
        compose.waitForIdle()
        exportCapture("updates-native")
    }

    private fun exportCapture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val required = InstrumentationRegistry.getArguments().getString("requireScreenshots") == "true"
        // ATD is intentionally non-rendering. Verify its semantics/layout only;
        // screenshot calls there can stall and provide no appearance evidence.
        if (!required) return
        // PixelCopy the actual dialog window: a whole-display capture can race
        // the dialog surface and show only the blurred activity underneath it.
        val screenshot = when (name) {
            "now-playing-native" -> compose.onNodeWithTag("now-playing-overlay").captureToImage().asAndroidBitmap()
            "downloads-native", "listening-native", "updates-native" -> compose.onRoot().captureToImage().asAndroidBitmap()
            else -> instrumentation.uiAutomation.takeScreenshot()
        }
        if (required) assertNotNull("Visual emulator must provide a rendered capture", screenshot)
        if (screenshot != null) {
            try {
                val output = File(instrumentation.targetContext.getExternalFilesDir(null), "$name.png")
                output.outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (required) {
                    val levels = (0..160).flatMap { y -> (0..160).map { x ->
                        val pixel = screenshot.getPixel(x * (screenshot.width - 1) / 160, y * (screenshot.height - 1) / 160)
                        maxOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel), android.graphics.Color.blue(pixel))
                    } }
                    assertTrue("Capture must contain rendered UI, not a flat black frame", levels.max() - levels.min() > 40)
                }
            } finally { screenshot.recycle() }
        }
    }
}
