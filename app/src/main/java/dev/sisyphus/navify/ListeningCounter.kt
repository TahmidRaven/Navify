package dev.sisyphus.navify

/** One event per queue visit/repeat, measured with a monotonic clock, never seek position. */
internal class ListeningCounter(
    private val idFactory: () -> String = { java.util.UUID.randomUUID().toString() },
) {
    private var owner: String? = null
    private var songId = ""
    private var eventId = ""
    private var startedAtMs = 0L
    private var playedMs = 0L
    private var previousTickMs = 0L
    private var wasPlaying = false
    private var counted = false

    fun start(owner: String?, songId: String, elapsedMs: Long) {
        this.owner = owner?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
        this.songId = songId
        eventId = idFactory()
        startedAtMs = 0
        playedMs = 0
        previousTickMs = elapsedMs
        wasPlaying = false
        counted = false
    }

    fun sample(elapsedMs: Long, wallMs: Long, playing: Boolean, durationMs: Long, enabled: Boolean = true): ListeningEvent? {
        if (wasPlaying) playedMs += (elapsedMs - previousTickMs).coerceAtLeast(0)
        previousTickMs = elapsedMs
        wasPlaying = playing && enabled
        if (startedAtMs == 0L && wasPlaying) startedAtMs = wallMs
        val threshold = minOf(durationMs / 2, 240_000L)
        if (!enabled || counted || owner == null || songId.isBlank() || startedAtMs <= 0 || durationMs < 30_000 || playedMs < threshold) return null
        counted = true
        return ListeningEvent(eventId, owner!!, songId, startedAtMs)
    }
}

internal data class ListeningEvent(val id: String, val owner: String, val songId: String, val startedAtMs: Long)
internal data class ListeningReportState(val enabled: Boolean = true, val pending: Int = 0, val submitted: Int = 0, val message: String? = null)
