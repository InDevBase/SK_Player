package com.skplayer.app

import com.skplayer.app.ui.GestureMode
import com.skplayer.app.ui.LevelGate
import com.skplayer.app.ui.GesturePolicy
import com.skplayer.app.ui.OrientationMode
import com.skplayer.app.ui.TapZone
import com.skplayer.app.ui.PlayerMath
import com.skplayer.app.ui.resolveOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gesture and seek maths (P4-065, P4-066).
 *
 * These policies used to live inside the Compose gesture handler, where the
 * only way to observe them was a manual device test.
 */
class PlayerMathTest {

    @Test
    fun horizontalSeekIsBoundedByTheWindowNotTheDuration() {
        val shortClip = PlayerMath.horizontalSeekTarget(
            basePositionMs = 10_000L,
            durationMs = 60_000L,
            dragFraction = 1f,
        )
        val longMovie = PlayerMath.horizontalSeekTarget(
            basePositionMs = 10_000L,
            durationMs = 3 * 60 * 60 * 1000L,
            dragFraction = 1f,
        )
        // A 1-minute clip cannot move 90 s, so it clamps at the end.
        assertEquals(60_000L, shortClip)
        // A 3-hour movie moves exactly one window, never the whole film.
        assertEquals(10_000L + PlayerMath.SEEK_WINDOW_MS, longMovie)
    }

    @Test
    fun halfSwipeOnDifferentDurationsMovesTheSameAmountWhenItFits() {
        val half = 0.5f
        val a = PlayerMath.horizontalSeekTarget(30_000L, 10 * 60_000L, half)
        val b = PlayerMath.horizontalSeekTarget(30_000L, 60 * 60_000L, half)
        assertEquals(30_000L + PlayerMath.SEEK_WINDOW_MS / 2, a)
        assertEquals(30_000L + PlayerMath.SEEK_WINDOW_MS / 2, b)
    }

    @Test
    fun seekNeverLeavesTheValidRange() {
        assertEquals(0L, PlayerMath.horizontalSeekTarget(1_000L, 60_000L, -1f))
        assertEquals(60_000L, PlayerMath.horizontalSeekTarget(59_000L, 60_000L, 1f))
        assertEquals(0L, PlayerMath.horizontalSeekTarget(0L, 0L, 1f))
        assertEquals(0L, PlayerMath.horizontalSeekTarget(-50L, 60_000L, 0f))
    }

    @Test
    fun dragFractionIsClampedToTheGestureBounds() {
        assertEquals(
            PlayerMath.horizontalSeekTarget(10_000L, 600_000L, 1f),
            PlayerMath.horizontalSeekTarget(10_000L, 600_000L, 9f),
        )
    }

    @Test
    fun brightnessAndVolumeStayInRange() {
        assertEquals(1f, PlayerMath.brightness(0.9f, -1f), 0.0001f)
        assertEquals(PlayerMath.MIN_BRIGHTNESS, PlayerMath.brightness(0.2f, 1f), 0.0001f)
        assertEquals(0f, PlayerMath.volume(0.1f, 1f), 0.0001f)
        assertEquals(1f, PlayerMath.volume(0.9f, -1f), 0.0001f)
    }

    @Test
    fun zoomIsClampedAndPanFollowsTheZoomLevel() {
        assertEquals(PlayerMath.MAX_ZOOM, PlayerMath.zoom(3f, 4f), 0.0001f)
        assertEquals(1f, PlayerMath.zoom(1f, 0.2f), 0.0001f)
        assertEquals(0f, PlayerMath.panLimit(1000f, 1f), 0.0001f)
        assertEquals(1000f, PlayerMath.panLimit(1000f, 3f), 0.0001f)
        assertEquals(500f, PlayerMath.clampPan(2000f, 1000f, 2f), 0.0001f)
    }

    @Test
    fun sleepRemainingCountsDownAndStopsAtZero() {
        assertEquals(0L, PlayerMath.sleepRemainingMs(0L, 15, 1_000L))
        assertEquals(0L, PlayerMath.sleepRemainingMs(1_000L, 0, 2_000L))
        assertEquals(60_000L, PlayerMath.sleepRemainingMs(1_000L, 1, 1_000L))
        assertEquals(30_000L, PlayerMath.sleepRemainingMs(10_000L, 1, 40_000L))
        assertEquals(0L, PlayerMath.sleepRemainingMs(10_000L, 1, 999_999L))
    }

    @Test
    fun portraitVideosAreNotForcedIntoLandscape() {
        assertFalse(PlayerMath.prefersLandscape(1080, 1920))
        assertTrue(PlayerMath.prefersLandscape(1920, 1080))
        assertTrue(PlayerMath.prefersLandscape(0, 0))
        assertEquals(OrientationMode.PORTRAIT, resolveOrientation(OrientationMode.AUTO, 720, 1280))
        assertEquals(OrientationMode.LANDSCAPE, resolveOrientation(OrientationMode.AUTO, 1280, 720))
        assertEquals(OrientationMode.LANDSCAPE, resolveOrientation(OrientationMode.LANDSCAPE, 720, 1280))
    }

    @Test
    fun orientationControlCyclesThroughAllThreeModes() {
        assertEquals(OrientationMode.LANDSCAPE, OrientationMode.AUTO.next())
        assertEquals(OrientationMode.PORTRAIT, OrientationMode.LANDSCAPE.next())
        assertEquals(OrientationMode.AUTO, OrientationMode.PORTRAIT.next())
    }

    @Test
    fun dragDirectionDecidesTheGesture() {
        assertEquals(GestureMode.SEEK, GesturePolicy.classify(80f, 10f, 500f, 1000f))
        assertEquals(GestureMode.BRIGHTNESS, GesturePolicy.classify(5f, 90f, 100f, 1000f))
        assertEquals(GestureMode.VOLUME, GesturePolicy.classify(5f, 90f, 900f, 1000f))
        // P1-019: vertical drags in the middle never touch the playback speed.
        assertEquals(GestureMode.INERT, GesturePolicy.classify(5f, 90f, 500f, 1000f))
        assertEquals(GestureMode.NONE, GesturePolicy.classify(0f, 0f, 0f, 0f))
    }

    @Test
    fun horizontalDragWinsOverASlightlyLargerVerticalStart() {
        assertEquals(GestureMode.SEEK, GesturePolicy.classify(-40f, -10f, 10f, 800f))
    }

    @Test
    fun tapsAreSeparatedFromDragsByTheTouchSlop() {
        assertTrue(GesturePolicy.isTap(3f, 4f, 8f))
        assertFalse(GesturePolicy.isTap(20f, 0f, 8f))
    }

    // BUG03
    @Test
    fun longPressReleaseIsNeverATapCandidate() {
        assertTrue(GesturePolicy.isTapCandidate(dragMode = 0, longPress = false))
        assertFalse(GesturePolicy.isTapCandidate(dragMode = 0, longPress = true))
        assertFalse(GesturePolicy.isTapCandidate(dragMode = 1, longPress = false))
        assertFalse(GesturePolicy.isTapCandidate(dragMode = 4, longPress = true))
    }

    // BUG04
    @Test
    fun doubleTapInTheSameZoneIsAccepted() {
        assertEquals(
            TapZone.LEFT,
            GesturePolicy.doubleTapZone(
                firstX = 100f, firstY = 400f, firstAtMs = 1_000L,
                secondX = 120f, secondY = 420f, secondAtMs = 1_180L,
                width = 900f, doubleTapSlop = 120f,
            ),
        )
        assertEquals(
            TapZone.CENTRE,
            GesturePolicy.doubleTapZone(450f, 300f, 1L, 460f, 310f, 200L, 900f, 120f),
        )
        assertEquals(
            TapZone.RIGHT,
            GesturePolicy.doubleTapZone(800f, 500f, 5_000L, 810f, 505f, 5_150L, 900f, 120f),
        )
    }

    @Test
    fun doubleTapAcrossDifferentZonesIsTwoSingleTaps() {
        // BUG04: left then right must not seek backwards.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 1_000L, 800f, 400f, 1_150L, 900f, 400f)
        )
        // left then centre
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 1_000L, 450f, 400f, 1_150L, 900f, 400f)
        )
    }

    @Test
    fun doubleTapRejectsFarApartPositionsAndExpiredWindows() {
        // Same zone, but the taps are 150px apart.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 1_000L, 250f, 400f, 1_150L, 900f, 100f)
        )
        // Same zone and position, but outside the double-tap window.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 1_000L, 110f, 400f, 1_900L, 900f, 120f)
        )
        // No pending first tap.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 0L, 110f, 400f, 200L, 900f, 120f)
        )
        // Zero-width surface never classifies.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 400f, 1_000L, 110f, 400f, 1_100L, 0f, 120f)
        )
    }

    // R06: vertical separation matters even inside the same horizontal third.
    @Test
    fun doubleTapRejectsAVerticalJumpInsideTheSameZone() {
        // Left third, x within 10px, but 400px apart vertically.
        assertNull(
            GesturePolicy.doubleTapZone(100f, 100f, 1_000L, 110f, 500f, 1_150L, 900f, 120f)
        )
        // The same two taps with the y distance inside the slop are accepted.
        assertEquals(
            TapZone.LEFT,
            GesturePolicy.doubleTapZone(100f, 100f, 1_000L, 110f, 160f, 1_150L, 900f, 120f),
        )
    }

    // ---- release gate: non-finite gesture input --------------------------

    @Test
    fun nonFiniteGestureFractionsNeverReachTheSystem() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { bad ->
            val bright = PlayerMath.brightness(0.5f, bad)
            assertTrue("brightness must stay finite", bright.isFinite())
            assertTrue(bright in PlayerMath.MIN_BRIGHTNESS..1f)
            val vol = PlayerMath.volume(0.5f, bad)
            assertTrue(vol.isFinite())
            assertTrue(vol in 0f..1f)
            val zoomed = PlayerMath.zoom(1f, bad)
            assertTrue(zoomed.isFinite())
            assertTrue(zoomed in 1f..PlayerMath.MAX_ZOOM)
            assertTrue(PlayerMath.clampPan(bad, 100f, 2f).isFinite())
            assertEquals(
                "a non-finite drag must not move the timeline",
                10_000L,
                PlayerMath.horizontalSeekTarget(10_000L, 600_000L, bad),
            )
        }
        assertTrue(PlayerMath.panLimit(Float.NaN, 2f).isFinite())
        assertTrue(PlayerMath.panLimit(100f, Float.NaN).isFinite())
    }

    @Test
    fun zeroSizedSurfaceProducesNoPanAndNoBrightnessJump() {
        assertEquals(0f, PlayerMath.panLimit(0f, 1f), 0f)
        assertEquals(0f, PlayerMath.clampPan(50f, 0f, 1f), 0f)
        assertEquals(1f, PlayerMath.brightness(1f, 0f), 0f)
    }

    // ---- device feedback: gesture calls must be coalesced ------------------

    @Test
    fun brightnessIsWrittenOnlyWhenThePanelValueReallyChanges() {
        val applied = 0.5f
        // Jitter smaller than one panel step (1/255) must not touch the window.
        assertFalse(LevelGate.shouldApplyBrightness(applied, applied + 0.0005f))
        assertFalse(LevelGate.shouldApplyBrightness(applied, applied - 0.0005f))
        // A real step does.
        assertTrue(LevelGate.shouldApplyBrightness(applied, applied + 0.01f))
        // The first movement always applies.
        assertTrue(LevelGate.shouldApplyBrightness(LevelGate.NOT_APPLIED, applied))
        // Clamped values compare on the clamped value, not the raw one.
        assertFalse(LevelGate.shouldApplyBrightness(1f, 1.4f))
        assertFalse(LevelGate.shouldApplyBrightness(PlayerMath.MIN_BRIGHTNESS, 0f))
    }

    @Test
    fun nonFiniteBrightnessIsNeverApplied() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { bad ->
            assertFalse(LevelGate.shouldApplyBrightness(0.5f, bad))
        }
    }

    @Test
    fun volumeStepsAreQuantisedSoRepeatedMovesDoNotRefireTheStream() {
        assertEquals(0, LevelGate.volumeIndex(0f, 15))
        assertEquals(8, LevelGate.volumeIndex(0.5f, 15))
        assertEquals(15, LevelGate.volumeIndex(1f, 15))
        assertEquals(15, LevelGate.volumeIndex(4f, 15))
        assertEquals(0, LevelGate.volumeIndex(-3f, 15))
        assertEquals(-1, LevelGate.volumeIndex(0.5f, 0))
        assertEquals(-1, LevelGate.volumeIndex(Float.NaN, 15))

        // Two fractions inside the same step map to one call.
        val a = LevelGate.volumeIndex(0.410f, 15)
        val b = LevelGate.volumeIndex(0.415f, 15)
        assertEquals(a, b)
        assertFalse(LevelGate.shouldApplyVolume(a, b))
        assertTrue(LevelGate.shouldApplyVolume(a, LevelGate.volumeIndex(0.5f, 15)))
        assertFalse(LevelGate.shouldApplyVolume(3, -1))
    }

    @Test
    fun theHudOnlyRepaintsOnAVisiblePercentChange() {
        assertEquals(50, LevelGate.displayPercent(0.5f))
        assertEquals(100, LevelGate.displayPercent(1f))
        assertEquals(0, LevelGate.displayPercent(Float.NaN))
        assertFalse(LevelGate.shouldUpdateHud(50, LevelGate.displayPercent(0.5001f)))
        assertTrue(LevelGate.shouldUpdateHud(50, LevelGate.displayPercent(0.52f)))
    }
}
