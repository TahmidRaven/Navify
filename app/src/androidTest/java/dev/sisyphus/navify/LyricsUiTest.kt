package dev.sisyphus.navify

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LyricsUiTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val song = Song("lyrics-fixture", "Evening stillness", "Your music library", duration = 240)
    private val lines = listOf("The city settles into blue", "I find a quieter way through",
        "Every light becomes a song", "And I can take the night along",
        "Let the world turn soft and slow", "There is nowhere else to go")
    private val lyrics = SongLyrics(lines.mapIndexed { i, text -> LyricLine(text, i * 4000L) }, true, "eng")

    @Test fun syncedLyricsHighlightPlaybackTimeAndTapSeeksWithoutOwningPlayback() {
        var sought = -1L
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                Box(Modifier.fillMaxSize()) {
                    LyricsScreen(PlaybackState(song = song, positionMs = 4500, durationMs = 240000),
                        LyricsState(song.id, lyrics = lyrics), {}, { sought = it }, {}, Modifier.fillMaxSize()) {}
                }
            }
        }
        compose.onNodeWithTag("lyric-line-1").assertIsSelected()
        compose.onNodeWithTag("lyric-line-0").assertIsNotSelected()
        compose.onNodeWithTag("lyric-line-2").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(8000L, sought) }
        // The service, not the click handler, owns actual playback time.
        compose.onNodeWithTag("lyric-line-1").assertIsSelected()
    }

    @Test fun plainLyricsHaveNoFakeTimingOrSeekActions() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                LyricsScreen(PlaybackState(song = song, durationMs = 240000),
                    LyricsState(song.id, lyrics = SongLyrics(listOf(LyricLine("Original sample line")), false)),
                    {}, { error("Plain lyrics must not seek") }, {}, Modifier.fillMaxSize()) {}
            }
        }
        compose.onNodeWithText("Plain lyrics").assertIsDisplayed()
        compose.onNodeWithTag("lyric-line-0").assertHasNoClickAction().assertIsNotSelected()
    }

    @Test fun loadingErrorsRetryAndExpansionDoNotHideTransportControls() {
        var retry = 0
        var expanded = false
        var play = 0
        val state = mutableStateOf(LyricsState(song.id, loading = true))
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                NowPlayingContent(PlaybackState(song = song), null, false, {}, {}, {},
                    lyrics = state.value, onExpandLyrics = { expanded = true }, onRetryLyrics = { retry++ }) {
                    PlayerControls(PlaybackState(song = song), {}, {}, { play++ }, {}, {})
                }
            }
        }
        compose.onNodeWithText("Looking up lyrics…").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand lyrics").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(expanded); state.value = LyricsState(song.id, message = "Could not load sample lyrics") }
        compose.onNodeWithText("Retry lyrics").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Play", useUnmergedTree = true).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, retry); assertEquals(1, play) }
    }

    @Test fun captureNativeExpandedLyricsAndBackToPlayer() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                var expanded by remember { mutableStateOf(true) }
                val playback = PlaybackState(song = song, positionMs = 8500, durationMs = 240000, wantsPlayback = true)
                NowPlayingDialog({}, expanded = expanded) {
                    if (expanded) LyricsScreen(playback, LyricsState(song.id, lyrics = lyrics), { expanded = false }, {}, {},
                        Modifier.weight(1f)) { PlayerControls(playback, {}, {}, {}, {}, {}) }
                    else NowPlayingContent(playback, null, false, {}, {}, {}) {}
                }
            }
        }
        compose.onNodeWithTag("lyrics-screen").assertIsDisplayed()
        compose.onNodeWithTag("lyric-line-2").assertIsSelected()
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (InstrumentationRegistry.getArguments().getString("requireScreenshots") == "true") {
            val bitmap = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
            try {
                File(instrumentation.targetContext.getExternalFilesDir(null), "lyrics-native.png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }
        compose.onNodeWithContentDescription("Back to player").performClick()
        compose.onNodeWithTag("lyrics-screen").assertDoesNotExist()
        compose.onNodeWithText("NAVIFY · NOW PLAYING").assertIsDisplayed()
    }
}
