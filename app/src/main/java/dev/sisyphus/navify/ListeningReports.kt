package dev.sisyphus.navify

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Process-owned outbox; neither UI lifecycle nor credentials are persisted in WorkManager data. */
internal class ListeningReports(
    private val context: Context,
    private val namespace: String = "listening-v1",
    private val autoSchedule: Boolean = true,
    private val savedAccount: () -> Account? = { AccountVault(context).load() },
) {
    private val supervisor = SupervisorJob()
    private val scope = CoroutineScope(supervisor + Dispatchers.IO)
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private val store = ListeningStore(context, "$namespace.db")
    private val lock = Mutex()
    @Volatile private var sessionAccount: Account? = null
    @Volatile private var directSync: Job? = null
    @Volatile private var activeSync: Job? = null
    private val enabledListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    val enabled get() = preferences.getBoolean("enabled", true)
    private val _state = MutableStateFlow(ListeningReportState(enabled))
    val state = _state.asStateFlow()
    private val network = context.getSystemService(ConnectivityManager::class.java)
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { requestSync() }
    }

    init {
        require(namespace.matches(Regex("[a-zA-Z0-9-]+")))
        launchSafely { refresh() }
        if (autoSchedule) runCatching { network.registerDefaultNetworkCallback(callback) }
    }

    fun signedIn(account: Account) {
        if (sessionAccount != account) activeSync?.cancel()
        sessionAccount = account
        preferences.edit().putBoolean("signedOut", false).apply()
        requestSync()
    }
    fun signedOut() {
        preferences.edit().putBoolean("signedOut", true).apply()
        sessionAccount = null
        directSync?.cancel()
        activeSync?.cancel()
        if (autoSchedule) WorkManager.getInstance(context).cancelUniqueWork(WORK)
        launchSafely { refresh("Sign in to the original account to sync queued plays.") }
    }
    fun setEnabled(value: Boolean) {
        preferences.edit().putBoolean("enabled", value).apply()
        // Flush the service counter at the toggle boundary, not its next 1-second tick.
        val notify = Runnable { enabledListeners.forEach { it() } }
        if (android.os.Looper.myLooper() == main.looper) notify.run() else main.post(notify)
        if (!value) {
            directSync?.cancel()
            activeSync?.cancel()
            if (autoSchedule) WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }
        launchSafely { refresh() }
        if (value) requestSync()
    }

    fun addEnabledListener(listener: () -> Unit) { enabledListeners.add(listener) }
    fun removeEnabledListener(listener: () -> Unit) { enabledListeners.remove(listener) }

    suspend fun enqueue(event: ListeningEvent) = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext
        store.add(event)
        refresh()
        if (autoSchedule) requestSync()
    }

    fun record(event: ListeningEvent) { launchSafely { enqueue(event) } }
    fun clearPending() {
        launchSafely { lock.withLock { store.clearPending(); refresh() } }
    }

    fun requestSync() {
        if (!autoSchedule || !enabled || preferences.getBoolean("signedOut", false)) return
        launchSafely {
            if (store.count(false) == 0) return@launchSafely
            // Appending preserves a wakeup even if a previous worker is just finishing.
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<ListeningSyncWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build())
            // Foreground playback/login can reach a local server even on Wi-Fi with no Internet validation.
            if (directSync?.isActive != true) directSync = launchSafely { sync() }
        }
    }

    private fun accountFor(owner: String): Account? {
        if (!enabled || preferences.getBoolean("signedOut", false)) return null
        val selected = sessionAccount
        val account = selected ?: savedAccount()
        return account?.takeIf { offlineOwner(it) == owner && sessionAccount == selected && enabled && !preferences.getBoolean("signedOut", false) }
    }

    /** Returns true only when a reachable authenticated source still has work or a retryable failure. */
    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            activeSync = currentCoroutineContext()[Job]
            try {
                if (!enabled || preferences.getBoolean("signedOut", false)) { refresh(); return@withLock false }
                var retry = false
                var waitingForLogin = false
                for (owner in store.owners()) {
                    val account = try { accountFor(owner) } catch (_: Exception) { null }
                    if (account == null) { waitingForLogin = true; continue }
                    val api = NavidromeApi(account)
                    for (event in store.pending(owner)) {
                        ensureActive()
                        if (accountFor(owner) != account) { waitingForLogin = true; break }
                        try {
                            api.scrobble(event.songId, event.startedAtMs)
                            // Acknowledged UUID tombstones prevent normal resends, including after restart.
                            store.acknowledge(event.id)
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { retry = true; break }
                    }
                    if (store.pending(owner, 1).isNotEmpty()) retry = true
                }
                refresh(when {
                    retry -> "Queued plays are waiting for the server. Check the connection/login and retry."
                    waitingForLogin -> "Sign in to the original account to sync queued plays."
                    else -> null
                })
                retry
            } finally { activeSync = null }
        }
    }

    private fun refresh(message: String? = null) {
        _state.value = ListeningReportState(enabled, store.count(false), store.count(true), message)
    }

    private fun launchSafely(action: suspend () -> Unit): Job = scope.launch {
        try { action() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { _state.value = _state.value.copy(message = "Listening history could not be updated. Playback can continue; check device storage and retry.") }
    }

    suspend fun releaseForTest() {
        if (autoSchedule) runCatching { network.unregisterNetworkCallback(callback) }
        supervisor.cancelAndJoin(); store.close()
    }

    companion object {
        private const val WORK = "navify-listening-sync-v1"
        @Volatile private var instance: ListeningReports? = null
        fun get(context: Context): ListeningReports = instance ?: synchronized(this) {
            instance ?: ListeningReports(context.applicationContext).also { instance = it }
        }
    }
}

class ListeningSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        if (ListeningReports.get(applicationContext).sync()) Result.retry() else Result.success()
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { Result.retry() }
}
