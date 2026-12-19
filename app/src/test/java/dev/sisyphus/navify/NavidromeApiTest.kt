package dev.sisyphus.navify

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class NavidromeApiTest {
    private lateinit var server: MockWebServer
    private lateinit var account: Account
    private lateinit var api: NavidromeApi

    @Before fun setup() {
        server = MockWebServer().apply { start() }
        account = Account(server.url("/").toString(), "test-listener", "unit-test-secret")
        api = NavidromeApi(account, saltFactory = { "fixed-test-salt" })
    }
    @After fun cleanup() { server.shutdown() }

    private fun respond(payload: String) {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json")
            .setBody("""{"subsonic-response":{"status":"ok",$payload}}"""))
    }

    @Test fun `authentication uses salted token and never sends password`() = runBlocking {
        respond("\"version\":\"1.16.1\"")
        api.ping()
        val request = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/rest/ping.view", request.requestUrl!!.encodedPath)
        assertEquals("test-listener", request.requestUrl!!.queryParameter("u"))
        assertEquals("ec82f284af7907e6519956bd966c9b35", request.requestUrl!!.queryParameter("t"))
        assertEquals("fixed-test-salt", request.requestUrl!!.queryParameter("s"))
        assertEquals("Navify", request.requestUrl!!.queryParameter("c"))
        assertFalse(request.path!!.contains("unit-test-secret"))
        assertNull(request.requestUrl!!.queryParameter("p"))
    }

    @Test fun `playlists are parsed and sorted without losing server counts`() = runBlocking {
        respond(""""playlists":{"playlist":[{"id":"b","name":"Rlyeh","songCount":40,"coverArt":"cover-b"},{"id":"a","name":"Dopamine","songCount":37}]}""")
        val playlists = api.playlists()
        assertEquals(listOf("Dopamine", "Rlyeh"), playlists.map { it.name })
        assertEquals(40, playlists[1].count)
        assertEquals("cover-b", playlists[1].coverArt)
        assertNull(playlists[0].coverArt)
    }

    @Test fun `lyrics use authenticated song id endpoint so server plugins can participate`() = runBlocking {
        respond(""""lyricsList":{"structuredLyrics":[{"synced":true,"line":[{"start":1250,"value":"Sample line"}]}]}""")
        val lyrics = api.lyrics("song/id & unicode আলো")!!
        val request = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/rest/getLyricsBySongId.view", request.requestUrl!!.encodedPath)
        assertEquals("song/id & unicode আলো", request.requestUrl!!.queryParameter("id"))
        assertNotNull(request.requestUrl!!.queryParameter("t"))
        assertNull(request.requestUrl!!.queryParameter("p"))
        assertFalse(request.path!!.contains(account.password))
        assertEquals(1250L, lyrics.lines.single().startMs)
    }

    @Test fun `empty lyric responses are not network failures`() = runBlocking {
        respond(""""lyricsList":{"structuredLyrics":[]}""")
        assertNull(api.lyrics("song"))
    }

    @Test fun `oversized lyrics responses are bounded without exposing remote text`() = runBlocking {
        server.enqueue(MockResponse().setBody("x".repeat(1024 * 1024 + 1)))
        try { api.lyrics("song"); fail("Expected bounded lyrics response") }
        catch (error: NavidromeException) { assertEquals("The lyrics response is too large.", error.message) }
    }

    @Test fun `playlist order and duplicate entries are preserved in queue input`() = runBlocking {
        respond(""""playlist":{"entry":[{"id":"two","title":"Second","artist":"Artist","duration":168},{"id":"one","title":"First","artist":"Artist","duration":236},{"id":"two","title":"Second","artist":"Artist","duration":168}]}""")
        val tracks = api.playlistSongs("playlist-id")
        assertEquals(listOf("two", "one", "two"), tracks.map { it.id })
        assertEquals(listOf(168, 236, 168), tracks.map { it.duration })
        assertEquals("playlist-id", server.takeRequest().requestUrl!!.queryParameter("id"))
    }

    @Test fun `empty favorites and playlists are valid responses`() = runBlocking {
        respond("\"playlists\":{}")
        respond("\"starred2\":{}")
        assertTrue(api.playlists().isEmpty())
        assertTrue(api.favorites().isEmpty())
    }

    @Test fun `search handles unicode and URL-sensitive characters`() = runBlocking {
        respond(""""searchResult3":{"song":[{"id":"s","title":"右肩の蝶","artist":"noripy","starred":"2026-01-01T00:00:00Z"}]}""")
        val result = api.search("右肩 & + / ?")
        assertEquals("右肩の蝶", result.single().title)
        assertTrue(result.single().starred)
        assertEquals("右肩 & + / ?", server.takeRequest().requestUrl!!.queryParameter("query"))
    }

    @Test fun `server errors are translated without echoing sensitive response text`() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"failed","error":{"code":40,"message":"secret details should never appear"}}}"""))
        try {
            api.ping()
            fail("Expected rejected credentials")
        } catch (error: NavidromeException) {
            assertTrue(error.message!!.contains("username and password"))
            assertFalse(error.message!!.contains("secret details"))
        }
    }

    @Test fun `HTML login pages are not accepted as a successful connection`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>Not the API</html>"))
        try { api.ping(); fail("Expected a protocol error") }
        catch (error: NavidromeException) { assertTrue(error.message!!.contains("server address")) }
    }

    @Test fun `HTTP failures have safe actionable messages`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("private proxy diagnostics"))
        try { api.ping(); fail("Expected HTTP failure") }
        catch (error: NavidromeException) {
            assertTrue(error.message!!.contains("503"))
            assertFalse(error.message!!.contains("private proxy"))
        }
    }

    @Test(timeout = 10_000) fun `canceling a delayed body promptly cancels the call and closes its response`() = runBlocking {
        val bodyStarted = CountDownLatch(1)
        val bodyClosed = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val response = chain.proceed(chain.request())
            val body = response.body!!
            val trackedSource = object : ForwardingSource(body.source()) {
                override fun read(sink: Buffer, byteCount: Long): Long {
                    bodyStarted.countDown()
                    return super.read(sink, byteCount)
                }

                override fun close() {
                    try { super.close() }
                    finally { bodyClosed.countDown() }
                }
            }.buffer()
            response.newBuilder().body(object : ResponseBody() {
                override fun contentType() = body.contentType()
                override fun contentLength() = body.contentLength()
                override fun source() = trackedSource
            }).build()
        }.build()
        server.enqueue(MockResponse()
            .setBody("""{"subsonic-response":{"status":"ok"}}""")
            .setBodyDelay(3, TimeUnit.SECONDS))
        val delayedApi = NavidromeApi(account, client, saltFactory = { "s" })
        val request = launch(Dispatchers.IO) { delayedApi.ping() }
        try {
            assertNotNull(server.takeRequest(2, TimeUnit.SECONDS))
            assertTrue("Response body reading must have started", bodyStarted.await(2, TimeUnit.SECONDS))
            request.cancel()
            withTimeout(1_000) { request.join() }
            assertTrue(request.isCancelled)
            assertTrue("Canceled response body must be closed promptly", bodyClosed.await(1, TimeUnit.SECONDS))
        } finally {
            withTimeout(5_000) { request.cancelAndJoin() }
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    @Test fun `subdirectory deployments retain their base path`() {
        val scoped = NavidromeApi(account.copy(server = server.url("/music").toString()), saltFactory = { "s" })
        assertEquals("/music/rest/ping.view", scoped.url("ping").toHttpUrl().encodedPath)
    }

    @Test fun `cover URLs are stable for UI recomposition`() {
        var calls = 0
        val client = NavidromeApi(account, saltFactory = { "s-${calls++}" })
        val first = client.cover("album-cover")
        repeat(10) { assertEquals(first, client.cover("album-cover")) }
        assertEquals(1, calls)
        assertNull(client.cover(null))
    }

    @Test fun `stream requests retain original audio and encode song ids safely`() {
        val url = api.stream(Song("id/with spaces&?", "Song", "Artist")).toHttpUrl()
        assertEquals("/rest/stream.view", url.encodedPath)
        assertEquals("raw", url.queryParameter("format"))
        assertEquals("id/with spaces&?", url.queryParameter("id"))
    }

    @Test fun `invalid and credential-bearing server addresses are rejected`() {
        for (url in listOf("not-a-url", "file:///data/private", "http://user:password@example.invalid", "https://example.invalid/?token=secret")) {
            try { normalizeServer(url); fail("Expected rejection") }
            catch (_: IllegalArgumentException) { }
        }
    }

    @Test fun `cleartext classification follows normalized schemes including noncanonical HTTP`() {
        for (url in listOf(
            "http://example.invalid", "HTTP://example.invalid", "HtTp://example.invalid/music",
            "http:/example.invalid", "HTTP:/example.invalid/music", "http:example.invalid",
            "  http://example.invalid/music  ", "http:\\example.invalid",
        )) {
            assertEquals("http", normalizeServer(url).scheme)
            assertTrue("Expected cleartext classification for $url", isCleartextServer(url))
        }
        for (url in listOf("https://example.invalid", "HTTPS://example.invalid", "https:/example.invalid")) {
            assertEquals("https", normalizeServer(url).scheme)
            assertFalse(isCleartextServer(url))
        }
    }

    @Test fun `cleartext classification safely rejects invalid server addresses`() {
        for (url in listOf(
            "", "not-a-url", "http://", "file:///data/private",
            "http://user:password@example.invalid", "http://example.invalid/?token=secret",
        )) {
            assertFalse(isCleartextServer(url))
        }
    }

    @Test fun `account debug string redacts password`() {
        assertFalse(account.toString().contains("unit-test-secret"))
        assertTrue(account.toString().contains("<redacted>"))
    }

    @Test fun `duration labels handle short and invalid durations`() {
        assertEquals("0:00", formatDuration(-1))
        assertEquals("0:00", formatDuration(0))
        assertEquals("2:48", formatDuration(168))
        assertEquals("59:59", formatDuration(3599))
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("1:01:01", formatDuration(3661))
        assertEquals("12:05:09", formatDuration(43509))
        assertEquals("100:00:00", formatDuration(360000))
    }
}
