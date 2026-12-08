package dev.sisyphus.navify

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DownloadsUiTest {
    @get:Rule val compose = createAndroidComposeRule<PlaybackTestActivity>()
    private val track = OfflineTrack("0".repeat(64), Song("offline", "Offline fixture", "Fixture", offlineKey = offlineKey("0".repeat(64), "offline")))

    @Test fun partialDownloadsCannotPlayAndRemovalRequiresConfirmation() {
        var removed = false
        compose.setContent { MaterialTheme { DownloadsScreen(OfflineState(entries = listOf(OfflineEntry(track, "Downloading", 60f, active = true)), loading = false),
            { _, _ -> fail("Incomplete track must never play") }, {}, {}, { removed = true }, {}, { _, _ -> }) } }
        compose.onNodeWithContentDescription("Play downloaded Offline fixture").assertDoesNotExist()
        compose.onNodeWithContentDescription("Remove download Offline fixture").performClick()
        compose.runOnIdle { assertFalse(removed) }
        compose.onNodeWithText("Remove", useUnmergedTree = true).performClick()
        compose.runOnIdle { assertTrue(removed) }
    }

    @Test fun completedPlaylistPlaysSavedOrderWithoutAuthentication() {
        val second = OfflineTrack(track.owner, track.song.copy(id = "second", title = "Second", offlineKey = offlineKey(track.owner, "second")))
        var played = emptyList<Song>()
        compose.setContent { MaterialTheme { DownloadsScreen(OfflineState(entries = listOf(OfflineEntry(track, "Downloaded", ready = true), OfflineEntry(second, "Downloaded", ready = true)),
            collections = listOf(OfflineCollection("playlist", "Saved playlist", listOf(second.key, track.key, second.key))), loading = false),
            { songs, _ -> played = songs }, {}, {}, {}, {}, { _, _ -> }) } }
        compose.onNodeWithText("Play downloaded tracks").performClick()
        compose.runOnIdle { assertEquals(listOf("second", "offline", "second"), played.map { it.id }) }
    }
}
