@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp

/** Pure accessibility progress resolution for [SeekBar], unit tested on the JVM. */
object SeekBarAccessibility {
    /**
     * Resolves a TalkBack `setProgress` value (in milliseconds within `0f..durationMs.toFloat()`)
     * to a clamped seek target, or `null` when [durationMs] is unknown/non-positive.
     */
    fun resolveTargetMs(targetValue: Float, durationMs: Long): Long? {
        if (durationMs <= 0L || targetValue.isNaN()) return null
        return targetValue.toLong().coerceIn(0L, durationMs)
    }
}

/**
 * The seek bar: 50 dp tall touch strip, 3 dp drawn track, 14 dp thumb.
 *
 * Measured behaviour (MX 3.7.1): the bar is the only seek control in the chrome, it
 * scrubs live, and a drag must not also toggle the chrome.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long,
    previewMs: Long,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (commit: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrubbing = previewMs >= 0
    val shown = if (scrubbing) previewMs else positionMs
    val total = durationMs.coerceAtLeast(1L)

    Box(
        modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .semantics {
                contentDescription = "Seek bar"
                stateDescription = "${Player4State.format(shown)} of ${Player4State.format(durationMs.coerceAtLeast(0L))}"
                // G4-17: TalkBack could read the bar but not move it. A range plus a set action
                // gives it the same control the touch resolver has.
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(
                    current = shown.toFloat().coerceIn(0f, total.toFloat()),
                    range = 0f..total.toFloat(),
                )
                setProgress { targetMs ->
                    // ProgressBarRangeInfo is in [0f..total.toFloat()] ms, so TalkBack passes
                    // targetMs directly in milliseconds (not a 0..1 fraction).
                    val resolved = SeekBarAccessibility.resolveTargetMs(targetMs, durationMs)
                        ?: return@setProgress false
                    onScrubStart()
                    onScrub(resolved)
                    onScrubEnd(true)
                    true
                }
            }
            // G10-03: this bar used to install its own tap and drag detectors *and* sit under the
            // full-screen gesture layer, which handled the same drag. The dead handlers are gone:
            // one owner scrubs (PlayerGestures absolute mode) and the surface slider API above
            // stays for TalkBack.
    ) {
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val cy = size.height / 2f
            val trackH = 3.dp.toPx()
            val thumbR = 14.dp.toPx() / 2f
            val usable = size.width - thumbR * 2
            fun xFor(ms: Long): Float =
                thumbR + (ms.coerceIn(0L, total).toFloat() / total) * usable

            // rest track
            drawRoundRect(
                color = TrackRest,
                topLeft = Offset(thumbR, cy - trackH / 2),
                size = Size(usable, trackH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2)
            )
            // buffered
            val bufferedX = xFor(bufferedMs.coerceAtMost(total))
            if (bufferedX > thumbR) {
                drawRoundRect(
                    color = BrandCyan.copy(alpha = 0.38f),
                    topLeft = Offset(thumbR, cy - trackH / 2),
                    size = Size(bufferedX - thumbR, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2)
                )
            }
            // played
            val px = xFor(shown)
            if (px > thumbR) {
                drawRoundRect(
                    color = BrandCyan,
                    topLeft = Offset(thumbR, cy - trackH / 2),
                    size = Size(px - thumbR, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2)
                )
            }
            // thumb
            drawCircle(color = if (scrubbing) Color.White else BrandCyan, radius = thumbR, center = Offset(px, cy))
            if (scrubbing) drawCircle(color = BrandCyan, radius = thumbR * 0.6f, center = Offset(px, cy))
        }
    }
}
