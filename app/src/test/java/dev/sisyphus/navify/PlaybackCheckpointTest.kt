package dev.sisyphus.navify

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PlaybackCheckpointTest {
    private val owner = "a".repeat(64)
    private val tracks = listOf(
        ResumeTrack(owner, Song("long", "Long audio", "Reader", "Book", "cover-1", 7200)),
        ResumeTrack(owner, Song("local", "Downloaded", "Artist", offlineKey = offlineKey(owner, "local"))),
        ResumeTrack(owner, Song("long", "Long audio", "Reader", "Book", "cover-1", 7200)),
    )

    @Test fun `queue round trip preserves metadata duplicates offline keys and long position`() {
        val original = PlaybackCheckpoint(tracks, 2, 3_661_123, true, 2)
        assertEquals(original, PlaybackCheckpoint.decode(original.encodeQueue(), 2, 3_661_123, true, 2))
    }

    @Test fun `serialized queue is an explicit credential free metadata allowlist`() {
        val json = JSONArray(PlaybackCheckpoint(tracks, 0, 0, false, 0).encodeQueue())
        val keys = json.getJSONObject(0).keys().asSequence().toSet()
        assertEquals(setOf("owner", "id", "title", "artist", "album", "cover", "duration", "offline"), keys)
        assertFalse(json.toString().contains("http"))
        assertFalse(json.toString().contains("password"))
    }

    @Test fun `invalid checkpoint state and mismatched offline ownership are rejected`() {
        listOf(-1, tracks.size).forEach { index ->
            assertThrows(IllegalArgumentException::class.java) { PlaybackCheckpoint(tracks, index, 0, false, 0) }
        }
        assertThrows(IllegalArgumentException::class.java) { PlaybackCheckpoint(emptyList(), 0, 0, false, 0) }
        assertThrows(IllegalArgumentException::class.java) { PlaybackCheckpoint(tracks, 0, -1, false, 0) }
        assertThrows(IllegalArgumentException::class.java) { PlaybackCheckpoint(tracks, 0, 0, false, 3) }
        assertThrows(IllegalArgumentException::class.java) { ResumeTrack("not-an-owner", tracks[0].song) }
        assertThrows(IllegalArgumentException::class.java) { ResumeTrack(owner, Song("", "", "")) }
        assertThrows(IllegalArgumentException::class.java) {
            ResumeTrack(owner, Song("other-id", "", "", offlineKey = offlineKey(owner, "local")))
        }
    }

    @Test fun `malformed or incompatible queue data is rejected`() {
        listOf("not json", "[]", "[{}]", JSONObject().toString()).forEach { value ->
            assertThrows(Exception::class.java) { PlaybackCheckpoint.decode(value, 0, 0, false, 0) }
        }
    }
}
