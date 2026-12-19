package dev.sisyphus.navify

import org.json.JSONArray
import org.json.JSONObject

/** Explicit metadata allowlist: never serialize MediaItems, stream/art URLs or credentials. */
internal data class ResumeTrack(val owner: String, val song: Song) {
    init {
        require(owner.matches(Regex("[0-9a-f]{64}")))
        require(song.id.isNotBlank())
        require(song.offlineKey == null || song.offlineKey == offlineKey(owner, song.id))
    }
}

internal data class PlaybackCheckpoint(
    val tracks: List<ResumeTrack>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
) {
    init {
        require(tracks.isNotEmpty() && index in tracks.indices && positionMs >= 0)
        require(repeatMode in 0..2)
    }

    fun encodeQueue(): String = JSONArray().apply {
        tracks.forEach { (owner, song) ->
            put(JSONObject().put("owner", owner).put("id", song.id)
                .put("title", song.title).put("artist", song.artist).put("album", song.album)
                .put("cover", song.coverArt ?: JSONObject.NULL).put("duration", song.duration)
                .put("offline", song.offlineKey != null))
        }
    }.toString()

    companion object {
        fun decode(queue: String, index: Int, positionMs: Long, shuffle: Boolean, repeatMode: Int): PlaybackCheckpoint {
            val array = JSONArray(queue)
            val tracks = (0 until array.length()).map { i ->
                val track = array.getJSONObject(i)
                val owner = track.getString("owner")
                val id = track.getString("id")
                ResumeTrack(owner, Song(id, track.getString("title"), track.getString("artist"),
                    track.getString("album"), if (track.isNull("cover")) null else track.getString("cover"),
                    track.getInt("duration"), offlineKey = if (track.getBoolean("offline")) offlineKey(owner, id) else null))
            }
            return PlaybackCheckpoint(tracks, index, positionMs, shuffle, repeatMode)
        }
    }
}
