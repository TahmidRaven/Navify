package dev.sisyphus.navify

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.DefaultMediaNotificationProvider

@UnstableApi
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var listeningTracker: PlaybackListeningTracker? = null
    private var resumeRecorder: PlaybackResumeRecorder? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply {
            setSmallIcon(R.drawable.ic_stat_navify)
        })
        // Stream URLs contain Subsonic authentication tokens: never log them.
        androidx.media3.common.util.Log.setLogLevel(androidx.media3.common.util.Log.LOG_LEVEL_OFF)
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Navify/0.1")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(45_000)
        val online = DefaultDataSource.Factory(this, http)
        val offline = OfflineLibrary.get(this).offlineDataSource()
        val source = androidx.media3.datasource.DataSource.Factory {
            object : androidx.media3.datasource.DataSource {
                private var delegate: androidx.media3.datasource.DataSource? = null
                private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()
                override fun addTransferListener(listener: androidx.media3.datasource.TransferListener) { listeners.add(listener); delegate?.addTransferListener(listener) }
                override fun open(spec: androidx.media3.datasource.DataSpec): Long {
                    delegate = (if (spec.uri.scheme == "navify-offline") offline else online).createDataSource()
                    listeners.forEach { delegate!!.addTransferListener(it) }
                    return delegate!!.open(spec)
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int): Int = delegate!!.read(buffer, offset, length)
                override fun getUri(): android.net.Uri? = delegate?.uri
                override fun getResponseHeaders(): Map<String, List<String>> = delegate?.responseHeaders ?: emptyMap()
                override fun close() { delegate?.close(); delegate = null }
            }
        }
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        listeningTracker = PlaybackListeningTracker(player, ListeningReports.get(this))
        resumeRecorder = PlaybackResumeRecorder(player, PlaybackResumeStore(this))
        val openApp = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    return if (controller.packageName == packageName || controller.isTrusted) {
                        MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                    } else MediaSession.ConnectionResult.reject()
                }
            }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Media3's foreground state also handles idle/error timeout cases.
        // A non-foreground service must not linger after the task is dismissed.
        if (!isPlaybackOngoing()) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        resumeRecorder?.release()
        resumeRecorder = null
        listeningTracker?.release()
        listeningTracker = null
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
