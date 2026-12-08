package dev.sisyphus.navify

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.scheduler.Requirements
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request

/** Process-owned downloads. Index/URIs contain opaque IDs and metadata, never credentials or signed URLs. */
@UnstableApi
internal class OfflineLibrary(
    private val context: Context,
    private val namespace: String = "offline-v1",
    private val savedAccountProvider: () -> Account? = { AccountVault(context).load() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private val root = File(context.filesDir, namespace).apply { mkdirs() }
    private val art = File(root, "art").apply { mkdirs() }
    private val database = StandaloneDatabaseProvider(object : ContextWrapper(context) {
        override fun getDatabasePath(name: String): File = context.getDatabasePath("$namespace-$name")
    })
    private val catalog = OfflineCatalog(context, "$namespace-collections.db")
    private val executor = Executors.newFixedThreadPool(2)
    val cache = SimpleCache(File(root, "audio"), NoOpCacheEvictor(), database)
    @Volatile private var account: Account? = null
    @Volatile private var allowSavedAccount = true
    private var refreshJob: Job? = null
    private val _state = MutableStateFlow(OfflineState(wifiOnly = wifiOnly, limitBytes = limitBytes))
    val state = _state.asStateFlow()
    val wifiOnly get() = preferences.getBoolean("wifiOnly", true)
    val limitBytes get() = preferences.getLong("limitBytes", 5L * 1024 * 1024 * 1024)
    private val http = DefaultHttpDataSource.Factory().setUserAgent("Navify/${BuildConfig.VERSION_NAME}")
        .setConnectTimeoutMs(15_000).setReadTimeoutMs(30_000)
        .setContentTypePredicate { type -> type != null && (type.startsWith("audio/") || type.substringBefore(';') in listOf("application/octet-stream", "application/ogg")) }

    private val upstream = DataSource.Factory {
        val httpSource = http.createDataSource()
        val authenticated = object : DataSource by httpSource {
            private var publicUri: Uri? = null
            override fun open(spec: DataSpec): Long {
                publicUri = spec.uri
                val owner = spec.uri.host ?: throw IOException("Download identity missing")
                val songId = spec.uri.lastPathSegment ?: throw IOException("Download identity missing")
                val auth = credentials(owner) ?: throw IOException("Sign in to resume this download")
                return httpSource.open(spec.withUri(Uri.parse(NavidromeApi(auth).stream(Song(songId, "", "")))))
            }
            // CacheDataSource persists redirected URIs. Never report the signed HTTP URI.
            override fun getUri(): Uri? = publicUri
        }
        BudgetDataSource(authenticated)
    }
    val manager = DownloadManager(context, database, cache, upstream, executor)

    init {
        require(namespace.matches(Regex("[a-zA-Z0-9-]+")))
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
        manager.maxParallelDownloads = 1
        manager.minRetryCount = 2
        manager.requirements = requirements()
        manager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(downloadManager: DownloadManager) { refresh() }
            override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) {
                refresh()
                if (download.state == Download.STATE_COMPLETED) scope.launch(Dispatchers.IO) {
                    runCatching { saveArtwork(OfflineTrack.decode(download.request.data)) }
                    withContext(Dispatchers.Main) { refresh() }
                }
            }
            override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                File(art, download.request.id).delete(); refresh()
            }
            override fun onRequirementsStateChanged(downloadManager: DownloadManager, requirements: Requirements, notMetRequirements: Int) { refresh() }
        })
        scope.launch {
            refresh()
            while (isActive) {
                delay(1_000)
                if (manager.currentDownloads.any { it.state == Download.STATE_DOWNLOADING }) refresh()
            }
        }
    }

    private fun credentials(owner: String): Account? {
        account?.takeIf { offlineOwner(it) == owner }?.let { return it }
        if (!allowSavedAccount) return null
        return savedAccountProvider()?.takeIf { offlineOwner(it) == owner }
    }

    fun signedIn(value: Account) { account = value; allowSavedAccount = true }
    fun signedOut() {
        account = null
        allowSavedAccount = false
        manager.setStopReason(null, STOP_SIGN_IN)
        refresh()
    }

    fun request(track: OfflineTrack): DownloadRequest = DownloadRequest.Builder(track.key,
        Uri.Builder().scheme("navify-download").authority(track.owner).appendPath(track.song.id).build())
        .setMimeType("audio/mpeg").setCustomCacheKey(track.key).setData(track.encode()).build()

    suspend fun download(account: Account, songs: List<Song>, collectionId: String? = null, title: String? = null) {
        signedIn(account)
        val owner = offlineOwner(account)
        val tracks = songs.map { OfflineTrack(owner, it.copy(offlineKey = null)) }
        require(tracks.isNotEmpty()) { "There are no songs to download." }
        if (collectionId != null && title != null) withContext(Dispatchers.IO) {
            catalog.save(OfflineCollection(offlineKey(owner, "playlist:$collectionId"), title, tracks.map { it.key }))
        }
        for (track in tracks.distinctBy { it.key }) {
            val existing = withContext(Dispatchers.IO) { manager.downloadIndex.getDownload(track.key) }
            if (existing?.state != Download.STATE_COMPLETED || !complete(existing)) {
                androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(context, OfflineDownloadService::class.java, request(track), true)
            }
        }
        refresh()
    }

    fun pause(key: String) {
        command { androidx.media3.exoplayer.offline.DownloadService.sendSetStopReason(context, OfflineDownloadService::class.java, key, STOP_USER, true) }
    }
    fun retry(key: String) {
        scope.launch {
            try {
                val download = withContext(Dispatchers.IO) { manager.downloadIndex.getDownload(key) } ?: return@launch
                command { androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(context, OfflineDownloadService::class.java, download.request, true) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _state.value = _state.value.copy(error = "Could not read this download. Try reopening Navify.") }
        }
    }
    fun remove(key: String) {
        command { androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(context, OfflineDownloadService::class.java, key, true) }
    }
    private fun command(action: () -> Unit) {
        try { action(); _state.value = _state.value.copy(error = null) }
        catch (_: Exception) { _state.value = _state.value.copy(error = "Android could not start the download service. Reopen Navify and retry; Android may limit long-running downloads.") }
    }
    fun removeCollection(key: String) { scope.launch { withContext(Dispatchers.IO) { catalog.remove(key) }; refresh() } }
    fun configure(wifi: Boolean = wifiOnly, limit: Long = limitBytes) {
        require(limit in listOf(2L, 5L, 10L, 20L).map { it * 1024 * 1024 * 1024 })
        preferences.edit().putBoolean("wifiOnly", wifi).putLong("limitBytes", limit).apply()
        manager.requirements = requirements()
        refresh()
    }
    private fun requirements() = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

    private fun complete(download: Download): Boolean {
        if (download.state != Download.STATE_COMPLETED) return false
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(download.request.id))
        return length > 0 && cache.isCached(download.request.id, 0, length)
    }
    suspend fun playableKey(song: Song, owner: String?): String? = withContext(Dispatchers.IO) {
        val key = song.offlineKey ?: owner?.let { offlineKey(it, song.id) } ?: return@withContext null
        manager.downloadIndex.getDownload(key)?.takeIf { complete(it) }?.request?.id
    }
    fun localArtwork(key: String?): String? = key?.let { File(art, it).takeIf(File::isFile)?.let { file -> Uri.fromFile(file).toString() } }
    suspend fun ownerFor(key: String): String? = withContext(Dispatchers.IO) {
        manager.downloadIndex.getDownload(key)?.let { OfflineTrack.decode(it.request.data).owner }
    }
    fun mediaItem(song: Song, key: String, owner: String? = null): MediaItem = MediaItem.Builder()
        .setMediaId(song.id).setUri("navify-offline://audio/$key").setCustomCacheKey(key)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).setAlbumTitle(song.album)
            .setArtworkUri(localArtwork(key)?.let(Uri::parse)).setExtras(android.os.Bundle().apply {
                putInt("duration_seconds", song.duration); putString("offline_key", key); putString("cover_id", song.coverArt)
                owner?.let { putString(PlaybackListeningTracker.OWNER_EXTRA, it) }
            }).build()).build()

    /** Deliberately no upstream: a missing span fails locally, never falls back to the network. */
    fun offlineDataSource(): DataSource.Factory = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(null)
        .setCacheWriteDataSinkFactory(null).setCacheKeyFactory { spec -> spec.key ?: spec.uri.lastPathSegment!! }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val unmet = manager.notMetRequirements
            val snapshot = withContext(Dispatchers.IO) {
                val entries = manager.downloadIndex.getDownloads().use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            val download = cursor.download
                            val track = runCatching { OfflineTrack.decode(download.request.data) }.getOrNull() ?: continue
                            val ready = complete(download)
                            val status = when {
                                ready -> "Downloaded · ready offline"
                                download.state == Download.STATE_COMPLETED -> "Local file missing · retry download"
                                download.state == Download.STATE_REMOVING -> "Removing"
                                download.stopReason == STOP_USER -> "Paused"
                                download.stopReason == STOP_SIGN_IN -> "Sign in, then retry"
                                download.state == Download.STATE_FAILED -> "Failed · check login, connection or storage; retry"
                                unmet != 0 -> if (wifiOnly) "Waiting for Wi-Fi / unmetered network" else "Waiting for network"
                                download.state == Download.STATE_DOWNLOADING -> "Downloading"
                                else -> "Queued"
                            }
                            add(OfflineEntry(track, status, download.percentDownloaded.coerceAtLeast(0f), download.bytesDownloaded,
                                ready, download.state == Download.STATE_DOWNLOADING || download.state == Download.STATE_QUEUED))
                        }
                    }
                }
                OfflineState(entries, catalog.all(), cache.cacheSpace + artworkBytes(), limitBytes, wifiOnly, loading = false)
            }
            _state.value = snapshot
        }
    }

    private fun artworkBytes(): Long = art.listFiles()?.sumOf { it.length() } ?: 0
    private fun saveArtwork(track: OfflineTrack) {
        val target = File(art, track.key)
        if (target.exists()) return
        val auth = credentials(track.owner) ?: return
        val url = NavidromeApi(auth).cover(track.song.coverArt) ?: return
        OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful || response.body?.contentType()?.type != "image") return
            val data = response.body!!.byteStream().use { stream ->
                val buffer = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (buffer.size() <= 2 * 1024 * 1024) {
                    val count = stream.read(chunk)
                    if (count == -1) break
                    buffer.write(chunk, 0, count)
                }
                if (buffer.size() > 2 * 1024 * 1024) return
                buffer.toByteArray()
            }
            if (cache.cacheSpace + artworkBytes() + data.size > limitBytes) return
            if (manager.downloadIndex.getDownload(track.key)?.state != Download.STATE_COMPLETED) return
            val atomic = android.util.AtomicFile(target)
            val output = atomic.startWrite()
            try { output.write(data); atomic.finishWrite(output) } catch (error: Exception) { atomic.failWrite(output); throw error }
        }
    }

    private inner class BudgetDataSource(private val delegate: DataSource) : DataSource by delegate {
        private var initialBytes = 0L
        private var received = 0L
        override fun open(dataSpec: DataSpec): Long {
            initialBytes = cache.cacheSpace
            received = 0
            if (initialBytes + artworkBytes() >= limitBytes || root.usableSpace < 32L * 1024 * 1024) throw IOException("Download storage limit reached")
            val length = delegate.open(dataSpec)
            if (length != C.LENGTH_UNSET.toLong() && cache.cacheSpace + artworkBytes() + length > limitBytes) {
                delegate.close(); throw IOException("Increase the download storage limit")
            }
            return length
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val available = limitBytes - maxOf(cache.cacheSpace, initialBytes + received) - artworkBytes()
            if (available <= 0 || root.usableSpace < 32L * 1024 * 1024) {
                throw IOException("Download storage limit reached")
            }
            return delegate.read(buffer, offset, minOf(length.toLong(), available).toInt()).also { if (it > 0) received += it }
        }
    }

    /** Only used by isolated instrumentation fixtures, never while a service uses this instance. */
    fun releaseForTest() { scope.cancel(); manager.release(); cache.release(); database.close(); catalog.close(); executor.shutdownNow() }

    companion object {
        const val STOP_USER = 1
        const val STOP_SIGN_IN = 2
        @Volatile private var instance: OfflineLibrary? = null
        fun get(context: Context): OfflineLibrary = instance ?: synchronized(this) {
            instance ?: OfflineLibrary(context.applicationContext).also { instance = it }
        }
    }
}
