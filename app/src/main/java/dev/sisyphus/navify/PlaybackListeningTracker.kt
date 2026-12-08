package dev.sisyphus.navify

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player

/** Attached to the service's player, not a controller/activity or UI ticker. */
internal class PlaybackListeningTracker(private val player: Player, private val reports: ListeningReports) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private val counter = ListeningCounter()
    private var ended = false
    private var replayAfterEnd = false
    private var trackedId = ""
    private var trackedOwner: String? = null
    private var trackDurationMs = 0L
    private val enabledChanged: () -> Unit = { sample() }
    private val tick = object : Runnable {
        override fun run() { sample(); handler.postDelayed(this, 1_000) }
    }

    init {
        start(player.currentMediaItem)
        player.addListener(this)
        reports.addEnabledListener(enabledChanged)
        handler.post(tick)
    }

    private fun sample(playing: Boolean = player.isPlaying, updateDuration: Boolean = true) {
        val current = player.currentMediaItem
        if (updateDuration && current?.mediaId == trackedId && current.mediaMetadata.extras?.getString(OWNER_EXTRA) == trackedOwner) {
            player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { trackDurationMs = it }
        }
        counter.sample(SystemClock.elapsedRealtime(), System.currentTimeMillis(), playing, trackDurationMs, reports.enabled)?.let(reports::record)
    }

    private fun start(item: MediaItem?) {
        trackedId = item?.mediaId.orEmpty()
        trackedOwner = item?.mediaMetadata?.extras?.getString(OWNER_EXTRA)
        trackDurationMs = (item?.mediaMetadata?.extras?.getInt("duration_seconds") ?: 0) * 1000L
        counter.start(trackedOwner, trackedId, SystemClock.elapsedRealtime())
        ended = false
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK && ended) replayAfterEnd = true
    }

    override fun onEvents(player: Player, events: Player.Events) {
        // Read the final state once per event batch. Earlier individual callbacks can
        // already expose the NEXT item's duration while the counter still owns the old one.
        if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) || replayAfterEnd) {
            sample(false, updateDuration = false)
            start(player.currentMediaItem)
            replayAfterEnd = false
        }
        sample()
        if (player.playbackState == Player.STATE_ENDED) ended = true
    }

    fun release() {
        sample(false)
        handler.removeCallbacks(tick)
        player.removeListener(this)
        reports.removeEnabledListener(enabledChanged)
    }

    companion object { const val OWNER_EXTRA = "listening_owner" }
}
