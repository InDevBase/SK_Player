@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/**
 * Pure drag-gesture classifier used by [playerGestures] and unit-tested on the JVM.
 *
 * Enforces density-scaled touch slop, generous top/bottom system-bar edge exclusion (`40 dp` so
 * notification pull-downs and gesture nav swipes never misfire brightness or volume), strict
 * `1.65×` directional axis lock (~31° cone, rejecting ambiguous diagonals), and dedicated
 * left/right vertical zones with a dead center column.
 */
internal object GestureClassifier {
    private const val AXIS_LOCK_RATIO = 1.65f

    fun classifyDrag(
        startX: Float,
        startY: Float,
        dx: Float,
        dy: Float,
        width: Float,
        height: Float,
        slopPx: Float,
        edgeExclusionPx: Float,
        onNonSeekChrome: Boolean,
        onSeekRow: Boolean,
        isZoomed: Boolean,
    ): Mode {
        if (abs(dx) <= slopPx && abs(dy) <= slopPx) return Mode.NONE
        if (onNonSeekChrome) return Mode.NONE
        if (onSeekRow && abs(dx) >= abs(dy)) return Mode.SEEK_ABS
        if (startY < edgeExclusionPx || startY > height - edgeExclusionPx) return Mode.NONE
        if (isZoomed) return Mode.PAN
        val ax = abs(dx)
        val ay = abs(dy)
        return when {
            ax > ay * AXIS_LOCK_RATIO -> Mode.SEEK
            ay > ax * AXIS_LOCK_RATIO && width > 0f && startX < width * 0.40f -> Mode.BRIGHTNESS
            ay > ax * AXIS_LOCK_RATIO && width > 0f && startX > width * 0.60f -> Mode.VOLUME
            else -> Mode.NONE
        }
    }
}

/**
 * Pure, JVM-testable seek & scrub mathematics designed for natural, zero-jump control:
 * - Horizontal drag subtracts the gesture lock point (`effectiveDx`) so seeking starts from
 *   `0.0 s` with zero deadzone jump.
 * - Uses natural duration-aware sensitivity (unless the user explicitly customized the drag
 *   window in Premium Tools) with gentle progressive acceleration on long sweeps and 3×
 *   vertical fine-scrubbing when sliding upward (`>= 48 dp`).
 * - SeekBar supports immediate 0-slop grab plus Media3-style 3× vertical fine-scrubbing above
 *   the timeline track.
 * - Cumulative double-tap seeks anchor on the pending target timestamp so rapid taps never lose
 *   steps to asynchronous decoder flush latency.
 */
internal object GestureMath {

    /** Natural full-width seek span in seconds, adapting cleanly to short clips vs feature films. */
    fun naturalSeekWindowSeconds(durationMs: Long, configuredWindowSec: Int): Float {
        if (configuredWindowSec != MX.SEEK_WINDOW_S && configuredWindowSec > 0) {
            return configuredWindowSec.toFloat()
        }
        val durSec = (durationMs / 1000f).coerceAtLeast(0f)
        return when {
            durSec <= 0f -> 60f
            durSec <= 90f -> (durSec * 0.65f).coerceIn(18f, 60f)
            durSec <= 1800f -> 75f
            else -> 110f
        }
    }

    /**
     * Smooth, bounded velocity assist for horizontal swipe seeking (`P1-GESTURE-01`):
     * - Slow surgical drags (`<= 120 dp/s`): strictly `1.0×` (crisp 1 s control, zero overshoot).
     * - Brisk sweeps (`120..900 dp/s`): gentle progressive boost up to `1.45×`.
     * - Never exceeds `1.45×` and returns `1.0×` for non-finite/negative speeds.
     */
    fun velocityAssistFactor(speedDpPerSec: Float): Float {
        if (!speedDpPerSec.isFinite() || speedDpPerSec <= 120f) return 1f
        val norm = ((speedDpPerSec - 120f) / 780f).coerceIn(0f, 1f)
        return 1f + norm * 0.45f
    }

    /**
     * Converts deadzone-subtracted horizontal displacement [effectiveDxPx] into seek delta seconds.
     * Small thumb nudges remain strictly linear for crisp 1 s precision; longer sweeps (`> 30%`
     * of width) gently accelerate; brisk finger sweeps apply bounded [velocityFactor]; sliding
     * upward engages 3× fine-scrub division (which disables velocity assist for pinpoint accuracy).
     */
    fun horizontalSeekDeltaSeconds(
        effectiveDxPx: Float,
        widthPx: Float,
        durationMs: Long,
        configuredWindowSec: Int,
        fineScrub: Boolean = false,
        velocityFactor: Float = 1f,
    ): Float {
        if (widthPx <= 1f || effectiveDxPx == 0f) return 0f
        val frac = (effectiveDxPx / widthPx).coerceIn(-1.5f, 1.5f)
        val absFrac = abs(frac)
        val accel = if (absFrac > 0.30f) 1f + (absFrac - 0.30f) * 0.70f else 1f
        val windowSec = naturalSeekWindowSeconds(durationMs, configuredWindowSec)
        val safeVel = if (fineScrub || !velocityFactor.isFinite()) 1f else velocityFactor.coerceIn(1f, 1.45f)
        val raw = sign(frac) * absFrac * accel * safeVel * windowSec
        return if (fineScrub) raw / MX.FINE_SCRUB_RATIO else raw
    }

    /**
     * Computes absolute SeekBar position with Media3-style 3× vertical fine-scrubbing when the
     * pointer moves [fineThresholdPx] above [seekRowTopPx].
     */
    fun seekBarTargetMs(
        xPx: Float,
        coarseAnchorXPx: Float,
        yPx: Float,
        seekRowTopPx: Float,
        leftPx: Float,
        rightPx: Float,
        durationMs: Long,
        fineThresholdPx: Float,
    ): Pair<Long, Boolean> {
        if (rightPx <= leftPx || durationMs <= 0L) return 0L to false
        val fine = seekRowTopPx > 0f && (seekRowTopPx - yPx) >= fineThresholdPx
        val effectiveX = if (fine) {
            coarseAnchorXPx + (xPx - coarseAnchorXPx) / MX.FINE_SCRUB_RATIO
        } else {
            xPx
        }
        val fraction = ((effectiveX - leftPx) / (rightPx - leftPx)).coerceIn(0f, 1f)
        return (durationMs * fraction).toLong().coerceIn(0L, durationMs) to fine
    }

    /**
     * Anchors rapid cumulative double-tap / step seeks on [pendingTargetMs] while in the
     * multi-tap window so asynchronous Media3 seek flushes never drop rapid taps.
     */
    fun resolveCumulativeSeekTargetMs(
        livePositionMs: Long,
        pendingTargetMs: Long,
        durationMs: Long,
        deltaSeconds: Int,
        usePendingAnchor: Boolean,
    ): Long {
        val base = if (usePendingAnchor && pendingTargetMs >= 0L) pendingTargetMs else livePositionMs
        val raw = base + deltaSeconds * 1000L
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }
}

private class TapCoordinator {
    var pendingTapJob: Job? = null
    var lastTapAtMs: Long = 0L
    var lastTapPos: Offset = Offset.Zero
    var lastTapZone: Zone? = null
    var inCumulativeDoubleTap: Boolean = false

    fun reset() {
        pendingTapJob?.cancel()
        pendingTapJob = null
        inCumulativeDoubleTap = false
        lastTapZone = null
    }
}

/**
 * Single unified Compose playback gesture engine.
 *
 * Engineered for low latency, zero jump, and strict conflict prevention:
 * - Zero synchronous Binder IPCs on `ACTION_DOWN` (volume/brightness state loads lazily ONLY
 *   when a vertical drag actually locks).
 * - Immediate 0-slop SeekBar scrubbing with 3× slide-up fine precision and throttled live
 *   keyframe preview.
 * - Zero-jump horizontal swipe seeking anchored to a frozen `seekBaseMs` and lock-point `lockX`.
 * - Strict `1.65×` directional axis lock and `40 dp` top/bottom system-bar edge protection.
 * - Reliable cumulative double-tap seeking (`700 ms` multi-tap window) and snappy `200 ms`
 *   single-tap chrome toggle.
 * - Clean `6%` pinch-to-zoom deadzone, GPU draw-phase zoom/pan, and haptic hold-to-2× (`350 ms`)
 *   that never conflicts with Center-positioned transport controls.
 */
@androidx.compose.runtime.Composable
fun Modifier.playerGestures(
    state: Player4State,
    chromeVisible: Boolean,
    scope: CoroutineScope,
    onChromeTap: (pos: Offset, w: Float, h: Float) -> Boolean,
): Modifier {
    val chrome = rememberUpdatedState(chromeVisible)
    val resolver = rememberUpdatedState(onChromeTap)
    val tapCoord = remember { TapCoordinator() }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val slopDpPx = with(density) { MX.SLOP_DP.dp.toPx() }
    val edgeExclusionPx = with(density) { MX.EDGE_EXCLUSION_DP.dp.toPx() }
    val fineScrubYPx = with(density) { MX.FINE_SCRUB_Y_DP.dp.toPx() }

    return this.pointerInput(state.locked) {
        val slopPx = maxOf(viewConfiguration.touchSlop, slopDpPx)
        val holdSlopPx = maxOf(slopPx * 1.8f, with(density) { 18.dp.toPx() })
        val doubleTapMaxDist = slopPx * 5.5f

        if (state.locked) {
            tapCoord.reset()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var moved = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size > 1) moved = true
                    val p = pressed.first().position
                    if (hypot(p.x - down.position.x, p.y - down.position.y) > slopPx) moved = true
                    event.changes.forEach { it.consume() }
                }
                if (!moved) {
                    state.flashUnlockChip()
                }
            }
            return@pointerInput
        }

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val width = size.width.toFloat().coerceAtLeast(1f)
            val height = size.height.toFloat().coerceAtLeast(1f)
            val startX = down.position.x
            val startY = down.position.y
            var last = down.position
            var mode = Mode.NONE
            var multiTouch = false
            var holdActive = false
            var movedPastSlop = false
            var movedPastHoldSlop = false
            var pinchStartSpan = 0f
            var pinchBaseScale = state.zoomScale
            var pinchEngaged = false

            // Frozen gesture anchors (eliminates start jumps & ticking-position drift).
            var seekBaseMs = 0L
            var lockX = startX
            var lockY = startY
            var coarseScrubAnchorX = startX
            var gestureFinalized = false
            var gestureCancelled = false

            val seekWindow = state.premiumTools.drag
            val isChromeNow = chrome.value
            val startOnSeekRow = state.isOnSeekRow(startY)
            val startOnSeekTrack = isChromeNow && startOnSeekRow &&
                state.seekBarRightPx > state.seekBarLeftPx &&
                startX >= state.seekBarLeftPx - slopPx &&
                startX <= state.seekBarRightPx + slopPx
            val startOnChromeHit = isChromeNow && state.hitRegistry.hitTest(startX, startY) != null
            val startOnNonSeekChrome = (state.isOnChrome(startY) && !startOnSeekRow) || startOnChromeHit
            val startInEdge = startY < edgeExclusionPx || startY > height - edgeExclusionPx

            // Immediate 0-slop SeekBar grab: thumb tracks finger instantaneously on press, while
            // deferring live keyframe preview until actual dragging (so a direct SeekBar tap goes
            // straight to SeekParameters.EXACT on release with zero keyframe jump, R2-01).
            if (startOnSeekTrack && state.durationMs > 0L) {
                tapCoord.reset()
                mode = Mode.SEEK_ABS
                coarseScrubAnchorX = startX
                seekBaseMs = state.onSeekStart()
                val (target, fine) = GestureMath.seekBarTargetMs(
                    xPx = startX,
                    coarseAnchorXPx = coarseScrubAnchorX,
                    yPx = startY,
                    seekRowTopPx = state.seekRowTopPx,
                    leftPx = state.seekBarLeftPx,
                    rightPx = state.seekBarRightPx,
                    durationMs = state.durationMs,
                    fineThresholdPx = fineScrubYPx,
                )
                state.onSeekMove((target - seekBaseMs) / 1000f, target, fineScrub = fine, livePreview = false)
                down.consume()
            }

            var holdJob: Job? = if (mode == Mode.NONE && !startOnNonSeekChrome && !startOnSeekRow && !startInEdge) {
                scope.launch {
                    delay(MX.HOLD_MS)
                    if (mode == Mode.NONE && !multiTouch && !movedPastHoldSlop && !state.locked) {
                        tapCoord.reset()
                        holdActive = true
                        TapLog.d("hold_start speed=${state.premiumTools.hold}")
                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                        state.startHold()
                    }
                }
            } else null

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        // Detect system gesture cancellation (e.g. edge-back/shade pull-down/consumed release)
                        // so an interrupted drag cancels cleanly instead of committing an unintended seek.
                        gestureCancelled = event.type != PointerEventType.Release ||
                            event.changes.any { it.previousPressed && !it.pressed && it.isConsumed }
                        break
                    }

                    if (pressed.size >= 2) {
                        holdJob?.cancel()
                        if (holdActive) {
                            holdActive = false
                            state.endHold()
                        }
                        if (mode == Mode.SEEK || mode == Mode.SEEK_ABS) {
                            state.onSeekEnd(commit = false)
                        }
                        tapCoord.reset()
                        if (!multiTouch) {
                            multiTouch = true
                            mode = Mode.ZOOM
                            pinchBaseScale = state.zoomScale
                            pinchStartSpan = 0f
                            pinchEngaged = false
                        }
                        val p0 = pressed[0].position
                        val p1 = pressed[1].position
                        val span = hypot(p0.x - p1.x, p0.y - p1.y)
                        if (pinchStartSpan <= 0f) {
                            if (span > 16f) pinchStartSpan = span
                        } else if (span > 16f) {
                            val rawRatio = span / pinchStartSpan
                            if (!pinchEngaged) {
                                if (abs(rawRatio - 1f) >= MX.PINCH_DEADZONE) {
                                    pinchEngaged = true
                                    pinchStartSpan = span
                                    pinchBaseScale = state.zoomScale
                                }
                            } else {
                                val ratio = span / pinchStartSpan
                                val next = (pinchBaseScale * ratio).coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
                                if (abs(next - state.zoomScale) > 0.008f) state.setZoom(next)
                            }
                        }
                        event.changes.forEach { it.consume() }
                        continue
                    }

                    // After a 2-finger pinch drops back to 1 finger, wait until all fingers lift
                    // so releasing one finger never triggers a stray seek/brightness/volume jump.
                    if (multiTouch) {
                        event.changes.forEach { it.consume() }
                        continue
                    }

                    val change = pressed.first()
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY
                    if (!movedPastSlop && (abs(dx) > slopPx || abs(dy) > slopPx)) {
                        movedPastSlop = true
                    }
                    if (!movedPastHoldSlop && hypot(dx, dy) > holdSlopPx) {
                        movedPastHoldSlop = true
                        holdJob?.cancel()
                    }

                    if (holdActive) {
                        change.consume()
                        last = change.position
                        continue
                    }

                    if (mode == Mode.NONE && movedPastSlop) {
                        mode = GestureClassifier.classifyDrag(
                            startX = startX,
                            startY = startY,
                            dx = dx,
                            dy = dy,
                            width = width,
                            height = height,
                            slopPx = slopPx,
                            edgeExclusionPx = edgeExclusionPx,
                            onNonSeekChrome = startOnNonSeekChrome,
                            onSeekRow = startOnSeekRow,
                            isZoomed = state.zoomScale > 1.05f,
                        )
                        if (mode != Mode.NONE) {
                            holdJob?.cancel()
                            tapCoord.reset()
                            lockX = change.position.x
                            lockY = change.position.y
                            when (mode) {
                                Mode.SEEK, Mode.SEEK_ABS -> {
                                    coarseScrubAnchorX = change.position.x
                                    seekBaseMs = state.onSeekStart()
                                }
                                Mode.BRIGHTNESS -> state.onBrightnessBegin()
                                Mode.VOLUME -> state.onVolumeBegin()
                                else -> Unit
                            }
                        }
                    }

                    when (mode) {
                        Mode.SEEK_ABS -> {
                            if (state.seekBarRightPx > state.seekBarLeftPx && state.durationMs > 0L) {
                                val (target, fine) = GestureMath.seekBarTargetMs(
                                    xPx = change.position.x,
                                    coarseAnchorXPx = coarseScrubAnchorX,
                                    yPx = change.position.y,
                                    seekRowTopPx = state.seekRowTopPx,
                                    leftPx = state.seekBarLeftPx,
                                    rightPx = state.seekBarRightPx,
                                    durationMs = state.durationMs,
                                    fineThresholdPx = fineScrubYPx,
                                )
                                if (!fine) coarseScrubAnchorX = change.position.x
                                state.onSeekMove((target - seekBaseMs) / 1000f, target, fineScrub = fine, livePreview = true)
                            }
                            change.consume()
                        }
                        Mode.SEEK -> {
                            // Strictly odd-symmetric positional displacement (delta(-dx) == -delta(+dx))
                            // eliminates alternating left/right swipe drift and lift-off snap-back (R2-T027).
                            val effectiveDx = change.position.x - lockX
                            val fine = (lockY - change.position.y) >= fineScrubYPx
                            val delta = GestureMath.horizontalSeekDeltaSeconds(
                                effectiveDxPx = effectiveDx,
                                widthPx = width,
                                durationMs = state.durationMs,
                                configuredWindowSec = seekWindow,
                                fineScrub = fine,
                                velocityFactor = 1f,
                            )
                            val dur = state.durationMs
                            val rawTarget = seekBaseMs + (delta * 1000f).toLong()
                            val target = if (dur > 0L) rawTarget.coerceIn(0L, dur) else rawTarget.coerceAtLeast(0L)
                            state.onSeekMove(delta, target, fineScrub = fine, livePreview = false)
                            change.consume()
                        }
                        Mode.BRIGHTNESS -> {
                            // ~65% of screen height covers full 0..100% brightness cleanly from lockY.
                            val span = (height * 0.65f).coerceAtLeast(1f)
                            val effectiveDy = change.position.y - lockY
                            state.onBrightness(-(effectiveDy / span))
                            change.consume()
                        }
                        Mode.VOLUME -> {
                            val span = (height * 0.65f).coerceAtLeast(1f)
                            val effectiveDy = change.position.y - lockY
                            val crossedBoost = state.onVolume(-(effectiveDy / span))
                            if (crossedBoost) {
                                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                            }
                            change.consume()
                        }
                        Mode.PAN -> {
                            state.onPan(change.position.x - last.x, change.position.y - last.y, width, height)
                            change.consume()
                        }
                        else -> Unit
                    }
                    last = change.position
                }

                holdJob?.cancel()
                if (holdActive) {
                    holdActive = false
                    gestureFinalized = true
                    TapLog.d("hold_end")
                    state.endHold()
                    return@awaitEachGesture
                }

                when (mode) {
                    Mode.SEEK, Mode.SEEK_ABS -> {
                        gestureFinalized = true
                        TapLog.d(if (gestureCancelled) "seek_cancel mode=$mode" else "seek_commit mode=$mode target=${state.seekPreviewMs}")
                        state.onSeekEnd(commit = !gestureCancelled)
                        return@awaitEachGesture
                    }
                    Mode.BRIGHTNESS, Mode.VOLUME, Mode.PAN -> {
                        gestureFinalized = true
                        state.onGestureEnd()
                        return@awaitEachGesture
                    }
                    Mode.ZOOM -> {
                        gestureFinalized = true
                        if (pinchEngaged) state.onTwoFingerEnd()
                        return@awaitEachGesture
                    }
                    Mode.NONE -> {
                        if (multiTouch) {
                            gestureFinalized = true
                            if (pinchEngaged) state.onTwoFingerEnd()
                            return@awaitEachGesture
                        }
                        if (movedPastSlop || gestureCancelled) {
                            gestureFinalized = true
                            return@awaitEachGesture
                        }
                    }
                }
                gestureFinalized = true
            } finally {
                holdJob?.cancel()
                if (!gestureFinalized) {
                    // Coroutine cancelled mid-gesture (lock toggle, PiP entry, orientation change):
                    // restore playback speed, SeekParameters.EXACT, and HUD state deterministically.
                    if (holdActive) {
                        holdActive = false
                        state.endHold()
                    }
                    when (mode) {
                        Mode.SEEK, Mode.SEEK_ABS -> state.onSeekEnd(commit = false)
                        Mode.BRIGHTNESS, Mode.VOLUME, Mode.PAN -> state.onGestureEnd()
                        Mode.ZOOM -> if (pinchEngaged) state.onTwoFingerEnd()
                        Mode.NONE -> Unit
                    }
                }
            }

            // Clean single tap (moved <= slopPx, single finger, not hold).
            val upPos = last
            TapLog.d("onTap ${upPos.x},${upPos.y} chrome=${chrome.value}")

            // 1. Visible chrome buttons respond IMMEDIATELY (0 ms delay, no double-tap wait).
            if (chrome.value && resolver.value(upPos, width, height)) {
                tapCoord.reset()
                if (state.chromeVisible && state.isPlaying && !state.drawerOpen && state.dialog == null) {
                    state.showChrome()
                }
                return@awaitEachGesture
            }

            // 2. Video-surface tap / double-tap / cumulative rapid double-tap seeking.
            val zone = GestureZone.zoneFor(upPos.x, width)
            val now = SystemClock.elapsedRealtime()
            val withinDist = hypot(upPos.x - tapCoord.lastTapPos.x, upPos.y - tapCoord.lastTapPos.y) <= doubleTapMaxDist

            if (zone != Zone.CENTRE &&
                tapCoord.inCumulativeDoubleTap &&
                zone == tapCoord.lastTapZone &&
                now - tapCoord.lastTapAtMs <= MX.MULTI_TAP_WINDOW_MS &&
                withinDist
            ) {
                tapCoord.pendingTapJob?.cancel()
                tapCoord.lastTapAtMs = now
                tapCoord.lastTapPos = upPos
                state.onDoubleTap(zone)
                return@awaitEachGesture
            }

            if (tapCoord.pendingTapJob?.isActive == true &&
                zone == tapCoord.lastTapZone &&
                now - tapCoord.lastTapAtMs <= MX.DOUBLE_TAP_ACCEPT_MS &&
                withinDist
            ) {
                tapCoord.pendingTapJob?.cancel()
                tapCoord.pendingTapJob = null
                tapCoord.inCumulativeDoubleTap = (zone != Zone.CENTRE)
                tapCoord.lastTapAtMs = now
                tapCoord.lastTapPos = upPos
                state.onDoubleTap(zone)
                return@awaitEachGesture
            }

            // First tap on empty video surface: snappy 200 ms double-tap window before toggling chrome.
            tapCoord.pendingTapJob?.cancel()
            tapCoord.inCumulativeDoubleTap = false
            tapCoord.lastTapAtMs = now
            tapCoord.lastTapPos = upPos
            tapCoord.lastTapZone = zone
            tapCoord.pendingTapJob = scope.launch {
                delay(MX.DOUBLE_TAP_MS)
                state.toggleChrome()
            }
        }
    }
}

enum class Mode { NONE, SEEK, SEEK_ABS, BRIGHTNESS, VOLUME, ZOOM, PAN }
