package com.skplayer.app.ui.player4

import kotlin.math.abs

/**
 * Pure, JVM-testable timeline synchronization policy (`P1-TIMELINE-01`).
 *
 * Guarantees visible playback position and seek bar stay synchronized with the live Media3 clock
 * within `<= 250 ms` across auto-hide/reveal cycles, seeking, pause/resume, orientation changes,
 * decoder switches, and PiP entry/exit, while keeping hidden-chrome background CPU overhead low.
 */
object TimelineSyncPolicy {
    /** Active visible-chrome clock cadence (6.25 Hz -> guaranteed `< 250 ms` sync SLA). */
    const val VISIBLE_POLL_INTERVAL_MS: Long = 160L

    /** Hidden-chrome background cadence (only serves 2 s resume checkpoints when idle). */
    const val HIDDEN_POLL_INTERVAL_MS: Long = 1_000L

    /** Maximum distance from a pending seek target before we consider an async seek settled. */
    const val SEEK_SETTLED_TOLERANCE_MS: Long = 1_500L

    fun pollIntervalMs(
        chromeVisible: Boolean,
        seekPreviewActive: Boolean,
        holdSpeed: Boolean,
        doubleTapFlashActive: Boolean,
        abLoopArmed: Boolean,
    ): Long {
        val needsFastCadence = chromeVisible || seekPreviewActive || holdSpeed ||
            doubleTapFlashActive || abLoopArmed
        return if (needsFastCadence) VISIBLE_POLL_INTERVAL_MS else HIDDEN_POLL_INTERVAL_MS
    }

    /**
     * Decides whether the UI should immediately adopt [livePositionMs] from the engine clock.
     *
     * Rules:
     * 1. Never overwrite an active finger scrub ([seekPreviewActive]).
     * 2. Never snap the thumb backward to a stale pre-seek engine frame during an active async
     *    seek hold-off window ([nowElapsedMs] < [seekHoldUntilMs]) while the engine is still more
     *    than [SEEK_SETTLED_TOLERANCE_MS] away from [pendingSeekTargetMs].
     * 3. Once the engine converges within tolerance, or the hold-off expires, or [force] is true
     *    with no conflicting in-flight seek, immediately accept [livePositionMs].
     */
    fun shouldAcceptEngineClock(
        livePositionMs: Long,
        seekPreviewActive: Boolean,
        nowElapsedMs: Long,
        seekHoldUntilMs: Long,
        pendingSeekTargetMs: Long,
        force: Boolean = false,
    ): Boolean {
        if (seekPreviewActive) return false
        if (livePositionMs < 0L) return false
        val inSeekHold = nowElapsedMs < seekHoldUntilMs && pendingSeekTargetMs >= 0L
        if (inSeekHold && abs(livePositionMs - pendingSeekTargetMs) > SEEK_SETTLED_TOLERANCE_MS) {
            return false
        }
        return true
    }

    /** True once an in-flight seek hold-off window can be cleared safely. */
    fun shouldClearSeekHold(
        livePositionMs: Long,
        nowElapsedMs: Long,
        seekHoldUntilMs: Long,
        pendingSeekTargetMs: Long,
    ): Boolean {
        if (pendingSeekTargetMs < 0L) return false
        if (nowElapsedMs >= seekHoldUntilMs) return true
        return abs(livePositionMs - pendingSeekTargetMs) <= SEEK_SETTLED_TOLERANCE_MS
    }
}
