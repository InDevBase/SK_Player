package com.skplayer.app.ui.player4

import androidx.compose.ui.graphics.Color
import com.skplayer.app.ui.b2.b2Colors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit regression suite for the SK Player 4.2 UX Redesign & Gesture Optimization:
 * - Zero-jump deadzone-subtracted horizontal seek & duration-aware sensitivity.
 * - 3x vertical fine-scrubbing for both horizontal swipe and SeekBar drag.
 * - Pending-anchor cumulative multi-tap seeking (immune to async decoder flush lag).
 * - Strict 1.65x directional axis lock & 40 dp top/bottom edge exclusion.
 * - Classic white Light theme, balanced Graphite Dark ladder, and retained pure-black AMOLED.
 */
class GestureAndUxRedesignTest {

    @Test
    fun horizontalSeekStartsAtZeroWithGentlePrecisionAndDurationAwareSensitivity() {
        // Zero effective displacement after lock point -> strictly 0.0 s (zero deadzone jump!)
        assertEquals(0f, GestureMath.horizontalSeekDeltaSeconds(0f, 1920f, 120_000L, 60), 0.0001f)

        // Small micro-nudge (16 px past lock on 1920 px landscape) is crisp & sub-second (< 0.7 s)
        val micro = GestureMath.horizontalSeekDeltaSeconds(16f, 1920f, 120_000L, 60)
        assertTrue("Micro drag should be smooth (<0.7s), got $micro", micro in 0.1f..0.7f)

        // Duration-aware scaling: short clip < standard clip < feature movie
        val shortSpan = GestureMath.naturalSeekWindowSeconds(45_000L, 60)
        val standardSpan = GestureMath.naturalSeekWindowSeconds(600_000L, 60)
        val movieSpan = GestureMath.naturalSeekWindowSeconds(7_200_000L, 60)
        assertTrue("Short ($shortSpan) < standard ($standardSpan) < movie ($movieSpan)",
            shortSpan < standardSpan && standardSpan < movieSpan)

        // Explicit user-customized drag window in Premium Tools is respected
        assertEquals(180f, GestureMath.naturalSeekWindowSeconds(600_000L, 180), 0.01f)

        // Fine-scrub divides sensitivity cleanly by 3x and ignores velocity assist
        val coarse = GestureMath.horizontalSeekDeltaSeconds(400f, 1920f, 600_000L, 60, fineScrub = false)
        val fine = GestureMath.horizontalSeekDeltaSeconds(400f, 1920f, 600_000L, 60, fineScrub = true, velocityFactor = 1.45f)
        assertEquals(coarse / MX.FINE_SCRUB_RATIO, fine, 0.01f)
    }

    @Test
    fun velocityAssistPreservesSlowPrecisionAndCapsBriskSweepBoost() {
        // Slow surgical drags <= 120 dp/s stay strictly 1.0x
        assertEquals(1f, GestureMath.velocityAssistFactor(0f), 0.0001f)
        assertEquals(1f, GestureMath.velocityAssistFactor(60f), 0.0001f)
        assertEquals(1f, GestureMath.velocityAssistFactor(120f), 0.0001f)
        assertEquals(1f, GestureMath.velocityAssistFactor(-50f), 0.0001f)
        assertEquals(1f, GestureMath.velocityAssistFactor(Float.NaN), 0.0001f)

        // Moderate sweep smoothly assists; very fast sweep caps strictly at 1.45x
        val mid = GestureMath.velocityAssistFactor(510f)
        assertTrue("Mid sweep ($mid) should be strictly between 1.0 and 1.45", mid in 1.15f..1.35f)
        assertEquals(1.45f, GestureMath.velocityAssistFactor(900f), 0.001f)
        assertEquals(1.45f, GestureMath.velocityAssistFactor(2500f), 0.001f)

        // Brisk horizontal swipe covers smoothly more ground than a slow drag of equal distance
        val slowDelta = GestureMath.horizontalSeekDeltaSeconds(300f, 1920f, 600_000L, 60, fineScrub = false, velocityFactor = 1f)
        val briskDelta = GestureMath.horizontalSeekDeltaSeconds(300f, 1920f, 600_000L, 60, fineScrub = false, velocityFactor = 1.45f)
        assertEquals(slowDelta * 1.45f, briskDelta, 0.05f)
    }

    @Test
    fun seekBarTracksOneToOneAndEngagesThreeXFineScrubAboveTimeline() {
        val left = 200f
        val right = 1700f
        val dur = 120_000L
        val rowTop = 800f
        val threshold = 126f // ~48 dp at 420 dpi

        // Midpoint along track -> 50% duration (60_000 ms), coarse mode
        val (midMs, midFine) = GestureMath.seekBarTargetMs(950f, 950f, 820f, rowTop, left, right, dur, threshold)
        assertEquals(60_000L, midMs)
        assertFalse(midFine)

        // Slide 150 px above rowTop (> 126 px threshold) and move +300 px right -> only +100 px effective (3x precision!)
        val (fineMs, isFine) = GestureMath.seekBarTargetMs(1250f, 950f, 650f, rowTop, left, right, dur, threshold)
        assertTrue(isFine)
        // Expected: (950 + 100 - 200) / 1500 * 120_000 = 850 / 1500 * 120_000 = 68_000 ms
        assertEquals(68_000L, fineMs)
    }

    @Test
    fun cumulativeMultiTapSeekAnchorsToPendingTargetIgnoringStaleEnginePosition() {
        val dur = 120_000L
        // Engine still reports stale 20_000 ms while user taps right 3 times rapidly (+10s x 3)
        val t1 = GestureMath.resolveCumulativeSeekTargetMs(20_000L, -1L, dur, 10, usePendingAnchor = false)
        val t2 = GestureMath.resolveCumulativeSeekTargetMs(20_000L, t1, dur, 10, usePendingAnchor = true)
        val t3 = GestureMath.resolveCumulativeSeekTargetMs(20_000L, t2, dur, 10, usePendingAnchor = true)
        assertEquals(30_000L, t1)
        assertEquals(40_000L, t2)
        assertEquals(50_000L, t3)

        // Clamps safely at boundaries
        val end = GestureMath.resolveCumulativeSeekTargetMs(115_000L, 115_000L, dur, 10, usePendingAnchor = true)
        val start = GestureMath.resolveCumulativeSeekTargetMs(4_000L, 4_000L, dur, -10, usePendingAnchor = true)
        assertEquals(120_000L, end)
        assertEquals(0L, start)
    }

    @Test
    fun gestureClassifierRejectsAmbiguousDiagonalsAndSystemBarEdges() {
        val w = 1920f
        val h = 1080f
        val slop = 26f
        val edge = 105f // 40 dp @ 420 dpi

        // 35-degree ambiguous diagonal on right half (dx=250, dy=-175, ratio=1.43 < 1.65) -> NONE!
        assertEquals(
            Mode.NONE,
            GestureClassifier.classifyDrag(1350f, 600f, 250f, -175f, w, h, slop, edge, false, false, false),
        )
        // Top-edge 28 dp swipe down (y=74 < 105 edge exclusion) -> NONE!
        assertEquals(
            Mode.NONE,
            GestureClassifier.classifyDrag(300f, 74f, 0f, 300f, w, h, slop, edge, false, false, false),
        )
        // Bottom-edge 28 dp swipe up (y=1006 > 1080-105) -> NONE!
        assertEquals(
            Mode.NONE,
            GestureClassifier.classifyDrag(1600f, 1006f, 0f, -300f, w, h, slop, edge, false, false, false),
        )
        // Clean horizontal drag (ratio 10:1) -> SEEK
        assertEquals(
            Mode.SEEK,
            GestureClassifier.classifyDrag(960f, 540f, 200f, 20f, w, h, slop, edge, false, false, false),
        )
    }

    @Test
    fun themeSystemProvidesClassicWhiteLightBalancedGraphiteDarkAndOptionalPureBlackAmoled() {
        val light = b2Colors(light = true, paletteId = "b2")
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFFF6F7F9), light.bg)

        val dark = b2Colors(light = false, paletteId = "b2")
        assertEquals(Color(0xFF16181D), dark.bg)
        assertEquals(Color(0xFF20232A), dark.surface)
        assertTrue("Graphite dark bg must be meaningfully lighter than near-black", dark.bg.red >= 0.08f)

        val amoled = b2Colors(light = false, paletteId = "amoled")
        assertEquals(Color.Black, amoled.bg)
    }
}
