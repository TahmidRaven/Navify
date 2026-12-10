package dev.sisyphus.navify

import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/** Subsonic's password+salt MD5 is a protocol requirement, not password storage. */
fun subsonicToken(password: String, salt: String): String = MessageDigest.getInstance("MD5")
    .digest((password + salt).toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it.toInt() and 0xff) }

fun normalizeServer(raw: String): HttpUrl {
    val url = raw.trim().toHttpUrlOrNull()
        ?: throw IllegalArgumentException("Enter a full server address starting with https:// or http://")
    require(url.username.isEmpty() && url.password.isEmpty()) { "Enter credentials in the login fields, not the server address." }
    require(url.query == null) { "Use the server's base address without query parameters." }
    val builder = url.newBuilder().fragment(null)
    if (!url.encodedPath.endsWith('/')) builder.addPathSegment("")
    return builder.build()
}

fun isCleartextServer(raw: String): Boolean = try {
    normalizeServer(raw).scheme == "http"
} catch (_: IllegalArgumentException) {
    false
}

class NavidromeException(message: String) : IOException(message)

class NavidromeApi(
    private val account: Account,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followSslRedirects(false)
        .build(),
    private val saltFactory: () -> String = {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    },
) {
    private val base = normalizeServer(account.server)
    internal val ownerKey = offlineOwner(account)
    private val coverCache = ConcurrentHashMap<String, String>()
    private val lyricsClient = client.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()
    // Scrobbling changes server state. Do not invisibly retry or follow redirects.
    private val reportClient = client.newBuilder().retryOnConnectionFailure(false)
        .followRedirects(false).followSslRedirects(false).callTimeout(20, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            // OkHttp can otherwise follow a 503 + Retry-After: 0 even with connection
            // retries off. State-changing calls must return control to our outbox.
            if (!response.isSuccessful) {
                val code = response.code
                response.close()
                throw NavidromeException("Server returned HTTP $code. Check the address and connection.")
            }
            response
        }.build()

    fun url(method: String, parameters: Map<String, String> = emptyMap()): String {
        require(method.matches(Regex("[A-Za-z0-9]+")))
        val salt = saltFactory()
        return base.newBuilder()
            .addPathSegment("rest").addPathSegment("$method.view")
            .addQueryParameter("u", account.username)
            .addQueryParameter("t", subsonicToken(account.password, salt))
            .addQueryParameter("s", salt)
            .addQueryParameter("v", "1.16.1")
            .addQueryParameter("c", "Navify")
            .addQueryParameter("f", "json")
            .apply { parameters.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build().toString()
    }

    fun cover(id: String?): String? = id?.takeIf { it.isNotBlank() }?.let {
        coverCache.getOrPut(it) { url("getCoverArt", mapOf("id" to it, "size" to "600")) }
    }

    fun stream(song: Song): String = url("stream", mapOf("id" to song.id, "format" to "raw"))

    private suspend fun call(method: String, parameters: Map<String, String> = emptyMap(), http: OkHttpClient = client,
        maxResponseBytes: Long? = null): JSONObject =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(url(method, parameters)).header("Accept", "application/json").build()
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    // OkHttp runs this on its I/O dispatcher. Keep cancellation wired to the
                    // call until body reading/parsing finishes, and close before resuming.
                    val result = runCatching {
                        response.use {
                            if (!response.isSuccessful) throw NavidromeException("Server returned HTTP ${response.code}. Check the address and connection.")
                            val text = if (maxResponseBytes == null) response.body?.string().orEmpty() else {
                                val source = response.body?.source()
                                source?.request(maxResponseBytes + 1)
                                if ((source?.buffer?.size ?: 0) > maxResponseBytes) throw NavidromeException("The lyrics response is too large.")
                                source?.readUtf8().orEmpty()
                            }
                            val root = try {
                                JSONObject(text).getJSONObject("subsonic-response")
                            } catch (_: Exception) {
                                throw NavidromeException("That address did not return a Navidrome/Subsonic response. Check the server address.")
                            }
                            if (root.optString("status") != "ok") {
                                val error = root.optJSONObject("error")
                                val message = when (error?.optInt("code")) {
                                    40, 41 -> "Login was rejected. Check your Navidrome username and password."
                                    50 -> "This account does not have access to that music."
                                    70 -> "That item is no longer available on the server. Refresh your library."
                                    else -> "The server could not complete this request."
                                }
                                throw NavidromeException(message)
                            }
                            root
                        }
                    }
                    continuation.resumeWith(result)
                }
            })
        }

    suspend fun ping() { call("ping") }

    suspend fun lyrics(songId: String): SongLyrics? {
        require(songId.isNotBlank()) { "Choose a song to load lyrics." }
        return parseSongLyrics(call("getLyricsBySongId", mapOf("id" to songId), lyricsClient, 1024 * 1024))
    }

    suspend fun scrobble(songId: String, startedAtMs: Long) {
        require(songId.isNotBlank() && startedAtMs > 0) { "Invalid listening event." }
        call("scrobble", mapOf("id" to songId, "time" to startedAtMs.toString(), "submission" to "true"), reportClient)
    }

    suspend fun playlists(): List<MusicPlaylist> =
        call("getPlaylists").optJSONObject("playlists")?.optJSONArray("playlist").objects().map {
            MusicPlaylist(it.getString("id"), it.optString("name", "Untitled playlist"), it.optInt("songCount"),
                it.stringOrNull("coverArt"), it.optInt("duration"))
        }.sortedBy { it.name.lowercase() }

    suspend fun playlistSongs(id: String): List<Song> =
        call("getPlaylist", mapOf("id" to id)).optJSONObject("playlist")?.optJSONArray("entry").songs()

    suspend fun recentAlbums(): List<MusicAlbum> =
        call("getAlbumList2", mapOf("type" to "newest", "size" to "20"))
            .optJSONObject("albumList2")?.optJSONArray("album").objects().map {
                MusicAlbum(it.getString("id"), it.optString("name", "Unknown album"), it.optString("artist", "Unknown artist"),
                    it.stringOrNull("coverArt"), it.optInt("year"))
            }

    suspend fun albumSongs(id: String): List<Song> =
        call("getAlbum", mapOf("id" to id)).optJSONObject("album")?.optJSONArray("song").songs()

    suspend fun search(query: String): List<Song> =
        call("search3", mapOf("query" to query, "songCount" to "100", "albumCount" to "0", "artistCount" to "0"))
            .optJSONObject("searchResult3")?.optJSONArray("song").songs()

    suspend fun favorites(): List<Song> = call("getStarred2").optJSONObject("starred2")?.optJSONArray("song").songs()
    suspend fun randomSongs(): List<Song> = call("getRandomSongs", mapOf("size" to "50")).optJSONObject("randomSongs")?.optJSONArray("song").songs()
    suspend fun setStar(song: Song, starred: Boolean) { call(if (starred) "star" else "unstar", mapOf("id" to song.id)) }

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { array ->
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }.orEmpty()

    private fun JSONArray?.songs(): List<Song> = objects().map {
        Song(it.getString("id"), it.optString("title", "Unknown title"), it.optString("artist", "Unknown artist"),
            it.optString("album"), it.stringOrNull("coverArt"), it.optInt("duration"), it.stringOrNull("starred") != null)
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }
}
