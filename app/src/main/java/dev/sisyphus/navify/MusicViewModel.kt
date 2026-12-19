package dev.sisyphus.navify

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@UnstableApi
class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val vault = AccountVault(application)
    private val resumeStore = PlaybackResumeStore(application)
    private var restoreJob: Job? = null
    internal val offlineStore = OfflineLibrary.get(application)
    internal val offline = offlineStore.state
    internal val listeningReports = ListeningReports.get(application)
    internal val listeningState = listeningReports.state
    internal val appUpdates = AppUpdates.get(application)
    internal val updateState = appUpdates.state
    private val _downloadEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    internal val downloadEvents = _downloadEvents.asSharedFlow()
    private var api: NavidromeApi? = null
    private var sessionGeneration = 0
    private val vaultLock = Mutex()
    private var savedAccount: Account? = null
    private var connectJob: Job? = null
    private var mixJob: Job? = null
    private var playbackRequest = 0
    private var preparingRequest: Int? = null
    private var controller: MediaController? = null
    private var clearQueueOnConnect = false
    private val controllerReady = CompletableDeferred<MediaController>()
    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var playbackError: String? = null
    private val _library = MutableStateFlow(LibraryState(connecting = true))
    val library = _library.asStateFlow()
    private val _playback = MutableStateFlow(PlaybackState())
    val playback = _playback.asStateFlow()
    private val lyricsLoader = LyricsLoader(viewModelScope)
    internal val lyrics = lyricsLoader.state
    private val controllerFuture = MediaController.Builder(application,
        SessionToken(application, ComponentName(application, PlaybackService::class.java))).buildAsync()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { updatePlayback() }
        override fun onPlayerError(error: PlaybackException) {
            playbackError = "Playback stopped (${error.errorCodeName}). Check your connection, then press play to retry."
            updatePlayback()
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            playbackError = null
            updatePlayback()
        }
    }

    init {
        listeningReports.requestSync()
        controllerFuture.addListener({
            try {
                controller = controllerFuture.get().also { it.addListener(listener) }
                if (clearQueueOnConnect) {
                    controller!!.run { stop(); clearMediaItems() }
                    clearQueueOnConnect = false
                }
                controllerReady.complete(controller!!)
                updatePlayback()
            } catch (_: Exception) {
                controllerReady.completeExceptionally(IllegalStateException("The Android audio service could not start. Reopen Navify."))
                _playback.update { it.copy(error = "The Android audio service could not start. Reopen Navify.") }
            }
        }, ContextCompat.getMainExecutor(application))
        viewModelScope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { vaultLock.withLock { vault.load() } }
                if (sessionGeneration != 0) return@launch
                savedAccount = saved
                if (saved == null) {
                    _library.update { it.copy(connecting = false) }
                    restorePlayback(null)
                }
                else {
                    _library.update { it.copy(savedLoginAvailable = true, savedLoginLabel = "${saved.username} · ${saved.server}",
                        savedLoginServer = saved.server) }
                    val local = offline.first { !it.loading }
                    if (sessionGeneration != 0) return@launch
                    if (local.entries.any { it.ready }) _library.update { it.copy(connecting = false) }
                    else connect(saved, LoginPersistence.RESTORE)
                    restorePlayback(saved)
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                if (sessionGeneration == 0) {
                    _library.update { it.copy(connecting = false,
                        error = "The saved login could not be opened securely. Please sign in again.") }
                    restorePlayback(null)
                }
            }
        }
    }

    fun connect(account: Account, rememberLogin: Boolean) = connect(account,
        if (rememberLogin) LoginPersistence.SAVE else LoginPersistence.SESSION_ONLY)

    private fun connect(account: Account, persistence: LoginPersistence) {
        if (account.username.isBlank() || account.password.isBlank()) {
            _library.update { it.copy(error = "Enter your Navidrome username and password.", connecting = false) }
            return
        }
        val generation = ++sessionGeneration
        connectJob?.cancel()
        _library.update { it.copy(connecting = true, error = null) }
        connectJob = viewModelScope.launch {
            try {
                val normalized = account.copy(server = normalizeServer(account.server).toString(), username = account.username.trim())
                val client = NavidromeApi(normalized)
                client.ping()
                if (generation != sessionGeneration) return@launch
                val retained = withContext(Dispatchers.IO) {
                    vaultLock.withLock {
                        if (generation != sessionGeneration) return@withLock null
                        applyLoginPersistence(normalized, persistence, vault::save, { vault.clear(); Unit })
                    }
                }
                if (generation != sessionGeneration) return@launch
                savedAccount = retained
                api = client
                lyricsLoader.clear()
                offlineStore.signedIn(normalized)
                listeningReports.signedIn(normalized)
                restorePlayback(normalized)
                _library.value = LibraryState(account = normalized, loading = true,
                    savedLoginAvailable = retained != null, savedLoginServer = retained?.server.orEmpty(),
                    savedLoginLabel = retained?.let { "${it.username} · ${it.server}" }.orEmpty())
                refresh()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (generation == sessionGeneration) _library.update { it.copy(connecting = false, error = userMessage(error)) }
            }
        }
    }

    fun retrySavedLogin(server: String? = null) {
        savedAccount?.let { saved ->
            val target = server?.takeIf { it.isNotBlank() } ?: saved.server
            connect(saved.copy(server = target), if (target == saved.server) LoginPersistence.RESTORE else LoginPersistence.SAVE)
        }
    }

    fun refresh() {
        val client = api ?: return
        _library.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                coroutineScope {
                    val playlists = async { client.playlists() }
                    val albums = async { client.recentAlbums() }
                    val favorites = async { client.favorites() }
                    val next = Triple(playlists.await(), albums.await(), favorites.await())
                    if (api === client) _library.update { it.copy(playlists = next.first, albums = next.second, favorites = next.third, loading = false) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (api === client) _library.update { it.copy(loading = false, error = userMessage(error)) }
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        _library.update { it.copy(searchQuery = query, searching = query.isNotBlank(), searchResults = emptyList()) }
        val client = api ?: return
        if (query.isBlank()) return
        searchJob = viewModelScope.launch {
            delay(350)
            try {
                val result = client.search(query.trim())
                if (api === client && _library.value.searchQuery == query) _library.update { it.copy(searchResults = result, searching = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (api === client) _library.update { it.copy(searching = false, error = userMessage(error)) }
            }
        }
    }

    fun openPlaylist(playlist: MusicPlaylist) = openDetails(playlist, null)
    fun openAlbum(album: MusicAlbum) = openDetails(null, album)

    private fun openDetails(playlist: MusicPlaylist?, album: MusicAlbum?) {
        detailJob?.cancel()
        val client = api ?: return
        _library.update { it.copy(selectedPlaylist = playlist, selectedAlbum = album, detailSongs = emptyList(), detailLoading = true, error = null) }
        detailJob = viewModelScope.launch {
            try {
                val tracks = if (playlist != null) client.playlistSongs(playlist.id) else client.albumSongs(album!!.id)
                if (api === client) _library.update { it.copy(detailSongs = tracks, detailLoading = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (api === client) _library.update { it.copy(detailLoading = false, error = userMessage(error)) }
            }
        }
    }

    fun closeDetails() {
        detailJob?.cancel()
        _library.update { it.copy(selectedPlaylist = null, selectedAlbum = null, detailSongs = emptyList(), detailLoading = false) }
    }

    fun cover(id: String?): String? = api?.cover(id)
    fun songCover(song: Song?): String? = song?.let { if (it.offlineKey != null) offlineStore.localArtwork(it.offlineKey) else cover(it.coverArt) }
    internal fun loadLyrics(song: Song, retry: Boolean = false) {
        val client = api
        if (client == null || (song.offlineKey != null && song.offlineKey != offlineKey(client.ownerKey, song.id))) {
            lyricsLoader.unavailable(song.id)
            return
        }
        lyricsLoader.load(LyricsKey(client.ownerKey, song.id), force = retry) { client.lyrics(song.id) }
    }
    internal fun hideLyrics() { lyricsLoader.cancel() }
    fun clearError() { _library.update { it.copy(error = null) } }

    fun downloadSongs(songs: List<Song>, playlistId: String? = null, title: String? = null) {
        val account = _library.value.account ?: return
        if (songs.any { it.offlineKey != null && it.offlineKey != offlineKey(offlineOwner(account), it.id) }) {
            _library.update { it.copy(error = "Sign in to the original account to download these tracks.") }
            return
        }
        viewModelScope.launch {
            try { _downloadEvents.emit(Unit); offlineStore.download(account, songs, playlistId, title) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { _library.update { it.copy(error = "Could not queue downloads. Check storage and notification permissions, then try again.") } }
        }
    }

    fun play(songs: List<Song>, start: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val client = api
        val owner = _library.value.account?.let(::offlineOwner)
        val request = ++playbackRequest
        restoreJob?.cancel()
        mixJob?.cancel()
        mixJob = null
        preparingRequest = request
        val selected = songs[start.coerceIn(songs.indices)]
        // Selection feedback must not wait for the service connection or the
        // potentially long, suspending per-track offline/queue checks below.
        _playback.value = PlaybackState(song = selected, buffering = true,
            durationMs = selected.duration * 1000L, shuffle = shuffle,
            repeatMode = _playback.value.repeatMode, queueIndex = start.coerceIn(songs.indices),
            queue = songs, wantsPlayback = true)
        viewModelScope.launch {
            try {
                val player = controllerReady.await()
                if (api !== client || request != playbackRequest) {
                    if (preparingRequest == request) { preparingRequest = null; updatePlayback() }
                    return@launch
                }
                playbackError = null
                player.shuffleModeEnabled = shuffle
                val items = songs.map { song ->
                    val key = offlineStore.playableKey(song, owner)
                    when {
                        key != null -> offlineStore.mediaItem(song, key, offlineStore.ownerFor(key))
                        song.offlineKey != null || client == null -> throw IllegalArgumentException("This track is not fully downloaded. Connect to the server and retry its download.")
                        else -> song.mediaItem(client)
                    }
                }
                if (api !== client || request != playbackRequest) {
                    if (preparingRequest == request) { preparingRequest = null; updatePlayback() }
                    return@launch
                }
                // Reset-position chooses the first shuffled window. Explicit index 0
                // could start halfway through the shuffled order and skip tracks.
                if (shuffle) player.setMediaItems(items)
                else player.setMediaItems(items, start.coerceIn(songs.indices), 0)
                preparingRequest = null
                player.prepare()
                player.play()
                updatePlayback()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (request == playbackRequest) {
                    preparingRequest = null
                    playbackError = userMessage(error)
                    updatePlayback()
                    _playback.update { it.copy(buffering = false, error = playbackError) }
                }
            }
        }
    }

    fun playMix() {
        val client = api ?: return
        val request = ++playbackRequest
        mixJob?.cancel()
        mixJob = viewModelScope.launch {
            try {
                val songs = client.randomSongs()
                if (api === client && request == playbackRequest) {
                    mixJob = null
                    play(songs, shuffle = true)
                }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (api === client) _library.update { it.copy(error = userMessage(error)) } }
        }
    }

    fun togglePlay() {
        if (preparingRequest != null) { stopPlayback(); return }
        controller?.let {
            if (it.playWhenReady) it.pause() else {
                playbackError = null
                if (it.playbackState == Player.STATE_IDLE) it.prepare()
                if (it.playbackState == Player.STATE_ENDED) it.seekToDefaultPosition(0)
                it.play()
            }
        }
    }
    fun stopPlayback() {
        playbackRequest++
        restoreJob?.cancel()
        resumeStore.clear()
        preparingRequest = null
        if (controller == null) clearQueueOnConnect = true
        controller?.run { stop(); clearMediaItems() }
        if (controller == null) _playback.value = PlaybackState() else updatePlayback()
    }
    fun removeDownload(key: String) {
        if (_playback.value.queue.any { it.offlineKey == key }) stopPlayback()
        offlineStore.remove(key)
    }
    fun next() { controller?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() } }
    fun previous() { controller?.seekToPrevious() }
    fun seekTo(position: Long) { controller?.seekTo(position.coerceAtLeast(0)); updatePlayback() }
    fun seekBy(deltaMs: Long) {
        controller?.let { player ->
            if (player.currentMediaItem == null || preparingRequest != null) return
            val duration = player.duration.takeIf { it > 0 && it != androidx.media3.common.C.TIME_UNSET }
                ?: ((player.currentMediaItem?.mediaMetadata?.extras?.getInt("duration_seconds") ?: 0) * 1000L)
            // Read the controller, not the UI's half-second ticker, so repeated holds accumulate.
            // Index-based seek also updates the pending start of an unprepared restored queue;
            // MediaController does not expose SEEK_IN_CURRENT_MEDIA_ITEM until it is prepared.
            player.seekTo(player.currentMediaItemIndex, seekPosition(player.currentPosition, deltaMs, duration))
            updatePlayback(includeQueue = false)
        }
    }
    fun toggleShuffle() { controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
    fun cycleRepeat() {
        controller?.let { it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        } }
    }
    fun playQueueIndex(index: Int) { controller?.let { if (index in 0 until it.mediaItemCount) { it.seekToDefaultPosition(index); it.play() } } }

    fun toggleStar(song: Song) {
        val client = api ?: return
        if (song.offlineKey != null && _library.value.account?.let { offlineKey(offlineOwner(it), song.id) } != song.offlineKey) {
            _library.update { it.copy(error = "Sign in to this download's original account to change its server favorite.") }
            return
        }
        val newValue = _library.value.favorites.none { it.id == song.id }
        viewModelScope.launch {
            try {
                client.setStar(song, newValue)
                val favorites = client.favorites()
                if (api === client) _library.update { it.copy(favorites = favorites) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (api === client) _library.update { it.copy(error = userMessage(error)) } }
        }
    }

    /** Called only by the resumed UI; it is not responsible for queue advancement. */
    fun tickPosition() { updatePlayback(includeQueue = false) }

    private fun updatePlayback(includeQueue: Boolean = true) {
        if (preparingRequest != null) return
        val player = controller ?: return
        val queue = if (includeQueue) (0 until player.mediaItemCount).map { player.getMediaItemAt(it).song() } else _playback.value.queue
        val current = player.currentMediaItem?.song()
        _playback.value = PlaybackState(current, player.isPlaying, player.playbackState == Player.STATE_BUFFERING,
            player.currentPosition.coerceAtLeast(0), player.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0 } ?: ((current?.duration ?: 0) * 1000L),
            player.shuffleModeEnabled, player.repeatMode, player.currentMediaItemIndex.coerceAtLeast(0), queue, playbackError,
            wantsPlayback = player.playWhenReady)
    }

    fun logout() {
        sessionGeneration++
        playbackRequest++
        restoreJob?.cancel()
        resumeStore.clear()
        preparingRequest = null
        if (controller == null) clearQueueOnConnect = true
        api = null
        lyricsLoader.clear()
        offlineStore.signedOut()
        listeningReports.signedOut()
        connectJob?.cancel(); mixJob?.cancel(); searchJob?.cancel(); detailJob?.cancel()
        controller?.run { stop(); clearMediaItems() }
        playbackError = null
        _library.value = LibraryState(connecting = true)
        _playback.value = PlaybackState()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { vaultLock.withLock { vault.clear() } }
                savedAccount = null
                _library.value = LibraryState()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                _library.value = LibraryState(savedLoginAvailable = savedAccount != null,
                    savedLoginLabel = savedAccount?.let { "${it.username} · ${it.server}" }.orEmpty(),
                    savedLoginServer = savedAccount?.server.orEmpty(),
                    error = "Playback stopped, but the saved login could not be revoked. Try removing it again.")
            }
        }
    }

    override fun onCleared() {
        lyricsLoader.clear()
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
        super.onCleared()
    }

    private fun restorePlayback(account: Account?) {
        // A selection already made in this ViewModel takes priority over startup restoration.
        if (playbackRequest != 0) return
        restoreJob?.cancel()
        val generation = sessionGeneration
        restoreJob = viewModelScope.launch {
            try {
                val checkpoint = withContext(Dispatchers.IO) { resumeStore.load() } ?: return@launch
                val player = controllerReady.await()
                val client = account?.let(::NavidromeApi)
                val restored = restorePlaybackCheckpoint(player, checkpoint,
                    canRestore = { playbackRequest == 0 && generation == sessionGeneration }) { track ->
                    val key = offlineStore.playableKey(track.song, track.owner)
                    when {
                        key != null && offlineStore.ownerFor(key) == track.owner -> offlineStore.mediaItem(track.song, key, track.owner)
                        else -> track.streamingItem(client)
                    }
                }
                if (restored) updatePlayback()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* A stale checkpoint must not block login or new playback. */ }
        }
    }

    private fun userMessage(error: Exception): String = when (error) {
        is NavidromeException, is IllegalArgumentException -> error.message ?: "Could not complete the request."
        is IOException -> "Cannot reach your music server. Check Wi-Fi or Tailscale, then try again."
        else -> "Could not complete the request. Please try again."
    }
}
