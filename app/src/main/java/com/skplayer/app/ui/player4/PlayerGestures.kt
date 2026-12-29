@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure drag-gesture classifier used by [playerGestures] and unit-tested on the JVM.
 *
 * Enforces density-scaled touch slop, top/bottom edge exclusion (so system status/navigation
 * swipes never mis-trigger brightness or volume), 1.15x directional axis hysteresis, and
 * dedicated left/right vertical zones with a dead center column.
 */
internal object GestureClassifier {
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
            ax > ay * 1.15f -> Mode.SEEK
            ay > ax * 1.15f && width > 0f && startX < width * 0.40f -> Mode.BRIGHTNESS
            ay > ax * 1.15f && width > 0f && startX > width * 0.60f -> Mode.VOLUME
            else -> Mode.NONE
        }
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
 * Replaces the previous competing dual-pointerInput setup so:
 * - Real-finger tap jitter never cancels taps or double-taps.
 * - Taps on visible chrome controls fire immediately (0 ms delay, no double-tap wait).
 * - Video-surface double-taps seek Left/Right (with cumulative rapid taps) or toggle Play/Pause.
 * - Horizontal drags seek smoothly; SeekBar drags scrub directly to finger position.
 * - Left/right vertical drags adjust brightness (seeded from system level) and volume smoothly
 *   with top/bottom edge exclusion and directional hysteresis.
 * - Two-finger pinch zooms smoothly with post-pinch single-finger lockout and clamped 1-finger pan.
 * - Long-press (420 ms) on empty video surface engages hold-to-speed without conflicting with chrome.
 * - Locked mode blocks all playback gestures and flashes the Unlock chip on tap.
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
    val slopDpPx = with(density) { MX.SLOP_DP.dp.toPx() }
    val edgeExclusionPx = with(density) { MX.EDGE_EXCLUSION_DP.dp.toPx() }

    return this.pointerInput(state.locked) {
        val slopPx = maxOf(viewConfiguration.touchSlop, slopDpPx)
        val doubleTapMaxDist = slopPx * 5f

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
            var pinchStartSpan = 0f
            var pinchBaseScale = state.zoomScale

            val seekWindow = state.premiumTools.drag
            val startOnSeekRow = state.isOnSeekRow(startY)
            val startOnNonSeekChrome = state.isOnChrome(startY) && !startOnSeekRow
            val startInEdge = startY < edgeExclusionPx || startY > height - edgeExclusionPx

            state.onGestureBegin()

            var holdJob: Job? = if (!startOnNonSeekChrome && !startOnSeekRow && !startInEdge) {
                scope.launch {
                    delay(MX.HOLD_MS)
                    if (mode == Mode.NONE && !multiTouch && !movedPastSlop) {
                        tapCoord.reset()
                        holdActive = true
                        state.startHold()
                    }
                }
            } else null

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break

                if (pressed.size >= 2) {
                    holdJob?.cancel()
                    if (holdActive) {
                        holdActive = false
                        state.endHold()
                    }
                    tapCoord.reset()
                    if (!multiTouch) {
                        multiTouch = true
                        mode = Mode.ZOOM
                        pinchBaseScale = state.zoomScale
                        pinchStartSpan = 0f
                    }
                    val p0 = pressed[0].position
                    val p1 = pressed[1].position
                    val span = hypot(p0.x - p1.x, p0.y - p1.y)
                    if (pinchStartSpan <= 0f) {
                        if (span > 10f) pinchStartSpan = span
                    } else if (span > 10f) {
                        val ratio = span / pinchStartSpan
                        val next = (pinchBaseScale * ratio).coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
                        if (abs(next - state.zoomScale) > 0.01f) state.setZoom(next)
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
                        tapCoord.reset()
                        if (mode == Mode.SEEK || mode == Mode.SEEK_ABS) {
                            state.onSeekStart()
                        }
                    }
                }

                when (mode) {
                    Mode.SEEK_ABS -> {
                        val left = state.seekBarLeftPx
                        val right = state.seekBarRightPx
                        if (right > left && state.durationMs > 0) {
                            val fraction = ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
                            val target = (state.durationMs * fraction).toLong()
                            state.onSeekMove((target - state.positionMs) / 1000f, target)
                        }
                        change.consume()
                    }
                    Mode.SEEK -> {
                        val fraction = dx / width
                        val delta = fraction * seekWindow
                        val target = (state.positionMs + (delta * 1000f).toLong())
                            .coerceIn(0L, state.durationMs.coerceAtLeast(0L))
                        state.onSeekMove(delta, target)
                        change.consume()
                    }
                    Mode.BRIGHTNESS -> {
                        // 65% of screen height spans the full 0..100% range comfortably for one thumb.
                        val span = (height * 0.65f).coerceAtLeast(1f)
                        state.onBrightness(-(dy / span))
                        change.consume()
                    }
                    Mode.VOLUME -> {
                        val span = (height * 0.65f).coerceAtLeast(1f)
                        state.onVolume(-(dy / span))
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
                state.endHold()
                return@awaitEachGesture
            }

            when (mode) {
                Mode.SEEK, Mode.SEEK_ABS -> {
                    state.onSeekEnd(true)
                    return@awaitEachGesture
                }
                Mode.BRIGHTNESS, Mode.VOLUME, Mode.PAN -> {
                    state.onGestureEnd()
                    return@awaitEachGesture
                }
                Mode.ZOOM -> {
                    state.onTwoFingerEnd()
                    return@awaitEachGesture
                }
                Mode.NONE -> {
                    if (multiTouch) {
                        state.onTwoFingerEnd()
                        return@awaitEachGesture
                    }
                    if (movedPastSlop) {
                        return@awaitEachGesture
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
                now - tapCoord.lastTapAtMs <= MX.DOUBLE_TAP_MS + 80L &&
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

            // First tap on empty video surface: toggle chrome after the double-tap window.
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
