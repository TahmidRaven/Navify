package dev.sisyphus.navify

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AppUpdatesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val release = UpdateRelease("v9.0.0", "Fixture notes", 123, "a".repeat(64))
    private class FakeSource(val result: UpdateRelease?, val fail: Boolean = false) : UpdateSource {
        var checks = 0; var downloads = 0
        override suspend fun findUpdate(installed: String): UpdateRelease? {
            checks++
            if (fail) throw UpdateException("Fixture connection unavailable.")
            return result
        }
        override suspend fun download(release: UpdateRelease, destination: File, progress: (Long) -> Unit) { downloads++; error("Checks must never download an APK") }
    }

    @Test fun manualChecksWorkWithoutAnAccountAndDailyChecksArePersistentOptInOnly() = runBlocking {
        val namespace = "updates-test-${System.nanoTime()}"
        val source = FakeSource(release)
        var updates = AppUpdates(context, namespace, source, false)
        try {
            assertFalse(updates.state.value.dailyChecks); assertEquals(0, source.checks)
            updates.check(background = true); assertEquals(0, source.checks)
            updates.check(); assertEquals(release, updates.state.value.release); assertEquals(1, source.checks)
            assertFalse(updates.state.value.ready); assertEquals(0, source.downloads)
            updates.setDailyChecks(true); updates.releaseForTest()
            val reopened = FakeSource(release)
            updates = AppUpdates(context, namespace, reopened, false)
            assertTrue(updates.state.value.dailyChecks); assertEquals(release, updates.state.value.release)
            updates.check(background = true); assertEquals(1, reopened.checks); assertEquals(0, reopened.downloads)
            updates.setDailyChecks(false)
        } finally { updates.releaseForTest() }
    }

    @Test fun failedAndRateLimitedChecksNeverClaimThatTheAppIsUpToDate() = runBlocking {
        val source = FakeSource(null, true)
        val updates = AppUpdates(context, "updates-error-${System.nanoTime()}", source, false)
        try {
            updates.check()
            assertEquals(0L, updates.state.value.lastCheckedAtMs)
            assertEquals("Fixture connection unavailable.", updates.state.value.message)
            assertFalse(updates.state.value.checking)
            updates.check(); assertEquals(1, source.checks)
            assertTrue(updates.state.value.message!!.contains("wait a minute"))
        } finally { updates.releaseForTest() }
    }
}
