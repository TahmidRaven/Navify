package dev.sisyphus.navify

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class UpdateVersionTest {
    private fun version(raw: String) = UpdateVersion.parse(raw)!!
    @Test fun comparesNumericPartsNotLexicographicText() { assertTrue(version("v0.10.0") > version("0.9.99")); assertTrue(version("1.0.0") > version("0.99.99")) }
    @Test fun stableIsNewerThanSamePrerelease() { assertTrue(version("1.0.0") > version("1.0.0-rc.9")) }
    @Test fun prereleaseIdentifiersUseSemanticOrdering() {
        val order = listOf("alpha", "alpha.1", "alpha.beta", "beta", "beta.2", "beta.11", "rc.1")
        order.zipWithNext().forEach { (a,b) -> assertTrue(version("1.0.0-$a") < version("1.0.0-$b")) }
    }
    @Test fun buildMetadataDoesNotMakeAnotherUpdate() { assertEquals(0, version("v1.2.3+first").compareTo(version("1.2.3+second"))) }
    @Test fun rejectsMalformedOverflowAndPathLikeTags() {
        listOf("", "latest", "1.2", "01.2.3", "1.2.3-01", "1.2.3/../evil", "999999999999999999999.0.0", "1.2.3\n").forEach { assertNull(it, UpdateVersion.parse(it)) }
    }
    @Test fun onlyTrustedHttpsHostsAreAllowed() {
        assertTrue(trustedUpdateUrl(UPDATE_FEED))
        assertTrue(trustedUpdateUrl("https://release-assets.githubusercontent.com/a?token=temporary".toHttpUrl()))
        listOf("http://github.com/a", "https://github.com.evil.example/a", "https://evil.example/a", "https://user:pass@github.com/a", "https://github.com:8443/a", "https://github.com/a#fragment").forEach {
            assertFalse(it, trustedUpdateUrl(it.toHttpUrl()))
        }
    }
    @Test fun cachedMetadataRoundTripsWithoutPersistingArbitraryUrls() {
        val release = UpdateRelease("v0.4.0", "Fixture notes", 123, "a".repeat(64))
        assertEquals(release, UpdateRelease.decode(release.encode()))
        assertEquals("https://github.com/TahmidRaven/Navify/releases/download/v0.4.0/Navify-0.4.0-debug.apk", release.apkUrl.toString())
        assertFalse(release.encode().contains("http"))
    }
}
