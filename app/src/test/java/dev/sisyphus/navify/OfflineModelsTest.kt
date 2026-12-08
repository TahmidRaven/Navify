package dev.sisyphus.navify

import org.junit.Assert.*
import org.junit.Test

class OfflineModelsTest {
    @Test fun accountAndSongIdentityAreScopedButPasswordIndependent() {
        val account = Account("https://music.example", "listener", "test-password")
        assertEquals(offlineOwner(account), offlineOwner(account.copy(server = "https://music.example/", password = "changed")))
        assertNotEquals(offlineOwner(account), offlineOwner(account.copy(username = "other")))
        assertNotEquals(offlineOwner(account), offlineOwner(account.copy(server = "https://other.example")))
        assertNotEquals(offlineKey(offlineOwner(account), "a"), offlineKey(offlineOwner(account), "b"))
    }

    @Test fun metadataRoundTripContainsNoCredentialsOrAuthenticatedUrl() {
        val account = Account("https://music.example", "private-user", "private-password")
        val song = Song("song-1", "Track", "Artist", "Album", "cover-1", 42)
        val track = OfflineTrack(offlineOwner(account), song)
        val encoded = String(track.encode())
        listOf(account.server, account.username, account.password, "http", "?t=", "?u=").forEach { assertFalse(encoded.contains(it)) }
        val decoded = OfflineTrack.decode(track.encode())
        assertEquals(track.owner, decoded.owner)
        assertEquals(song.copy(offlineKey = track.key), decoded.song)
        assertEquals(track.key, decoded.key)
    }

    @Test fun collectionOrderAndRepeatedTracksArePreserved() {
        val keys = listOf("third", "first", "third", "second")
        assertEquals(keys, decodeTrackKeys(encodeTrackKeys(keys)))
    }

    @Test fun incompleteTracksAreNeverReadyByDefault() {
        val track = OfflineTrack("0".repeat(64), Song("1", "Track", "Artist"))
        assertFalse(OfflineEntry(track, "Downloading", 99f).ready)
        assertTrue(OfflineState().wifiOnly)
        assertEquals(5L * 1024 * 1024 * 1024, OfflineState().limitBytes)
    }
}
