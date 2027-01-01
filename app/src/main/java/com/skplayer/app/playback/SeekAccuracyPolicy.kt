package com.skplayer.app.playback

import kotlin.math.abs

/**
 * Pure, JVM-testable seek frame-accuracy reconciliation policy (`R2-01`).
 *
 * Addresses a real Media3 `MatroskaExtractor` + long-GOP issue observed on physical hardware:
 * containers with subtitle/audio `CuePoint` entries (e.g., MKV subtitle cue at `18.1 s` inside a
 * 10 s GOP with video IDR keyframes at `10 s` and `20 s`) can cause a backward seek to `18.5 s`
 * to land in a mid-GOP cluster with no video keyframe, forcing `SampleQueue` to discard frames
 * until the *next* keyframe (`20.000 s`) while `exo.currentPosition` stays at `18.5 s`.
 *
 * When the first rendered video frame overshoots [targetMs] by more than [MAX_FRAME_ERROR_MS],
 * this policy schedules a bounded back-scan probe to load the preceding real video keyframe into
 * `SampleQueue`, then immediately commits an exact forward seek to [targetMs]. If a broken stream
 * still cannot decode closer after [MAX_BACKSCAN_ATTEMPTS], it reconciles the UI truthfully to the
 * actual rendered timestamp instead of showing a misleading timecode.
 */
object SeekAccuracyPolicy {
    /** Maximum allowed divergence between committed seek target and rendered video PTS. */
    const val MAX_FRAME_ERROR_MS: Long = 250L

    /** Back-scan probe offsets (ms) to step past subtitle-only MKV clusters onto a video keyframe. */
    val BACKSCAN_OFFSETS_MS: LongArray = longArrayOf(4_500L, 10_500L)

    val MAX_BACKSCAN_ATTEMPTS: Int get() = BACKSCAN_OFFSETS_MS.size

    enum class Phase {
        IDLE,
        AWAITING_INITIAL_EXACT,
        AWAITING_KEYFRAME_PRELOAD,
        AWAITING_FINAL_EXACT,
    }

    sealed interface Decision {
        /** Rendered frame matches target within tolerance; complete reconciliation. */
        data class Accept(val errorMs: Long) : Decision

        /** Overshot target due to missing video keyframe at seek point; step back to [probeMs]. */
        data class BackscanProbe(val probeMs: Long, val nextAttempt: Int) : Decision

        /** Preceding video keyframe is now buffered; issue exact forward seek to [targetMs]. */
        data class CommitExactForward(val targetMs: Long) : Decision

        /** Stream genuinely cannot decode closer; reconcile UI position to [renderedPtsMs]. */
        data class ReconcileToRendered(val renderedPtsMs: Long) : Decision

        /** Keep waiting for the seek's target frame (ignore unrelated/early frames). */
        data object Ignore : Decision
    }

    fun evaluateRenderedFrame(
        phase: Phase,
        targetMs: Long,
        renderedPtsMs: Long,
        backscanAttempt: Int,
        playWhenReady: Boolean,
    ): Decision {
        if (phase == Phase.IDLE || targetMs < 0L || renderedPtsMs < 0L) return Decision.Ignore
        val errorMs = abs(renderedPtsMs - targetMs)
        val overshootMs = renderedPtsMs - targetMs

        return when (phase) {
            Phase.AWAITING_INITIAL_EXACT -> {
                if (errorMs <= MAX_FRAME_ERROR_MS) {
                    Decision.Accept(errorMs)
                } else if (overshootMs > MAX_FRAME_ERROR_MS && targetMs > 0L && backscanAttempt < MAX_BACKSCAN_ATTEMPTS) {
                    val probeMs = (targetMs - BACKSCAN_OFFSETS_MS[backscanAttempt]).coerceAtLeast(0L)
                    if (probeMs < targetMs) {
                        Decision.BackscanProbe(probeMs = probeMs, nextAttempt = backscanAttempt + 1)
                    } else {
                        Decision.Accept(errorMs)
                    }
                } else if (!playWhenReady && overshootMs > MAX_FRAME_ERROR_MS) {
                    Decision.ReconcileToRendered(renderedPtsMs)
                } else {
                    Decision.Accept(errorMs)
                }
            }

            Phase.AWAITING_KEYFRAME_PRELOAD -> {
                if (errorMs <= MAX_FRAME_ERROR_MS) {
                    // Exact target frame already rendered (e.g., primary seek completed before probe ran).
                    Decision.Accept(errorMs)
                } else if (renderedPtsMs <= targetMs + MAX_FRAME_ERROR_MS) {
                    // Real video keyframe at/before target is now decoded & buffered in SampleQueue.
                    Decision.CommitExactForward(targetMs)
                } else if (backscanAttempt < MAX_BACKSCAN_ATTEMPTS) {
                    val probeMs = (targetMs - BACKSCAN_OFFSETS_MS[backscanAttempt]).coerceAtLeast(0L)
                    Decision.BackscanProbe(probeMs = probeMs, nextAttempt = backscanAttempt + 1)
                } else if (!playWhenReady) {
                    Decision.ReconcileToRendered(renderedPtsMs)
                } else {
                    Decision.Accept(errorMs)
                }
            }

            Phase.AWAITING_FINAL_EXACT -> {
                if (errorMs <= MAX_FRAME_ERROR_MS) {
                    Decision.Accept(errorMs)
                } else if (!playWhenReady && overshootMs > MAX_FRAME_ERROR_MS) {
                    Decision.ReconcileToRendered(renderedPtsMs)
                } else {
                    Decision.Accept(errorMs)
                }
            }

            Phase.IDLE -> Decision.Ignore
        }
    }
}
