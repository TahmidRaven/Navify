package dev.sisyphus.navify

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LyricsTest {
    private fun parse(value: String) = parseSongLyrics(JSONObject("""{"lyricsList":{"structuredLyrics":$value}}"""))

    @Test fun `synced variants take priority and positive offsets move lyrics earlier`() {
        val lyrics = parse("""[{"synced":false,"line":[{"value":"Plain"}]},{"lang":"eng","synced":true,"offset":100,"line":[{"start":2000,"value":"Second"},{"start":1000,"value":"First"}]}]""")!!
        assertTrue(lyrics.synced)
        assertEquals(listOf(900L, 1900L), lyrics.lines.map { it.startMs })
        assertEquals(-1, lyrics.activeLineAt(899))
        assertEquals(0, lyrics.activeLineAt(900))
        assertEquals(1, lyrics.activeLineAt(1900))
        assertEquals(0, lyrics.activeLineAt(1000)) // seeking backwards
    }

    @Test fun `negative offsets move lyrics later and explicit gaps are not highlighted`() {
        val lyrics = parse("""[{"synced":true,"offset":-100,"line":[{"start":0,"end":500,"value":"One"},{"start":1000,"value":"Two"}]}]""")!!
        assertEquals(100L, lyrics.lines[0].startMs)
        assertEquals(-1, lyrics.activeLineAt(0))
        assertEquals(0, lyrics.activeLineAt(599))
        assertEquals(-1, lyrics.activeLineAt(600))
        assertEquals(1, lyrics.activeLineAt(1100))
    }

    @Test fun `plain lyrics preserve unicode and order without inventing timestamps`() {
        val lyrics = parse("""[{"synced":false,"line":[{"value":"আলো"},{"value":""},{"value":"右肩の蝶"}]}]""")!!
        assertFalse(lyrics.synced)
        assertEquals(listOf("আলো", "右肩の蝶"), lyrics.lines.map { it.text })
        assertTrue(lyrics.lines.all { it.startMs == null })
        assertEquals(-1, lyrics.activeLineAt(1000))
    }

    @Test fun `missing malformed and non main lyric entries are safe`() {
        assertNull(parseSongLyrics(JSONObject()))
        assertNull(parse("[]"))
        assertNull(parse("""[{"synced":true,"line":[{"value":"No timing"},{"start":-5,"value":"Bad timing"}]}]"""))
        assertNull(parse("""[{"kind":"translation","synced":false,"line":[{"value":"Translation only"}]}]"""))
    }

    @Test fun `blank timed lines retain instrumental gaps and timestamps are stable`() {
        val lyrics = parse("""[{"synced":true,"line":[{"start":0,"value":"A"},{"start":100,"value":""},{"start":200,"value":"B"}]}]""")!!
        assertEquals(3, lyrics.lines.size)
        assertEquals(1, lyrics.activeLineAt(150))
    }

    @Test fun `stale completion cannot replace a newer song and account caches are isolated`() = runBlocking {
        val loader = LyricsLoader(this)
        val gate = CompletableDeferred<Unit>()
        loader.load(LyricsKey("account-a", "old")) {
            withContext(NonCancellable) { gate.await() }
            SongLyrics(listOf(LyricLine("Old")), false)
        }
        yield()
        loader.load(LyricsKey("account-a", "new")) { SongLyrics(listOf(LyricLine("New")), false) }
        withTimeout(2000) { loader.state.first { it.songId == "new" && !it.loading } }
        gate.complete(Unit)
        yield()
        assertEquals("New", loader.state.value.lyrics!!.lines.single().text)
        var calls = 0
        loader.load(LyricsKey("account-b", "new")) { calls++; null }
        withTimeout(2000) { loader.state.first { !it.loading } }
        assertEquals(1, calls)
        assertNull(loader.state.value.lyrics)
        loader.clear()
    }

    @Test fun `empty results are cached retry is explicit and errors do not echo server text`() = runBlocking {
        val loader = LyricsLoader(this)
        val key = LyricsKey("a", "song")
        var calls = 0
        loader.load(key) { calls++; null }
        yield()
        loader.cancel()
        loader.load(key) { calls++; error("must use cache") }
        yield()
        assertEquals(1, calls)
        loader.load(key, force = true) { calls++; error("secret-private-response") }
        yield()
        assertEquals(2, calls)
        assertFalse(loader.state.value.message!!.contains("secret"))
        loader.clear()
    }
}
