package com.skplayer.app.playback

/**
 * The single seam between the UI and a playback engine (4.0 architecture §3).
 *
 * The UI never talks to ExoPlayer directly: it prepares media, reads state and
 * receives structured failures through this interface. Today the only
 * implementation is [Media3Backend]; a second engine may only be added after the
 * codec-gap evidence described in `docs/ADR_PLAYBACK_ENGINE.md`.
 *
 * Deliberately free of Android types so the contracts and the policies around
 * them are unit testable, and so a future engine stays a drop-in.
 */
interface PlaybackBackend {

    /** Engine name for diagnostics, e.g. "Media3 1.4.1". */
    val name: String

    /** Prepares [request] and leaves the engine ready to play. */
    fun setMedia(request: MediaRequest)

    fun play()

    fun pause()

    fun seekTo(positionMs: Long)

    /** Playback speed, clamped by the engine to the supported range. */
    fun setSpeed(speed: Float)

    /** Selects an audio or text track by its stable id, `null` for the default. */
    fun selectAudio(trackId: String?)

    fun selectText(trackId: String?)

    /** Releases every native resource. Safe to call twice. */
    fun release()

    /** Decoder decision the engine is currently using, or null before prepare. */
    fun activeDecoder(): DecoderDecision?
}

/** Everything needed to open one video, engine-independent. */
data class MediaRequest(
    val uri: String,
    val startPositionMs: Long = 0L,
    val subtitleUri: String? = null,
    val mimeTypeHint: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val tenBit: Boolean = false,
)

/**
 * A decoder attempt, remembered per media id for the lifetime of the screen so an
 * automatic fallback happens at most once per file and never loops.
 */
data class DecoderAttempt(
    val mediaId: String,
    val decision: DecoderDecision,
    val failed: Boolean = false,
)

/**
 * The retry/fallback policy for one media item. Pure: the screen feeds it a
 * failure and an attempt count and it says what to do next.
 */
object PlaybackRetry {

    /** At most one automatic re-prepare per file: decode failures are usually final. */
    const val MAX_AUTOMATIC_ATTEMPTS = 1

    sealed interface Action {
        /** Re-prepare the same media at the same position. */
        data object Retry : Action

        /** Re-prepare with the software decoder chosen by [DecoderPolicy]. */
        data class RetryWithSoftware(val codecName: String) : Action

        /** Stop and show the structured message. */
        data object GiveUp : Action
    }

    fun next(
        failure: PlaybackFailure,
        attemptsSoFar: Int,
        fallback: DecoderDecision?,
    ): Action = when {
        attemptsSoFar >= MAX_AUTOMATIC_ATTEMPTS -> Action.GiveUp
        failure.fallbackCandidate && fallback is DecoderDecision.Software ->
            Action.RetryWithSoftware(fallback.codecName)
        failure.retryable -> Action.Retry
        else -> Action.GiveUp
    }
}

/**
 * Playback state that must survive an engine transition (a re-prepare after a
 * decoder failure, or a future engine switch).
 */
data class PlaybackSnapshot(
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val audioTrackId: String? = null,
    val textTrackId: String? = null,
    val subtitleUri: String? = null,
) {
    /**
     * Where a transition should start playing.
     *
     * A position inside the last few seconds would immediately fire `ENDED`, so
     * it clamps to the start instead of pretending to resume.
     */
    fun startPosition(durationMs: Long, tailMs: Long = 3_000L): Long {
        val position = positionMs.coerceAtLeast(0L)
        if (durationMs <= 0L) return position
        if (position >= durationMs - tailMs) return 0L
        return position.coerceAtMost(durationMs)
    }
}

object PlaybackTransition {

    fun capture(
        positionMs: Long,
        playing: Boolean,
        speed: Float,
        audioTrackId: String? = null,
        textTrackId: String? = null,
        subtitleUri: String? = null,
    ): PlaybackSnapshot = PlaybackSnapshot(
        positionMs = positionMs.coerceAtLeast(0L),
        playing = playing,
        speed = speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 2f) ?: 1f,
        audioTrackId = audioTrackId,
        textTrackId = textTrackId,
        subtitleUri = subtitleUri,
    )
}
