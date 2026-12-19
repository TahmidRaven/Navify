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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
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
        var play = 0
        val state = mutableStateOf(LyricsState(song.id, loading = true))
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                var expanded by remember { mutableStateOf(false) }
                val playback = PlaybackState(song = song)
                NowPlayingOverlay({ expanded = false }, expanded = expanded) {
                    if (expanded) LyricsScreen(playback, state.value, { expanded = false }, {}, { retry++ },
                        Modifier.weight(1f)) { PlayerControls(playback, {}, {}, { play++ }, {}, {}) }
                    else NowPlayingContent(playback, null, false, {}, {}, {},
                        lyrics = state.value, onExpandLyrics = { expanded = true }) {
                        PlayerControls(playback, {}, {}, { play++ }, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithText("Looking up lyrics…").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand lyrics").performScrollTo().performClick()
        compose.onNodeWithTag("lyrics-screen").assertIsDisplayed()
        compose.runOnIdle { state.value = LyricsState(song.id, message = "Could not load sample lyrics") }
        compose.onNodeWithText("Retry lyrics").performClick()
        compose.onNodeWithContentDescription("Play", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertEquals(1, retry); assertEquals(1, play) }
        compose.onNodeWithContentDescription("Back to player").performClick()
        compose.onNodeWithText("Lyrics unavailable · tap to open").assertIsDisplayed()
        compose.onNodeWithContentDescription("Expand lyrics").performClick()
        compose.onNodeWithText("Retry lyrics").assertIsDisplayed()
    }

    @Test fun compactLineIsUnderArtworkAndFollowsPlaybackWithoutInventingTiming() {
        val position = mutableStateOf(4500L)
        val state = mutableStateOf(LyricsState(song.id, lyrics = lyrics))
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                NowPlayingContent(PlaybackState(song = song, positionMs = position.value), null, false, {}, {}, {},
                    lyrics = state.value, onExpandLyrics = {}) {}
            }
        }
        compose.onNodeWithText(lines[1]).assertIsDisplayed()
        compose.onNodeWithText(lines[0]).assertDoesNotExist()
        compose.onNodeWithText(lines[2]).assertDoesNotExist()
        compose.onNodeWithTag("lyrics-card").assertDoesNotExist()
        val artwork = compose.onNodeWithTag("now-playing-artwork").fetchSemanticsNode().boundsInRoot
        val compact = compose.onNodeWithTag("current-lyric-line").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText(song.title).fetchSemanticsNode().boundsInRoot
        assertEquals(artwork.bottom, compact.top, 1f)
        assertTrue(compact.bottom <= title.top)
        compose.runOnIdle { position.value = 8500 }
        compose.onNodeWithText(lines[2]).assertIsDisplayed()
        compose.onNodeWithText(lines[1]).assertDoesNotExist()
        // Seeking backwards must immediately select the earlier line, not advance a UI timer.
        compose.runOnIdle { position.value = 0 }
        compose.onNodeWithText(lines[0]).assertIsDisplayed()
        compose.runOnIdle { state.value = LyricsState(song.id, lyrics = SongLyrics(listOf(LyricLine("Not timed")), false)) }
        compose.onNodeWithText("Plain lyrics · tap to open").assertIsDisplayed()
        compose.onNodeWithText("Not timed").assertDoesNotExist()
        compose.runOnIdle { state.value = LyricsState(song.id) }
        compose.onNodeWithText("No lyrics found · tap to open").assertIsDisplayed()
        compose.runOnIdle { state.value = LyricsState(song.id, lyrics = SongLyrics(listOf(LyricLine("Later", 10000)), true)) }
        compose.onNodeWithText("♪").assertIsDisplayed()
        compose.onNodeWithText("Later").assertDoesNotExist()
        val longLine = "A very long original sample lyric ".repeat(15)
        compose.runOnIdle { state.value = LyricsState(song.id, lyrics = SongLyrics(listOf(LyricLine(longLine, 0)), true)) }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(longLine, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1, layouts.single().lineCount)
        assertTrue(layouts.single().isLineEllipsized(0))
    }

    @Test fun captureNativeExpandedLyricsAndBackToPlayer() {
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                var expanded by remember { mutableStateOf(false) }
                val playback = PlaybackState(song = song, positionMs = 8500, durationMs = 240000, wantsPlayback = true)
                NowPlayingOverlay({}, expanded = expanded) {
                    if (expanded) LyricsScreen(playback, LyricsState(song.id, lyrics = lyrics), { expanded = false }, {}, {},
                        Modifier.weight(1f)) { PlayerControls(playback, {}, {}, {}, {}, {}) }
                    else NowPlayingContent(playback, null, false, {}, {}, {}, onDownload = {},
                        lyrics = LyricsState(song.id, lyrics = lyrics), onExpandLyrics = { expanded = true }) {
                        PlayerControls(playback, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithTag("current-lyric-line").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Download song").assertIsDisplayed()
        capture("compact-lyrics-native.png")
        compose.onNodeWithTag("current-lyric-line").performClick()
        compose.onNodeWithTag("lyrics-screen").assertIsDisplayed()
        compose.onNodeWithTag("lyric-line-2").assertIsSelected()
        capture("lyrics-native.png")
        compose.onNodeWithContentDescription("Back to player").performClick()
        compose.onNodeWithTag("lyrics-screen").assertDoesNotExist()
        compose.onNodeWithTag("current-lyric-line").assertIsDisplayed()
        compose.onNodeWithText("NAVIFY · NOW PLAYING").assertIsDisplayed()
    }

    @Test fun longAudioTimestampsSwitchIndependentlyAtOneHourInPlayerAndLyrics() {
        val position = mutableStateOf(3_599_000L)
        val longSong = song.copy(title = "A longer journey", duration = 7200)
        compose.setContent {
            MaterialTheme(colorScheme = NavifyColors) {
                var expanded by remember { mutableStateOf(false) }
                val playback = PlaybackState(song = longSong, positionMs = position.value, durationMs = 7_200_000)
                NowPlayingOverlay({}, expanded = expanded) {
                    if (expanded) LyricsScreen(playback, LyricsState(song.id, lyrics = lyrics), { expanded = false }, {}, {},
                        Modifier.weight(1f)) { PlayerControls(playback, {}, {}, {}, {}, {}) }
                    else NowPlayingContent(playback, null, false, {}, {}, {},
                        lyrics = LyricsState(song.id, lyrics = lyrics), onExpandLyrics = { expanded = true }) {
                        PlayerControls(playback, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.onNodeWithText("59:59").assertIsDisplayed()
        compose.onNodeWithText("2:00:00").assertIsDisplayed()
        compose.runOnIdle { position.value = 3_600_000 }
        compose.onNodeWithText("1:00:00").assertIsDisplayed()
        compose.onNodeWithText("59:59").assertDoesNotExist()
        capture("long-audio-native.png")
        compose.onNodeWithTag("current-lyric-line").performClick()
        compose.onNodeWithText("1:00:00").assertIsDisplayed()
        compose.onNodeWithText("2:00:00").assertIsDisplayed()
        compose.runOnIdle { position.value = 180_000 }
        compose.onNodeWithText("3:00").assertIsDisplayed()
        compose.onNodeWithText("2:00:00").assertIsDisplayed()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (InstrumentationRegistry.getArguments().getString("requireScreenshots") == "true") {
            val bitmap = compose.onNodeWithTag("now-playing-overlay").captureToImage().asAndroidBitmap()
            try {
                File(instrumentation.targetContext.getExternalFilesDir(null), name).outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }
    }
}
