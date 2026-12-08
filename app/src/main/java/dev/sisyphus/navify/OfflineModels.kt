package dev.sisyphus.navify

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

internal fun offlineOwner(account: Account): String = offlineHash(normalizeServer(account.server).toString() + "\u0000" + account.username.trim())
internal fun offlineHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
internal fun offlineKey(owner: String, songId: String): String = offlineHash("$owner\u0000$songId")

internal data class OfflineTrack(val owner: String, val song: Song) {
    val key get() = offlineKey(owner, song.id)
    fun encode(): ByteArray = JSONObject().put("owner", owner).put("id", song.id)
        .put("title", song.title).put("artist", song.artist).put("album", song.album)
        .put("duration", song.duration).put("cover", song.coverArt ?: JSONObject.NULL)
        .toString().toByteArray(Charsets.UTF_8)

    companion object {
        fun decode(bytes: ByteArray): OfflineTrack {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val owner = json.getString("owner")
            require(owner.matches(Regex("[0-9a-f]{64}")))
            val song = Song(json.getString("id"), json.getString("title"), json.getString("artist"),
                json.optString("album"), if (json.isNull("cover")) null else json.optString("cover"), json.optInt("duration"))
            return OfflineTrack(owner, song.copy(offlineKey = offlineKey(owner, song.id)))
        }
    }
}

internal data class OfflineEntry(val track: OfflineTrack, val status: String, val percent: Float = 0f,
    val bytes: Long = 0, val ready: Boolean = false, val active: Boolean = false)
internal data class OfflineCollection(val key: String, val title: String, val trackKeys: List<String>)
internal data class OfflineState(val entries: List<OfflineEntry> = emptyList(), val collections: List<OfflineCollection> = emptyList(),
    val usedBytes: Long = 0, val limitBytes: Long = 5L * 1024 * 1024 * 1024, val wifiOnly: Boolean = true,
    val loading: Boolean = true, val error: String? = null)

internal fun encodeTrackKeys(keys: List<String>): String = JSONArray(keys).toString()
internal fun decodeTrackKeys(value: String): List<String> = JSONArray(value).let { array -> (0 until array.length()).map { array.getString(it) } }
