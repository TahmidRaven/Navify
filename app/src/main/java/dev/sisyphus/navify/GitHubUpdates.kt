package dev.sisyphus.navify

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject

internal class UpdateException(message: String) : IOException(message)

internal interface UpdateSource {
    suspend fun findUpdate(installed: String): UpdateRelease?
    suspend fun download(release: UpdateRelease, destination: File, progress: (Long) -> Unit)
}

/** No Navidrome account, authentication headers, cookies or credentials enter this client. */
internal class GitHubUpdates(
    private val feed: HttpUrl = UPDATE_FEED,
    private val allowed: (HttpUrl) -> Boolean = ::trustedUpdateUrl,
    private val client: OkHttpClient = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(5, TimeUnit.MINUTES).build(),
) : UpdateSource {
    override suspend fun findUpdate(installed: String): UpdateRelease? {
        val current = UpdateVersion.parse(installed) ?: throw UpdateException("The installed version cannot be compared safely.")
        val releases = try { JSONArray(text(feed, 4 * 1024 * 1024)) }
            catch (error: UpdateException) { throw error }
            catch (_: Exception) { throw UpdateException("GitHub returned an unreadable release list.") }
        val candidate = (0 until releases.length()).mapNotNull { releases.optJSONObject(it) }
            .filter { !it.optBoolean("draft", true) }
            .mapNotNull { json -> UpdateVersion.parse(json.optString("tag_name"))?.let { it to json } }
            .filter { it.first > current }.maxByOrNull { it.first }?.second ?: return null
        return parseRelease(candidate)
    }

    private suspend fun parseRelease(json: JSONObject): UpdateRelease {
        try {
            val tag = json.getString("tag_name")
            require(tag.length <= 100 && UpdateVersion.parse(tag) != null)
            require(json.getString("html_url").toHttpUrlOrNull() == updateReleaseUrl(tag))
            val name = "Navify-${tag.removePrefix("v")}-debug.apk"
            val assets = json.getJSONArray("assets").let { array -> (0 until array.length()).map { array.getJSONObject(it) } }
            val apk = assets.single { it.optString("name") == name }
            require(apk.getString("browser_download_url").toHttpUrlOrNull() == updateAssetUrl(tag, name))
            val size = apk.getLong("size"); require(size in 1..MAX_UPDATE_BYTES)
            val digest = apk.optString("digest").takeIf { it != "null" && it.isNotEmpty() }
            val sha = if (digest != null) {
                require(digest.matches(Regex("sha256:[0-9a-fA-F]{64}")))
                digest.substringAfter(':').lowercase()
            } else {
                val sums = assets.single { it.optString("name") == "SHA256SUMS.txt" }
                val url = updateAssetUrl(tag, "SHA256SUMS.txt")
                require(sums.getString("browser_download_url").toHttpUrlOrNull() == url)
                val pattern = Regex("^([0-9a-fA-F]{64})\\s+\\*?${Regex.escape(name)}$")
                text(url, 64 * 1024).lineSequence().mapNotNull { pattern.matchEntire(it.trim())?.groupValues?.get(1) }.toList().single().lowercase()
            }
            return UpdateRelease(tag, json.optString("body").takeIf { it != "null" }.orEmpty().take(6_000), size, sha)
        } catch (error: UpdateException) { throw error }
        catch (_: Exception) { throw UpdateException("A newer release exists, but its Navify APK or checksum is missing or invalid. Check the official GitHub release.") }
    }

    private suspend fun text(url: HttpUrl, limit: Int): String = following(url) { response ->
        val body = response.body ?: throw UpdateException("GitHub returned an empty response.")
        body.byteStream().use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer); if (count == -1) break
                if (output.size() + count > limit) throw UpdateException("The update response is too large.")
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    override suspend fun download(release: UpdateRelease, destination: File, progress: (Long) -> Unit) {
        val task = currentCoroutineContext()
        try {
            following(release.apkUrl) { response ->
                try {
                val body = response.body ?: throw UpdateException("The APK download was empty.")
                val length = body.contentLength()
                if (length >= 0 && length != release.apkBytes) throw UpdateException("The APK size does not match its release.")
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                body.byteStream().use { input -> destination.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        task.ensureActive()
                        val count = input.read(buffer); if (count == -1) break
                        total += count
                        if (total > release.apkBytes || total > MAX_UPDATE_BYTES) throw UpdateException("The APK download exceeded its expected size.")
                        output.write(buffer, 0, count); digest.update(buffer, 0, count); progress(total)
                    }
                    output.fd.sync()
                } }
                task.ensureActive()
                if (total != release.apkBytes || digest.digest().hex() != release.sha256) throw UpdateException("The APK checksum or size did not match. Nothing was installed; retry the download.")
                } catch (error: Exception) { destination.delete(); throw error }
            }
        } catch (error: Exception) { destination.delete(); throw error }
    }

    private sealed interface Reply<out T> {
        data class Redirect(val location: String) : Reply<Nothing>
        data class Content<T>(val value: T) : Reply<T>
    }

    private suspend fun <T> following(initial: HttpUrl, read: (Response) -> T): T {
        var url = initial
        repeat(6) {
            if (!allowed(url)) throw UpdateException("The update URL is not a trusted HTTPS GitHub address.")
            val reply = exchange(url) { response ->
                when (response.code) {
                    301, 302, 303, 307, 308 -> Reply.Redirect(response.header("Location") ?: throw UpdateException("GitHub returned an invalid redirect."))
                    200 -> Reply.Content(read(response))
                    403, 429 -> throw UpdateException("GitHub has limited update requests. Please try again later.")
                    else -> throw UpdateException("GitHub update request failed (HTTP ${response.code}). Try again when connected.")
                }
            }
            when (reply) {
                is Reply.Content -> return reply.value
                is Reply.Redirect -> url = url.resolve(reply.location) ?: throw UpdateException("GitHub returned an invalid redirect.")
            }
        }
        throw UpdateException("The update request had too many redirects.")
    }

    private suspend fun <T> exchange(url: HttpUrl, read: (Response) -> T): T = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Navify-update-check").build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { continuation.resumeWith(Result.failure(UpdateException("Could not reach GitHub. Check your connection and try again."))) }
            override fun onResponse(call: Call, response: Response) { continuation.resumeWith(runCatching { response.use { read(it) } }) }
        })
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
