package dev.sisyphus.navify

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

/** Version names select candidates; Android version codes are checked in the actual APK. */
internal data class UpdateVersion(val numbers: List<Long>, val prerelease: List<String>) : Comparable<UpdateVersion> {
    override fun compareTo(other: UpdateVersion): Int {
        numbers.zip(other.numbers).forEach { (a, b) -> if (a != b) return a.compareTo(b) }
        if (prerelease.isEmpty() || other.prerelease.isEmpty()) return when {
            prerelease.isEmpty() && other.prerelease.isEmpty() -> 0
            prerelease.isEmpty() -> 1
            else -> -1
        }
        prerelease.zip(other.prerelease).forEach { (a, b) ->
            val numericA = a.all(Char::isDigit); val numericB = b.all(Char::isDigit)
            val order = when {
                numericA && numericB -> a.length.compareTo(b.length).takeIf { it != 0 } ?: a.compareTo(b)
                numericA -> -1
                numericB -> 1
                else -> a.compareTo(b)
            }
            if (order != 0) return order
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    companion object {
        fun parse(raw: String): UpdateVersion? {
            val match = Regex("^v?(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$").matchEntire(raw) ?: return null
            val numbers = (1..3).map { match.groupValues[it].toLongOrNull() ?: return null }
            val pre = match.groupValues[4].takeIf(String::isNotEmpty)?.split('.').orEmpty()
            if (pre.any { it.length > 1 && it.all(Char::isDigit) && it.startsWith('0') }) return null
            return UpdateVersion(numbers, pre)
        }
    }
}

internal const val UPDATE_REPOSITORY = "TahmidRaven/Navify"
internal const val MAX_UPDATE_BYTES = 150L * 1024 * 1024
internal val UPDATE_FEED = "https://api.github.com/repos/$UPDATE_REPOSITORY/releases?per_page=100".toHttpUrl()

internal fun updateReleaseUrl(tag: String): HttpUrl = "https://github.com/".toHttpUrl().newBuilder()
    .addPathSegments(UPDATE_REPOSITORY).addPathSegments("releases/tag").addPathSegment(tag).build()
internal fun updateAssetUrl(tag: String, name: String): HttpUrl = "https://github.com/".toHttpUrl().newBuilder()
    .addPathSegments(UPDATE_REPOSITORY).addPathSegments("releases/download").addPathSegment(tag).addPathSegment(name).build()
internal fun trustedUpdateUrl(url: HttpUrl): Boolean = url.scheme == "https" && url.port == 443 &&
    url.username.isEmpty() && url.password.isEmpty() && url.fragment == null && url.host in setOf(
        "api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com",
        "github-releases.githubusercontent.com")

internal data class UpdateRelease(val tag: String, val notes: String, val apkBytes: Long, val sha256: String) {
    val version get() = tag.removePrefix("v")
    val apkName get() = "Navify-$version-debug.apk"
    val apkUrl get() = updateAssetUrl(tag, apkName)
    val pageUrl get() = updateReleaseUrl(tag)
    init {
        require(UpdateVersion.parse(tag) != null && tag.length <= 100)
        require(apkBytes in 1..MAX_UPDATE_BYTES && sha256.matches(Regex("[0-9a-f]{64}")))
        require(notes.length <= 6_000)
    }
    fun encode(): String = JSONObject().put("tag", tag).put("notes", notes).put("bytes", apkBytes).put("sha256", sha256).toString()
    companion object {
        fun decode(text: String): UpdateRelease = JSONObject(text).let {
            UpdateRelease(it.getString("tag"), it.getString("notes"), it.getLong("bytes"), it.getString("sha256"))
        }
    }
}

internal data class AppUpdateState(
    val dailyChecks: Boolean = false,
    val checking: Boolean = false,
    val lastCheckedAtMs: Long = 0,
    val release: UpdateRelease? = null,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0,
    val ready: Boolean = false,
    val message: String? = null,
)
