package dev.sisyphus.navify

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest

internal data class InstalledUpdateIdentity(val packageName: String, val versionCode: Long, val certificates: Set<String>)

@Suppress("DEPRECATION")
internal fun PackageInfo.updateVersionCode(): Long = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

@Suppress("DEPRECATION")
internal fun PackageInfo.updateCertificates(): Set<String> =
    (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures).orEmpty()
        .map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() }.toSet()

@Suppress("DEPRECATION")
internal fun installedUpdateIdentity(context: Context): InstalledUpdateIdentity {
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val info = context.packageManager.getPackageInfo(context.packageName, flags)
    return InstalledUpdateIdentity(context.packageName, info.updateVersionCode(), info.updateCertificates())
}

/** SHA/size detect corruption; package + current signing certificates enforce update identity. */
@Suppress("DEPRECATION")
internal fun validateUpdateApk(context: Context, file: File, release: UpdateRelease,
    installed: InstalledUpdateIdentity = installedUpdateIdentity(context)) {
    if (!file.isFile || file.length() != release.apkBytes) throw UpdateException("The downloaded APK is missing or incomplete. Download it again.")
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) { val count = input.read(buffer); if (count == -1) break; digest.update(buffer, 0, count) }
    }
    if (digest.digest().hex() != release.sha256) throw UpdateException("The downloaded APK checksum changed. Nothing was installed; download it again.")
    val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        ?: throw UpdateException("The download is not a valid Android APK.")
    if (archive.packageName != installed.packageName || archive.versionName != release.version || archive.updateVersionCode() <= installed.versionCode)
        throw UpdateException("The APK is not a newer version of this Navify installation.")
    if (archive.applicationInfo == null || archive.applicationInfo!!.minSdkVersion > Build.VERSION.SDK_INT)
        throw UpdateException("This update requires a newer Android version.")
    val certificates = archive.updateCertificates()
    if (certificates.isEmpty() || installed.certificates.isEmpty() || certificates != installed.certificates)
        throw UpdateException("The APK signing certificate does not match this installation. Nothing was installed.")
}

internal fun updateInstallIntent(context: Context, file: File): Intent {
    if (!context.packageManager.canRequestPackageInstalls()) {
        return Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return verifiedApkViewIntent(context, file)
}

internal fun verifiedApkViewIntent(context: Context, file: File): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.updates", file), "application/vnd.android.package-archive")
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
