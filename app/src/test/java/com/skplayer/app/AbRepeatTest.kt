package com.skplayer.app

import com.skplayer.app.playback.AbRepeatController
import com.skplayer.app.playback.AbRepeatKeys
import com.skplayer.app.playback.AbRepeatPolicy
import com.skplayer.app.playback.AbRepeatState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A-B repeat (4.0 P4). `AbRepeatController` is the production class the player
 * drives from its position loop, so the integration behaviour — latch, bounds,
 * media scoping — is tested here rather than only the pure state.
 */
class AbRepeatTest {

    @Test
    fun aMarkAloneDoesNotStartLooping() {
        val onlyA = AbRepeatState().markA(10_000L)
        assertEquals(10_000L, onlyA.aMs)
        assertNull(onlyA.bMs)
        assertFalse(onlyA.isActive)
        assertEquals("Set B", onlyA.label())
        assertNull(onlyA.loopTarget(10_000L))
    }

    @Test
    fun twoMarksMakeAnActiveSegment() {
        val state = AbRepeatState().markA(10_000L).markB(40_000L)
        assertTrue(state.isActive)
        assertEquals("A-B looping", state.label())
        assertEquals(10_000L, state.aMs)
        assertEquals(40_000L, state.bMs)
    }

    @Test
    fun theLoopSeeksBackToAWhenBIsReached() {
        val state = AbRepeatState().markA(10_000L).markB(40_000L)
        assertEquals(10_000L, state.loopTarget(40_000L))
        assertEquals(10_000L, state.loopTarget(40_100L))
        assertNull("inside the segment, no seek", state.loopTarget(25_000L))
        assertNull("before A, no seek", state.loopTarget(5_000L))
    }

    @Test
    fun aSegmentShorterThanOneSecondIsRefused() {
        val state = AbRepeatState().markA(10_000L)
        assertSame("a mis-tap must not create a strobe", state, state.markB(10_400L))
        assertFalse(state.isActive)
    }

    @Test
    fun marksAreClampedToTheMediaDuration() {
        // Audit item 5: a tap past the end cannot create an unreachable segment.
        val clamped = AbRepeatState().markA(50_000L, durationMs = 40_000L)
        assertTrue(clamped.aMs!! <= 40_000L)
        val built = AbRepeatState().markA(10_000L).markB(90_000L, durationMs = 60_000L)
        assertEquals(60_000L - AbRepeatState.END_TOLERANCE_MS, built.bMs)
        // Zero/unknown duration means "no bound", not "clamp to zero".
        assertEquals(90_000L, AbRepeatState().markA(10_000L).markB(90_000L, 0L).bMs)
    }

    @Test
    fun aNewAMarkClearsAnyExistingB() {
        val state = AbRepeatState().markA(10_000L).markB(40_000L)
        val fresh = state.markA(50_000L)
        assertEquals(50_000L, fresh.aMs)
        assertNull(fresh.bMs)
        assertFalse(fresh.isActive)
    }

    @Test
    fun clearingRemovesTheSegment() {
        val cleared = AbRepeatState().markA(10_000L).markB(40_000L).clear()
        assertNull(cleared.aMs)
        assertNull(cleared.bMs)
        assertEquals("Set A", cleared.label())
    }

    @Test
    fun aBackwardsBSetsNothing() {
        val state = AbRepeatState().markA(40_000L)
        assertSame(state, state.markB(10_000L))
        assertFalse(state.isActive)
    }

    @Test
    fun negativePositionsAreClamped() {
        val state = AbRepeatState().markA(-500L).markB(5_000L)
        assertEquals(0L, state.aMs)
        assertTrue(state.isActive)
    }

    @Test
    fun segmentsRoundTripThroughTheirStorageForm() {
        val state = AbRepeatState().markA(1_500L).markB(9_500L)
        val encoded = AbRepeatKeys.encode(state)
        assertEquals("1500-9500", encoded)
        assertEquals(state, AbRepeatKeys.decode(encoded))
    }

    @Test
    fun malformedStoredSegmentsDecodeToNothingInsteadOfCrashing() {
        listOf(null, "", "junk", "1-", "-2", "a-b", "1000", "1-2-3").forEach { raw ->
            val decoded = AbRepeatKeys.decode(raw)
            assertNull("raw=$raw", decoded.aMs)
            assertFalse("raw=$raw", decoded.isActive)
        }
        assertNull(AbRepeatKeys.decode("1000-1100").aMs)
    }

    @Test
    fun theStorageKeyIsHashedAndPerMedia() {
        // Audit item 5: a stream URL or file path must never become a pref name.
        val key = AbRepeatKeys.forMedia("https://example.com/stream?token=abc")
        assertFalse(key.contains("example.com"))
        assertFalse(key.contains("token"))
        assertTrue(key.startsWith("ab_"))
        assertEquals("stable across runs", key, AbRepeatKeys.forMedia("https://example.com/stream?token=abc"))
        assertTrue(AbRepeatKeys.forMedia("a") != AbRepeatKeys.forMedia("b"))
    }

    // ---- controller: the code the player actually drives -----------------

    @Test
    fun theControllerCyclesAThenBThenClear() {
        val controller = AbRepeatController()
        assertEquals("Set A", controller.state().label())
        controller.cycle(10_000L, 600_000L)
        assertEquals("Set B", controller.state().label())
        controller.cycle(40_000L, 600_000L)
        assertTrue(controller.isActive)
        assertEquals("A-B looping", controller.state().label())
        controller.cycle(45_000L, 600_000L)
        assertFalse(controller.isActive)
        assertEquals("Set A", controller.state().label())
    }

    @Test
    fun aPendingSeekIsIssuedExactlyOncePerBoundary() {
        val controller = AbRepeatController()
        controller.cycle(10_000L, 600_000L)
        controller.cycle(40_000L, 600_000L)

        // Position reaches B: one seek is due.
        assertEquals(10_000L, controller.onPosition(40_000L))
        // The seek has not landed yet and more updates arrive at/after B: no repeat.
        assertNull(controller.onPosition(40_050L))
        assertNull(controller.onPosition(40_100L))
        // The seek lands inside the segment: the latch re-arms.
        assertNull(controller.onPosition(10_200L))
        // Playback reaches B again: exactly one new seek.
        assertEquals(10_000L, controller.onPosition(40_000L))
    }

    @Test
    fun restoringASegmentAndClearingResetsTheLatch() {
        val controller = AbRepeatController()
        controller.restore(AbRepeatState(aMs = 5_000L, bMs = 20_000L))
        assertTrue(controller.isActive)
        assertEquals(5_000L, controller.onPosition(20_000L))
        controller.clear()
        assertNull("clearing must not leave a pending seek behind", controller.onPosition(20_000L))
    }

    @Test
    fun aSegmentNeverLeaksToTheNextMediaBecauseTheScreenRestoresPerMedia() {
        val controller = AbRepeatController()
        controller.cycle(10_000L, 600_000L)
        controller.cycle(40_000L, 600_000L)
        controller.restore(AbRepeatKeys.decode(null))
        assertFalse(controller.isActive)
        assertNull(controller.onPosition(40_000L))
    }

    // ---- integration-review bounds: short, live, non-seekable ------------

    @Test
    fun loopingIsRefusedForLiveNonSeekableAndVeryShortMedia() {
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = true, isSeekable = true))
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = false, isSeekable = false))
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 0L, isLive = false, isSeekable = true))
        // A 1.1 s clip cannot hold a valid A->B pair plus the end tolerance.
        assertFalse(AbRepeatPolicy.canLoop(durationMs = 1_100L, isLive = false, isSeekable = true))
        assertTrue(AbRepeatPolicy.canLoop(durationMs = 1_200L, isLive = false, isSeekable = true))
        assertTrue(AbRepeatPolicy.canLoop(durationMs = 600_000L, isLive = false, isSeekable = true))
    }

    @Test
    fun anExtremelyShortClipNeverProducesASegment() {
        val state = AbRepeatState().markA(200L, durationMs = 900L)
        assertNull(state.aMs)
        assertFalse(state.isActive)
    }

    @Test
    fun theControllerRefusesToArmOnLiveOrNonSeekableMedia() {
        val controller = AbRepeatController()
        controller.onMediaReady(durationMs = 600_000L, isLive = true, isSeekable = true)
        assertFalse(controller.canLoop())
        controller.cycle(10_000L, 600_000L)
        assertFalse(controller.isActive)
        assertNull(controller.onPosition(10_000L))

        val seekable = AbRepeatController()
        seekable.onMediaReady(durationMs = 600_000L, isLive = false, isSeekable = false)
        assertFalse(seekable.canLoop())
        seekable.cycle(10_000L, 600_000L)
        assertFalse(seekable.isActive)
    }

    @Test
    fun aSegmentIsDroppedWhenTheNextMediaCannotLoop() {
        val controller = AbRepeatController()
        controller.onMediaReady(600_000L, isLive = false, isSeekable = true)
        controller.cycle(10_000L, 600_000L)
        controller.cycle(40_000L, 600_000L)
        assertTrue(controller.isActive)
        // Switching to a live stream must clear the loop, not carry it over.
        controller.onMediaReady(0L, isLive = true, isSeekable = false)
        assertFalse(controller.isActive)
        assertNull(controller.onPosition(40_000L))
    }
}
