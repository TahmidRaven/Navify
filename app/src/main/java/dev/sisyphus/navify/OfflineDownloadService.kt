package dev.sisyphus.navify

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler

@UnstableApi
class OfflineDownloadService : DownloadService(2002, 1_000L, "navify-downloads", R.string.download_channel, 0) {
    // Media3 1.8 predates Android's dataSync foreground timeout callback.
    override fun onTimeout(startId: Int, fgsType: Int) {
        getDownloadManager().setStopReason(null, OfflineLibrary.STOP_USER)
        stopSelf()
    }
    override fun getDownloadManager(): DownloadManager = OfflineLibrary.get(this).manager
    override fun getScheduler(): Scheduler = PlatformScheduler(this, 2003)
    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification {
        val open = PendingIntent.getActivity(this, 20, Intent(this, MainActivity::class.java).putExtra("show_downloads", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val active = downloads.filter { it.state == Download.STATE_DOWNLOADING }
        val progress = active.firstOrNull()?.percentDownloaded?.toInt()?.coerceAtLeast(0) ?: 0
        return NotificationCompat.Builder(this, "navify-downloads").setSmallIcon(R.drawable.ic_stat_navify)
            .setContentTitle("Navify downloads").setContentText(if (notMetRequirements != 0) "Waiting for download network requirements"
                else if (active.isNotEmpty()) "Downloading for offline listening" else "Updating downloads")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, progress, active.isEmpty()).build()
    }
}
