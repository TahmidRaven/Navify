package dev.sisyphus.navify

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class LyricLine(val text: String, val startMs: Long? = null, val endMs: Long? = null)

data class SongLyrics(val lines: List<LyricLine>, val synced: Boolean, val language: String = "und") {
    /** Track time, not time spent looking at the screen. Pauses and seeks need no special timer. */
    fun activeLineAt(positionMs: Long): Int {
        if (!synced) return -1
        val index = lines.indexOfLast { it.startMs != null && it.startMs <= positionMs }
        if (index < 0) return -1
        return if (lines[index].endMs?.let { positionMs >= it } == true) -1 else index
    }
}

data class LyricsState(val songId: String? = null, val loading: Boolean = false,
    val lyrics: SongLyrics? = null, val message: String? = null)

internal data class LyricsKey(val owner: String, val songId: String)

/** Main-scope state, bounded session-only cache, cancellation and stale-account/track protection. */
internal class LyricsLoader(private val scope: CoroutineScope) {
    private val mutableState = MutableStateFlow(LyricsState())
    val state = mutableState.asStateFlow()
    private val cache = LinkedHashMap<LyricsKey, SongLyrics?>()
    private var job: Job? = null
    private var generation = 0
    private var current: LyricsKey? = null

    fun load(key: LyricsKey, force: Boolean = false, fetch: suspend () -> SongLyrics?) {
        if (!force && current == key && (mutableState.value.loading || mutableState.value.message == null)) return
        cancel()
        current = key
        if (!force && cache.containsKey(key)) {
            mutableState.value = LyricsState(key.songId, lyrics = cache[key])
            return
        }
        val request = generation
        mutableState.value = LyricsState(key.songId, loading = true)
        job = scope.launch {
            try {
                val result = fetch()
                if (request != generation) return@launch
                cache.remove(key)
                cache[key] = result
                while (cache.size > 16) cache.remove(cache.keys.first())
                mutableState.value = LyricsState(key.songId, lyrics = result)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (request == generation) mutableState.value = LyricsState(key.songId,
                    message = "Lyrics could not be loaded. Check your connection and try again.")
            }
        }
    }

    fun unavailable(songId: String) {
        cancel()
        mutableState.value = LyricsState(songId, message = "Connect to this song's original server account to load lyrics. Offline lyric storage is not available yet.")
    }

    fun cancel() {
        generation++
        job?.cancel()
        job = null
        current = null
        mutableState.value = LyricsState()
    }

    fun clear() { cancel(); cache.clear() }
}

/** OpenSubsonic songLyrics v1; no provider URLs or credentials leave the selected server. */
internal fun parseSongLyrics(root: JSONObject): SongLyrics? {
    val entries = root.optJSONObject("lyricsList")?.optJSONArray("structuredLyrics") ?: return null
    require(entries.length() <= 100) { "Too many lyric variants" }
    val variants = (0 until entries.length()).mapNotNull { index ->
        val entry = entries.optJSONObject(index) ?: return@mapNotNull null
        if (entry.optString("kind", "main") !in listOf("", "main")) return@mapNotNull null
        val raw = entry.optJSONArray("line") ?: return@mapNotNull null
        require(raw.length() <= 2000) { "Too many lyric lines" }
        val synced = entry.optBoolean("synced")
        val offset = entry.optLong("offset", 0).coerceIn(-86_400_000, 86_400_000)
        val lines = (0 until raw.length()).mapNotNull { lineIndex ->
            val line = raw.optJSONObject(lineIndex) ?: return@mapNotNull null
            val text = line.optString("value", "")
            require(text.length <= 4096) { "Lyric line is too long" }
            if (synced) {
                val start = line.optLong("start", -1).takeIf { it in 0..86_400_000 } ?: return@mapNotNull null
                val end = line.optLong("end", -1).takeIf { it in start..86_400_000 }
                // OpenSubsonic: positive offset displays earlier; apply it to seeking too.
                LyricLine(text, (start - offset).coerceAtLeast(0), end?.let { (it - offset).coerceAtLeast(0) })
            } else if (text.isNotBlank()) LyricLine(text) else null
        }.let { if (synced) it.sortedBy { line -> line.startMs } else it }
        if (lines.none { it.text.isNotBlank() }) null
        else SongLyrics(lines, synced, entry.optString("lang", "und").ifBlank { "und" })
    }
    return variants.firstOrNull { it.synced } ?: variants.firstOrNull()
}
