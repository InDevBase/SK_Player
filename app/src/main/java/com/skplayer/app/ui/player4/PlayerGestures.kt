@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The playback gesture layer, as a Compose modifier.
 *
 * It is deliberately *not* an `AndroidView`. A native child view draws above the whole
 * Compose canvas, so a full-screen gesture view silently swallows every tap meant for the
 * chrome: that is exactly what happened in the first build of this prototype, where the
 * transport row drew correctly but never received a touch.
 *
 * Resolution rules (matching the reference):
 *  - a drag decides its axis once, on the first movement past the slop, and keeps it;
 *  - horizontal -> seek at 60 s per screen width; left third -> brightness; right third ->
 *    volume; the centre column does nothing vertical;
 *  - two fingers -> zoom, a one-finger drag pans while zoomed;
 *  - hold 400 ms -> temporary 2x, released on finger up;
 *  - tap toggles the chrome after the double-tap window; double tap seeks +/-10 s or
 *    toggles play in the centre.
 */
@androidx.compose.runtime.Composable
fun Modifier.playerGestures(
    state: Player4State,
    chromeVisible: Boolean,
    scope: CoroutineScope,
    onChromeTap: (pig: androidx.compose.ui.geometry.Offset, w: Float, h: Float) -> Boolean,
): Modifier {
    // `pointerInput(key)` captures its lambda once per key: reading `chromeVisible` or the
    // resolver directly meant every tap after the first was resolved with the values from
    // the first composition (stale chrome flag, stale seek-button preference). The updated
    // state keeps the gesture scope stable while always reading the current values.
    val chrome = androidx.compose.runtime.rememberUpdatedState(chromeVisible)
    val resolver = androidx.compose.runtime.rememberUpdatedState(onChromeTap)
    return this
    .pointerInput(state.locked) {
        if (state.locked) return@pointerInput
        detectTapGestures(
            onLongPress = { state.startHold() },
            onPress = {
                tryAwaitRelease()
                state.endHold()
            },
            onDoubleTap = { offset ->
                state.onGestureBegin()
                state.onDoubleTap(GestureZone.zoneFor(offset.x, size.width.toFloat()))
            },
            // Taps are resolved here rather than by the buttons themselves. On this
            // platform a native child view (the video surface) sits above the Compose
            // canvas, so a button's own pointer input is not reliably reached; one
            // resolver over the whole surface is deterministic and keeps a single
            // gesture vocabulary.
            onTap = { offset ->
                TapLog.d("onTap " + offset.x + "," + offset.y + " chrome=" + chrome.value)
                if (!state.locked) {
                    val handled = chrome.value &&
                        resolver.value(offset, size.width.toFloat(), size.height.toFloat())
                    if (!handled) state.toggleChrome()
                }
            },
        )
    }
    // G4-02: key only on the lock. Keying on zoomScale restarted this coroutine on the first
    // pinch step, which dropped the rest of the gesture and its trailing onTwoFingerEnd().
    .pointerInput(state.locked) {
        if (state.locked) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            state.onGestureBegin()
            var mode = Mode.NONE
            val seekWindow = state.premiumTools.drag
            var startX = down.position.x
            var startY = down.position.y
            var last = down.position
            var pinchDistance = 0f
            var lastScale = state.zoomScale

            // hold timer: 2x while the finger stays put. The pointer scope is restricted,
            // so the timer runs on the composition scope and is cancelled on release.
            var hold: Job? = scope.launch {
                delay(MX.HOLD_MS)
                if (mode == Mode.NONE) state.startHold()
            }

            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break

                if (pressed.size >= 2) {
                    mode = Mode.ZOOM
                    val changed = pressed.take(2)
                    val d = hypot(
                        changed[0].position.x - changed[1].position.x,
                        changed[0].position.y - changed[1].position.y,
                    )
                    if (pinchDistance > 0f && d > 0f) {
                        val ratio = d / pinchDistance
                        val next = (lastScale * ratio).coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
                        if (abs(next - state.zoomScale) > 0.01f) state.setZoom(next)
                    } else pinchDistance = d
                    if (pinchDistance == 0f) pinchDistance = d
                } else {
                    val change = pressed.first()
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY
                    if (mode == Mode.NONE && (abs(dx) > MX.SLOP_PX || abs(dy) > MX.SLOP_PX)) {
                        hold?.cancel()
                        mode = when {
                            // G9-04: a drag that starts on the toolbar or the transport row
                            // belongs to that row, not to the full-screen seek/volume gesture.
                            state.isOnChrome(startY) && !state.isOnSeekRow(startY) -> Mode.NONE
                            state.zoomScale > 1.05f -> Mode.PAN
                            // G4-09: a horizontal drag that began on the seek bar scrubs to the
                            // finger; the bar's own handlers never fire behind this layer.
                            abs(dx) > abs(dy) && state.isOnSeekRow(startY) -> Mode.SEEK_ABS
                            abs(dx) > abs(dy) -> Mode.SEEK
                            startX < size.width / 3f -> Mode.BRIGHTNESS
                            startX > size.width * 2f / 3f -> Mode.VOLUME
                            else -> Mode.NONE
                        }
                        if (mode == Mode.SEEK) state.onSeekStart()
                    }
                    when (mode) {
                        Mode.SEEK_ABS -> {
                            val left = state.seekBarLeftPx
                            val right = state.seekBarRightPx
                            if (right > left && state.durationMs > 0) {
                                val fraction = ((change.position.x - left) / (right - left)).coerceIn(0f, 1f)
                                val target = (state.durationMs * fraction).toLong()
                                state.onSeekMove(
                                    (target - state.positionMs) / 1000f,
                                    target,
                                )
                            }
                        }
                        Mode.SEEK -> {
                            val fraction = dx / size.width.toFloat()
                            val delta = fraction * seekWindow
                            val target = (state.positionMs + (delta * 1000f).toLong())
                                .coerceIn(0L, state.durationMs.coerceAtLeast(0L))
                            state.onSeekMove(delta, target)
                        }
                        Mode.BRIGHTNESS -> state.onBrightness(-(dy / size.height.toFloat()))
                        Mode.VOLUME -> state.onVolume(-(dy / size.height.toFloat()))
                        Mode.PAN -> state.onPan(change.position.x - last.x, change.position.y - last.y)
                        else -> Unit
                    }
                    if (mode != Mode.NONE) change.consume()
                    last = change.position
                    if (change.positionChanged()) change.consume()
                }
            }
            hold?.cancel()
            when (mode) {
                Mode.SEEK, Mode.SEEK_ABS -> state.onSeekEnd(true)
                Mode.BRIGHTNESS, Mode.VOLUME, Mode.PAN -> state.onGestureEnd()
                Mode.ZOOM -> state.onTwoFingerEnd()
                Mode.NONE -> Unit
            }
            state.endHold()
        }
    }
}

enum class Mode { NONE, SEEK, SEEK_ABS, BRIGHTNESS, VOLUME, ZOOM, PAN }
