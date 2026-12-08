package dev.sisyphus.navify

import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GitHubUpdatesTest {
    private val bytes = "fixture APK bytes, never an installable package".toByteArray()
    private val sha get() = MessageDigest.getInstance("SHA-256").digest(bytes).hex()
    private fun release(tag: String = "v0.4.0", digest: Boolean = true) = JSONObject()
        .put("tag_name", tag).put("draft", false).put("prerelease", true).put("body", "Fixture release notes")
        .put("html_url", updateReleaseUrl(tag).toString()).put("assets", JSONArray().put(JSONObject()
            .put("name", "Navify-${tag.removePrefix("v")}-debug.apk").put("size", bytes.size)
            .put("browser_download_url", updateAssetUrl(tag, "Navify-${tag.removePrefix("v")}-debug.apk").toString())
            .apply { if (digest) put("digest", "sha256:$sha") }))
    // Every HTTP request, including canonical GitHub/CDN URLs, is rewritten to the
    // loopback mock before any socket opens. No real GitHub or Navidrome traffic.
    private fun api(server: MockWebServer) = GitHubUpdates(client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .addInterceptor { chain ->
            val old = chain.request().url
            val local = server.url(old.encodedPath).newBuilder().encodedQuery(old.encodedQuery).build()
            chain.proceed(chain.request().newBuilder().url(local).build())
        }.build())

    @Test fun selectsHighestNewerPublishedVersionIncludingPrereleases() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(JSONArray().put(release("v0.4.0")).put(release("v0.10.0"))
                .put(release("v9.0.0").put("draft", true)).toString()))
            val found = api(server).findUpdate("0.3.0")!!
            assertEquals("0.10.0", found.version); assertEquals(sha, found.sha256)
            val request = server.takeRequest()
            assertEquals("/repos/TahmidRaven/Navify/releases", request.requestUrl!!.encodedPath)
            assertNull(request.getHeader("Authorization")); assertNull(request.getHeader("Cookie"))
            assertEquals("100", request.requestUrl!!.queryParameter("per_page"))
        }
    }
    @Test fun equalAndOlderReleasesNeverOfferDowngrades() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(JSONArray().put(release("v0.4.0")).put(release("v0.3.0")).toString()))
            assertNull(api(server).findUpdate("0.4.0")); assertEquals(1, server.requestCount)
        }
    }
    @Test fun anotherRepositoryCannotSupplyTheApk() = runBlocking {
        MockWebServer().use { server ->
            val json = release(); json.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://github.com/other/repo/releases/download/v0.4.0/evil.apk")
            server.enqueue(MockResponse().setBody(JSONArray().put(json).toString()))
            try { api(server).findUpdate("0.3.0"); fail("Wrong repository must fail") } catch (_: UpdateException) { }
            assertEquals(1, server.requestCount)
        }
    }
    @Test fun legacyReleaseUsesExactSha256SumsEntryWhenAssetDigestIsMissing() = runBlocking {
        MockWebServer().use { server ->
            val json = release(digest = false)
            json.getJSONArray("assets").put(JSONObject().put("name", "SHA256SUMS.txt")
                .put("browser_download_url", updateAssetUrl("v0.4.0", "SHA256SUMS.txt").toString()))
            server.enqueue(MockResponse().setBody(JSONArray().put(json).toString()))
            server.enqueue(MockResponse().setBody("$sha  Navify-0.4.0-debug.apk\n"))
            assertEquals(sha, api(server).findUpdate("0.3.0")!!.sha256)
            server.takeRequest(); assertEquals("/TahmidRaven/Navify/releases/download/v0.4.0/SHA256SUMS.txt", server.takeRequest().path)
        }
    }
    @Test fun missingChecksumCannotBecomeAnInstallableCandidate() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(JSONArray().put(release(digest = false)).toString()))
            try { api(server).findUpdate("0.3.0"); fail("Checksum required") } catch (_: UpdateException) { }
            assertEquals(1, server.requestCount)
        }
    }
    @Test fun untrustedRedirectIsRejectedBeforeAnotherRequest() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://evil.example/payload"))
            try { api(server).findUpdate("0.3.0"); fail("Redirect host must be checked") } catch (_: UpdateException) { }
            assertEquals(1, server.requestCount)
        }
    }
    @Test fun verifiedDownloadFollowsTrustedCdnAndReportsProgress() = runBlocking {
        MockWebServer().use { server ->
            val file = File.createTempFile("navify-update", ".part")
            try {
                server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://release-assets.githubusercontent.com/fixture"))
                server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
                var progress = 0L
                api(server).download(UpdateRelease("v0.4.0", "", bytes.size.toLong(), sha), file) { progress = it }
                assertArrayEquals(bytes, file.readBytes()); assertEquals(bytes.size.toLong(), progress); assertEquals(2, server.requestCount)
            } finally { file.delete() }
        }
    }
    @Test fun corruptDownloadIsDeletedAndCannotBeInstalled() = runBlocking {
        MockWebServer().use { server ->
            val file = File.createTempFile("navify-corrupt-update", ".part")
            try {
                server.enqueue(MockResponse().setBody(Buffer().write(bytes)))
                try { api(server).download(UpdateRelease("v0.4.0", "", bytes.size.toLong(), "0".repeat(64)), file) { }; fail("Bad checksum must fail") } catch (_: UpdateException) { }
                assertFalse(file.exists())
            } finally { file.delete() }
        }
    }
    @Test fun publicRateLimitProducesSafeActionableFailure() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403).setBody("Untrusted arbitrary server message"))
            try { api(server).findUpdate("0.3.0"); fail("Rate limiting must fail") }
            catch (error: UpdateException) { assertTrue(error.message!!.contains("try again later")); assertFalse(error.message!!.contains("Untrusted")) }
        }
    }
}
