@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
 * The seek bar: 48 dp tall touch strip, 3.5 dp drawn track, 14 dp thumb.
 *
 * Uses lambda state providers inside `Canvas` draw phase so 60–120 Hz scrub drags and 6 Hz playback
 * clock ticks invalidate only GPU drawing instead of recomposing the surrounding chrome tree.
 */
@Composable
fun SeekBar(
    positionMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    bufferedMsProvider: () -> Long,
    previewMsProvider: () -> Long,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (commit: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .semantics {
                val previewMs = previewMsProvider()
                val durationMs = durationMsProvider()
                val shown = if (previewMs >= 0L) previewMs else positionMsProvider()
                val total = durationMs.coerceAtLeast(1L)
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
                    val resolved = SeekBarAccessibility.resolveTargetMs(targetMs, durationMsProvider())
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
            val previewMs = previewMsProvider()
            val scrubbing = previewMs >= 0L
            val shown = if (scrubbing) previewMs else positionMsProvider()
            val total = durationMsProvider().coerceAtLeast(1L)
            val bufferedMs = bufferedMsProvider()

            val cy = size.height / 2f
            val trackH = if (scrubbing) 5.dp.toPx() else 3.5.dp.toPx()
            val thumbR = if (scrubbing) 9.dp.toPx() else 7.dp.toPx()
            val usable = (size.width - thumbR * 2).coerceAtLeast(1f)
            fun xFor(ms: Long): Float =
                thumbR + (ms.coerceIn(0L, total).toFloat() / total) * usable

            // rest track
            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = Offset(thumbR, cy - trackH / 2),
                size = Size(usable, trackH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2),
            )
            // buffered
            val bufferedX = xFor(bufferedMs.coerceAtMost(total))
            if (bufferedX > thumbR) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.46f),
                    topLeft = Offset(thumbR, cy - trackH / 2),
                    size = Size(bufferedX - thumbR, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2),
                )
            }
            // played
            val px = xFor(shown)
            if (px > thumbR) {
                drawRoundRect(
                    color = BrandCyan,
                    topLeft = Offset(thumbR, cy - trackH / 2),
                    size = Size(px - thumbR, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2),
                )
            }
            // outer glow + crisp thumb
            if (scrubbing) {
                drawCircle(color = BrandCyan.copy(alpha = 0.30f), radius = thumbR + 5.dp.toPx(), center = Offset(px, cy))
            }
            drawCircle(color = Color.White, radius = thumbR, center = Offset(px, cy))
            drawCircle(color = BrandCyan, radius = thumbR * 0.62f, center = Offset(px, cy))
        }
    }
}
