package dev.sisyphus.navify

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class ScrobbleApiTest {
    @Test fun reportsOneSubmissionWithOriginalMillisecondTimestamp() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}"""))
            val api = NavidromeApi(Account(server.url("/").toString(), "fixture-user", "fixture-password"), saltFactory = { "fixed-salt" })
            api.scrobble("song & one", 1_700_000_000_123)
            val request = server.takeRequest().requestUrl!!
            assertEquals("/rest/scrobble.view", request.encodedPath)
            assertEquals("song & one", request.queryParameter("id"))
            assertEquals("1700000000123", request.queryParameter("time"))
            assertEquals("true", request.queryParameter("submission"))
            assertEquals(subsonicToken("fixture-password", "fixed-salt"), request.queryParameter("t"))
            assertNull(request.queryParameter("p"))
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun rejectedScrobbleIsNotAcknowledgedOrSilentlyRetried() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"failed","error":{"code":40}}}"""))
            val api = NavidromeApi(Account(server.url("/").toString(), "fixture-user", "fixture-password"))
            try { api.scrobble("song-1", 1_700_000_000_000); fail("Rejected response must fail") }
            catch (error: NavidromeException) {
                assertFalse(error.message.orEmpty().contains("fixture-password"))
                assertFalse(error.message.orEmpty().contains("http"))
            }
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun redirectIsNotFollowedForStateChangingScrobble() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/other"))
            val api = NavidromeApi(Account(server.url("/").toString(), "fixture-user", "fixture-password"))
            try { api.scrobble("song-1", 1_700_000_000_000); fail("Redirect must fail") } catch (_: NavidromeException) { }
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun retryAfterZeroCannotTriggerAnInvisibleSecondSubmission() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok"}}"""))
            val api = NavidromeApi(Account(server.url("/").toString(), "fixture-user", "fixture-password"))
            try { api.scrobble("song-1", 1_700_000_000_000); fail("The outbox owns retries") } catch (_: NavidromeException) { }
            assertEquals(1, server.requestCount)
        }
    }
}
