package com.skplayer.app.playback

/**
 * The seam between the UI and a playback engine (4.0 architecture §3).
 *
 * **Honest status (audit follow-up):** this contract exists and is used for
 * construction, release and the failure path, but `ui/PlayerScreen.kt` still calls
 * the `ExoPlayer` handle directly for PlayerView binding, track selection and
 * position/duration reads. The architecture is therefore **not** engine
 * independent yet, and `docs/SK_PLAYER_4.0_CHECKLIST.md` B-11 tracks the remaining
 * work. Nothing in this file claims otherwise.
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

    /** Selects an audio track by its stable id; `null` returns to the default. */
    fun selectAudio(trackId: String?)

    /** Selects a text track by its stable id; `null` turns subtitles **off**. */
    fun selectText(trackId: String?)

    /** Releases every native resource. Safe to call twice. */
    fun release()

    /**
     * The decoder this device reported as **initialised**, or a prediction, or
     * unknown — never a guess dressed up as fact (audit E05).
     */
    fun activeDecoder(): DecoderStatus
}

/** Everything needed to open one video, engine-independent. */
data class MediaRequest(
    val uri: String,
    val startPositionMs: Long = 0L,
    val subtitleUri: String? = null,
    /** Explicit subtitle MIME when known (sidecar content URIs carry no file extension). */
    val subtitleMime: String? = null,
    /** Display name for the notification / now-playing bar; never a raw URI. */
    val title: String? = null,
    val mimeTypeHint: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val tenBit: Boolean = false,
)

/**
 * The retry policy for one media item.
 *
 * **What a retry actually does:** it re-prepares the same media item on the same
 * engine, at the same position, with the same tracks. Media3 re-runs decoder
 * selection from scratch and, because
 * `DefaultRenderersFactory.setEnableDecoderFallback(true)` is set, tries its next
 * priority decoder if the first fails to initialise.
 *
 * **What it does not do:** it does not apply a codec chosen by this app. There is
 * no `MediaCodecSelector` override on the retry path, so calling this "software
 * fallback" would be a lie (audit E01). `DecoderPolicy.selectionOrder()` exists so
 * that a real override can be wired later against a tested order rather than a
 * guess; `docs/SK_PLAYER_4.0_CHECKLIST.md` B-12 tracks it.
 */
object PlaybackRetry {

    /** At most one automatic re-prepare per file: decode failures are usually final. */
    const val MAX_AUTOMATIC_ATTEMPTS = 1

    sealed interface Action {
        /** Re-prepare the same media at the same position and restore its state. */
        data object Retry : Action

        /** Stop and show the structured message. */
        data object GiveUp : Action
    }

    fun next(failure: PlaybackFailure, attemptsSoFar: Int): Action = when {
        attemptsSoFar >= MAX_AUTOMATIC_ATTEMPTS -> Action.GiveUp
        failure.retryable -> Action.Retry
        else -> Action.GiveUp
    }
}

/**
 * Playback state that must survive a re-prepare (a retry, or a future engine
 * switch). Audit E02: the retry used to capture `playing = true, speed = 1f`
 * regardless of what the user had chosen, so resuming a paused 1.5× video
 * restarted it playing at 1×.
 */
data class PlaybackSnapshot(
    val positionMs: Long,
    val playing: Boolean,
    val speed: Float,
    val audioTrackId: String? = null,
    val textTrackId: String? = null,
    val subtitleUri: String? = null,
    /**
     * Subtitles were explicitly turned OFF, which is a different state from "no
     * track was selected yet" (audit item 2). Without this a restore could not
     * tell an intentional OFF from an automatic selection and would silently
     * turn subtitles back on.
     */
    val subtitlesDisabled: Boolean = false,
) {
    /**
     * Where a re-prepare should start.
     *
     * A position inside the last few seconds would immediately fire `ENDED`, so it
     * restarts from the beginning instead of pretending to resume.
     */
    fun startPosition(
        durationMs: Long,
        tailMs: Long = 3_000L,
        isLive: Boolean = false,
    ): Long {
        val position = positionMs.coerceAtLeast(0L)
        // A live stream has no end to fall off, and its position is not
        // comparable with a stale duration: never reset it (audit item 4).
        if (isLive) return position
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
        subtitlesDisabled: Boolean = false,
    ): PlaybackSnapshot = PlaybackSnapshot(
        positionMs = positionMs.coerceAtLeast(0L),
        playing = playing,
        speed = speed.takeIf { it.isFinite() }?.coerceIn(0.25f, 2f) ?: 1f,
        audioTrackId = audioTrackId,
        textTrackId = textTrackId,
        subtitleUri = subtitleUri,
        subtitlesDisabled = subtitlesDisabled,
    )
}

/**
 * Binds retry decisions to the media they belong to, so a failure that arrives
 * after the user moved to the next video can never re-prepare the wrong item
 * (audit E02, playlist navigation).
 *
 * This is production code — `PlayerScreen` delegates to it — so the regression
 * tests exercise the real path, not a copy of it.
 */
class RetryCoordinator(
    private val maxAttempts: Int = PlaybackRetry.MAX_AUTOMATIC_ATTEMPTS,
    private val maxTotalAttempts: Int = MAX_TOTAL_ATTEMPTS,
) {

    private var mediaId: String? = null
    private var attempts = 0
    private var totalAttempts = 0
    private var lastFailurePositionMs = -1L

    /** Call for every media load; a new id resets every budget. */
    fun onMediaStart(id: String) {
        if (mediaId != id) {
            mediaId = id
            attempts = 0
            totalAttempts = 0
            lastFailurePositionMs = -1L
        }
    }

    /**
     * Refunds the per-failure budget only when playback actually moved past the
     * point where it failed (audit item 4). A READY that arrives at the same
     * position — the signature of a repeated READY/error flap — must not refund,
     * or the retry would loop forever.
     */
    fun onPlaybackReady(positionMs: Long) {
        if (lastFailurePositionMs >= 0 && positionMs > lastFailurePositionMs + PROGRESS_MS) {
            attempts = 0
            lastFailurePositionMs = -1L
        }
    }

    /** 0 for the first failure of the current media, 1 after one automatic retry. */
    fun attemptsFor(): Int = attempts

    /** How many automatic retries this media has used in total (storm guard). */
    fun totalAttemptsFor(): Int = totalAttempts

    /**
     * Decides what to do with [failure] that happened for [id] at [positionMs].
     *
     * A failure whose id no longer matches the current media is discarded: the
     * queue already moved on, and re-preparing would hijack the new video.
     */
    fun onFailure(
        id: String,
        failure: PlaybackFailure,
        positionMs: Long = 0L,
    ): PlaybackRetry.Action {
        if (id != mediaId) return PlaybackRetry.Action.GiveUp
        if (totalAttempts >= maxTotalAttempts) return PlaybackRetry.Action.GiveUp
        val action = PlaybackRetry.next(failure, attempts)
        if (action == PlaybackRetry.Action.Retry) {
            attempts++
            totalAttempts++
            lastFailurePositionMs = positionMs
        }
        return action
    }

    companion object {
        /** Hard ceiling per media item, whatever the failure pattern looks like. */
        const val MAX_TOTAL_ATTEMPTS = 3

        /** Playback must advance this far past a failure to count as recovered. */
        const val PROGRESS_MS = 3_000L
    }
}
