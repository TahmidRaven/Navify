package dev.sisyphus.navify

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.*
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Public GitHub metadata only. Checks are opt-in; downloads/installation are always manual. */
internal class AppUpdates(
    private val context: Context,
    private val namespace: String = "updates-v1",
    private val source: UpdateSource = GitHubUpdates(),
    private val autoSchedule: Boolean = true,
    private val installedVersion: String = BuildConfig.VERSION_NAME,
) {
    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(supervisor + Dispatchers.IO)
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val files = File(context.cacheDir, "updates/ready")
    private val pending = File(context.cacheDir, "updates/pending")
    private var downloadJob: Job? = null
    private var lastAttemptMs = 0L
    private val cachedRelease = runCatching {
        preferences.getString("release", null)?.let(UpdateRelease::decode)?.takeIf {
            UpdateVersion.parse(it.tag)!! > (UpdateVersion.parse(installedVersion) ?: return@takeIf false)
        }
    }.getOrNull()
    private val _state = MutableStateFlow(AppUpdateState(preferences.getBoolean("daily", false),
        lastCheckedAtMs = preferences.getLong("lastChecked", 0), release = cachedRelease))
    val state = _state.asStateFlow()

    init {
        require(namespace.matches(Regex("[a-zA-Z0-9-]+")))
        launchSafely {
            pending.listFiles()?.filter { it.isFile && it.extension == "part" && System.currentTimeMillis() - it.lastModified() > TimeUnit.DAYS.toMillis(1) }
                ?.forEach { it.delete() }
        }
        if (autoSchedule && state.value.dailyChecks) schedule()
        cachedRelease?.let { release -> launchSafely {
            val file = readyFile(release)
            if (file.exists()) runCatching { validateUpdateApk(context, file, release) }.onSuccess {
                _state.update { if (it.release == release) it.copy(ready = true) else it }
            }
        } }
    }

    fun setDailyChecks(enabled: Boolean) {
        preferences.edit().putBoolean("daily", enabled).apply()
        _state.update { it.copy(dailyChecks = enabled) }
        if (!autoSchedule) return
        if (enabled) { schedule(); checkNow() }
        else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    private fun schedule() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AppUpdateWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    fun checkNow() { launchSafely { check() } }

    suspend fun check(background: Boolean = false) = withContext(Dispatchers.IO) {
        if (!lock.tryLock()) return@withContext
        try {
            if (background && !preferences.getBoolean("daily", false)) return@withContext
            val now = System.currentTimeMillis()
            // A public unauthenticated GitHub connection is limited; do not hammer it.
            if (now - lastAttemptMs in 0..59_999) {
                if (!background) _state.update { it.copy(message = "Please wait a minute before checking again.") }
                return@withContext
            }
            lastAttemptMs = now
            _state.update { it.copy(checking = true, message = null) }
            val release = source.findUpdate(installedVersion)
            preferences.edit().putLong("lastChecked", now).apply {
                if (release == null) remove("release") else putString("release", release.encode())
            }.apply()
            val ready = release?.let { candidate ->
                readyFile(candidate).takeIf(File::exists)?.let { file -> runCatching { validateUpdateApk(context, file, candidate) }.isSuccess }
            } == true
            _state.update { it.copy(release = release, lastCheckedAtMs = now, ready = ready,
                message = if (release == null) "You're up to date." else "A newer Navify release is available.") }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.update { it.copy(message = safeMessage(error)) } }
        finally { _state.update { it.copy(checking = false) }; lock.unlock() }
    }

    fun download() {
        if (downloadJob?.isActive == true) return
        downloadJob = launchSafely {
            lock.withLock {
                val release = state.value.release ?: return@withLock
                pending.mkdirs(); files.mkdirs()
                val temporary = File(pending, "${UUID.randomUUID()}.part")
                _state.update { it.copy(downloading = true, downloadedBytes = 0, ready = false, message = null) }
                try {
                    val task = currentCoroutineContext()
                    source.download(release, temporary) { count -> task.ensureActive(); _state.update { it.copy(downloadedBytes = count) } }
                    ensureActive()
                    validateUpdateApk(context, temporary, release)
                    val target = readyFile(release)
                    if (target.exists() && !target.delete()) throw UpdateException("Could not replace the update cache. Try again.")
                    if (!temporary.renameTo(target)) throw UpdateException("Could not save the verified APK. Check device storage and retry.")
                    // This directory contains only Navify's replaceable app-update cache.
                    files.listFiles()?.filter { it != target && it.isFile && it.extension == "apk" }?.forEach { it.delete() }
                    _state.update { it.copy(ready = true, message = "Update verified. Tap Install update when you're ready.") }
                } finally {
                    temporary.delete()
                    _state.update { it.copy(downloading = false) }
                }
            }
        }
    }

    fun cancelDownload() { downloadJob?.cancel(); _state.update { it.copy(message = "Update download cancelled. Your music downloads are unchanged.") } }

    fun install() { launchSafely {
        lock.withLock {
            val release = state.value.release ?: return@withLock
            if (!state.value.ready) return@withLock
            val file = readyFile(release)
            try { validateUpdateApk(context, file, release) }
            catch (error: Exception) { _state.update { it.copy(ready = false) }; throw error }
            withContext(Dispatchers.Main) {
                val allowed = context.packageManager.canRequestPackageInstalls()
                context.startActivity(updateInstallIntent(context, file))
                _state.update { it.copy(message = if (allowed) "Finish the update in Android's installer. You can cancel there."
                    else "Allow updates from Navify in Android Settings, return here, then tap Install update again.") }
            }
        }
    } }

    fun viewRelease() {
        val url = state.value.release?.pageUrl?.toString() ?: "https://github.com/$UPDATE_REPOSITORY/releases"
        try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { _state.update { it.copy(message = "No browser is available to open the official GitHub release.") } }
    }

    private fun readyFile(release: UpdateRelease) = File(files, "${release.version}-${release.sha256.take(12)}.apk")
    private fun safeMessage(error: Exception) = if (error is UpdateException) error.message else "App updates could not be completed. Check the connection and device storage, then retry."
    private fun launchSafely(action: suspend CoroutineScope.() -> Unit): Job = scope.launch {
        try { action() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { _state.update { it.copy(message = safeMessage(error)) } }
    }
    suspend fun releaseForTest() { supervisor.cancelAndJoin() }

    companion object {
        internal const val WORK = "navify-app-update-check-v1"
        @Volatile private var instance: AppUpdates? = null
        fun get(context: Context): AppUpdates = instance ?: synchronized(this) {
            instance ?: AppUpdates(context.applicationContext).also { instance = it }
        }
    }
}

class AppUpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        // Failed automatic checks wait for the next daily opportunity; no retry storm
        // against GitHub's public rate limit, and never any background APK download.
        AppUpdates.get(applicationContext).check(background = true)
        return Result.success()
    }
}
