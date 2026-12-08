package dev.sisyphus.navify

import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test

class UpdateInstallerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val apk get() = File(context.applicationInfo.sourceDir)
    private fun release(file: File) = UpdateRelease("v${BuildConfig.VERSION_NAME}", "Fixture notes", file.length(),
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).hex())
    private fun rejects(action: () -> Unit) { try { action(); fail("Unsafe APK must be rejected") } catch (_: UpdateException) { } }

    @Test fun actualSignedApkValidatesOnlyAsANewerMatchingPackageAndVersion() {
        val file = apk; val release = release(file); val identity = installedUpdateIdentity(context)
        validateUpdateApk(context, file, release, identity.copy(versionCode = identity.versionCode - 1))
        rejects { validateUpdateApk(context, file, release, identity) }
        rejects { validateUpdateApk(context, file, release, identity.copy(packageName = "fixture.wrong.package", versionCode = 0)) }
        rejects { validateUpdateApk(context, file, release.copy(tag = "v0.0.1"), identity.copy(versionCode = 0)) }
    }

    @Test fun mismatchedChecksumAndForeignSigningCertificateAreRejected() {
        val file = apk; val release = release(file); val identity = installedUpdateIdentity(context).copy(versionCode = 0)
        rejects { validateUpdateApk(context, file, release.copy(sha256 = "0".repeat(64)), identity) }
        rejects { validateUpdateApk(context, file, release, identity.copy(certificates = setOf("f".repeat(64)))) }
    }

    @Test fun installerSharesOnlyTheScopedReadyCacheWithTemporaryReadPermission() {
        val directory = File(context.cacheDir, "updates/ready").apply { mkdirs() }
        val file = File(directory, "provider-fixture.apk").apply { writeText("Fixture bytes, not installed") }
        val outside = File(context.cacheDir, "not-an-update-fixture.txt").apply { writeText("Private unrelated file") }
        try {
            val intent = verifiedApkViewIntent(context, file)
            assertEquals("content", intent.data!!.scheme)
            assertEquals("${context.packageName}.updates", intent.data!!.authority)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            context.contentResolver.openInputStream(intent.data!!)!!.use { assertArrayEquals(file.readBytes(), it.readBytes()) }
            try { FileProvider.getUriForFile(context, "${context.packageName}.updates", outside); fail("Other private files must not be shareable") }
            catch (_: IllegalArgumentException) { }
        } finally { file.delete(); outside.delete() }
    }
}
