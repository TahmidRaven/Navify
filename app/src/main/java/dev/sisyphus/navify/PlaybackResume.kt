package dev.sisyphus.navify

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player

internal class PlaybackResumeStore(context: Context, namespace: String = "playback-resume-v1") {
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private var lastTracks: List<ResumeTrack>? = null

    fun load(): PlaybackCheckpoint? = try {
        val values = preferences.all // One atomic snapshot, even while the service saves on its player thread.
        (values["queue"] as? String)?.let {
            PlaybackCheckpoint.decode(it, values["index"] as Int, values["position"] as Long,
                values["shuffle"] as Boolean, values["repeat"] as Int)
        }
    } catch (_: Exception) { null } // Missing/corrupt/unsupported state must never prevent opening the app.

    fun save(value: PlaybackCheckpoint) {
        val editor = preferences.edit()
        // Queue encoding is only needed when metadata/order changes, not every position tick.
        if (lastTracks != value.tracks || !preferences.contains("queue")) editor.putString("queue", value.encodeQueue())
        editor.putInt("index", value.index).putLong("position", value.positionMs)
            .putBoolean("shuffle", value.shuffle).putInt("repeat", value.repeatMode).apply()
        lastTracks = value.tracks
    }

    fun clear() { lastTracks = null; preferences.edit().clear().apply() }
}

/** Service-owned checkpoints continue with the screen off and do not depend on Activity destruction. */
internal class PlaybackResumeRecorder(private val player: Player, private val store: PlaybackResumeStore) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var tracks: List<ResumeTrack> = emptyList()
    private var lastSaved: PlaybackCheckpoint? = null
    private val tick = object : Runnable {
        override fun run() { save(); handler.postDelayed(this, 5_000) }
    }

    init { player.addListener(this); refreshQueue(); handler.postDelayed(tick, 5_000) }

    private fun refreshQueue() {
        tracks = try {
            (0 until player.mediaItemCount).map { index ->
                val item = player.getMediaItemAt(index)
                ResumeTrack(item.mediaMetadata.extras?.getString(PlaybackListeningTracker.OWNER_EXTRA).orEmpty(), item.song())
            }
        } catch (_: IllegalArgumentException) { emptyList() }
    }

    private fun save() {
        if (tracks.isEmpty() || player.currentMediaItemIndex !in tracks.indices) return
        val value = PlaybackCheckpoint(tracks, player.currentMediaItemIndex, player.currentPosition.coerceAtLeast(0),
            player.shuffleModeEnabled, player.repeatMode)
        if (value != lastSaved) { store.save(value); lastSaved = value }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED) || events.contains(Player.EVENT_MEDIA_METADATA_CHANGED)) {
            refreshQueue()
            lastSaved = null
            // Only an explicit timeline change clears old state; an empty new service must not erase it.
            if (tracks.isEmpty() && events.contains(Player.EVENT_TIMELINE_CHANGED)) {
                store.clear(); lastSaved = null
            }
        }
        save()
    }

    fun release() { save(); handler.removeCallbacks(tick); player.removeListener(this) }
}

/** Resolve everything before touching the live queue; user selection/logout always wins a startup race. */
internal suspend fun restorePlaybackCheckpoint(
    player: Player,
    checkpoint: PlaybackCheckpoint,
    canRestore: () -> Boolean,
    resolve: suspend (ResumeTrack) -> MediaItem?,
): Boolean {
    if (!canRestore() || player.mediaItemCount != 0) return false
    val items = checkpoint.tracks.map { resolve(it) ?: return false }
    if (!canRestore() || player.mediaItemCount != 0) return false
    player.pause()
    player.shuffleModeEnabled = checkpoint.shuffle
    player.repeatMode = checkpoint.repeatMode
    player.setMediaItems(items, checkpoint.index, checkpoint.positionMs)
    // Do not prepare/fetch audio or autoplay. The existing Play action prepares the restored queue.
    return true
}

internal fun MediaItem.song(): Song = Song(mediaId, mediaMetadata.title?.toString().orEmpty(),
    mediaMetadata.artist?.toString().orEmpty(), mediaMetadata.albumTitle?.toString().orEmpty(),
    mediaMetadata.extras?.getString("cover_id"), mediaMetadata.extras?.getInt("duration_seconds") ?: 0,
    offlineKey = mediaMetadata.extras?.getString("offline_key"))

/** Offline items must not gain an HTTP fallback, and a different account cannot authorize this queue. */
internal fun ResumeTrack.streamingItem(client: NavidromeApi?): MediaItem? =
    if (song.offlineKey == null && client != null && client.ownerKey == owner) song.mediaItem(client) else null

internal fun Song.mediaItem(client: NavidromeApi): MediaItem = MediaItem.Builder()
    .setMediaId(id).setUri(client.stream(this))
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).setAlbumTitle(album)
        .setArtworkUri(client.cover(coverArt)?.let(Uri::parse))
        .setExtras(Bundle().apply {
            putInt("duration_seconds", duration); putString("cover_id", coverArt)
            putString(PlaybackListeningTracker.OWNER_EXTRA, client.ownerKey)
        }).build())
    .build()
