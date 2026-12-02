package com.skplayer.app

import com.skplayer.app.playback.AbRepeatKeys
import com.skplayer.app.playback.AbRepeatState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A-B repeat (4.0 P4, first slice). The loop decision is production code that the
 * player will call on every position update, so it is tested directly.
 */
class AbRepeatTest {

    @Test
    fun aMarkAloneDoesNotStartLooping() {
        val onlyA = AbRepeatState().markA(10_000L)
        assertEquals(10_000L, onlyA.aMs)
        assertNull(onlyA.bMs)
        assertTrue(!onlyA.isActive)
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
        // Overshoot tolerance: a position just past B still loops.
        assertEquals(10_000L, state.loopTarget(40_100L))
        assertNull("inside the segment, no seek", state.loopTarget(25_000L))
        assertNull("before A, no seek", state.loopTarget(5_000L))
    }

    @Test
    fun aSegmentShorterThanOneSecondIsRefused() {
        val state = AbRepeatState().markA(10_000L)
        assertSame("a mis-tap must not create a strobe", state, state.markB(10_400L))
        assertTrue(!state.isActive)
    }

    @Test
    fun aNewAMarkClearsAnyExistingB() {
        val state = AbRepeatState().markA(10_000L).markB(40_000L)
        val fresh = state.markA(50_000L)
        assertEquals(50_000L, fresh.aMs)
        assertNull(fresh.bMs)
        assertTrue(!fresh.isActive)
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
        assertTrue(!state.isActive)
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
            assertTrue("raw=$raw", !decoded.isActive)
        }
        // A stored segment that is too short is also discarded.
        assertNull(AbRepeatKeys.decode("1000-1100").aMs)
    }

    @Test
    fun theStorageKeyIsPerMediaSoALoopCannotLeakToTheNextVideo() {
        assertEquals("ab:content://video/1", AbRepeatKeys.forMedia("content://video/1"))
        assertTrue(AbRepeatKeys.forMedia("a") != AbRepeatKeys.forMedia("b"))
    }
}
