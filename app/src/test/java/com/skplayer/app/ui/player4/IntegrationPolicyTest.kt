package com.skplayer.app.ui.player4

import com.skplayer.app.ui.player4.Player4Prefs.Companion.END_GUARD_MS
import com.skplayer.app.ui.player4.Player4Prefs.Companion.RESUME_MIN_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the integration round (audit G1-01…G1-09 and the new resume/history feature).
 *
 * These cover the rules that decide behaviour; the device harness covers the taps. Anything that
 * needs real audio output or a second finger is marked as hardware-only in
 * `docs/4.2/FINAL_VERIFICATION_REPORT.md` instead of being asserted here.
 */
class IntegrationPolicyTest {

    // ---- PiP (G1-01: entry must read live state, never a captured flag) -----------------

    @Test
    fun pipNeedsPlayerPlayingAndUnlocked() {
        assertTrue(PipPolicy.shouldEnter(inPlayer = true, isPlaying = true, locked = false))
        assertFalse(PipPolicy.shouldEnter(inPlayer = false, isPlaying = true, locked = false))
        assertFalse(PipPolicy.shouldEnter(inPlayer = true, isPlaying = false, locked = false))
        assertFalse(PipPolicy.shouldEnter(inPlayer = true, isPlaying = true, locked = true))
    }

    @Test
    fun pipRequiresApi26() {
        assertFalse(PipPolicy.canEnterPip(25))
        assertTrue(PipPolicy.canEnterPip(26))
        assertTrue(PipPolicy.canEnterPip(34))
    }

    @Test
    fun chromeHidesInPipAndWhenLocked() {
        assertTrue(PipPolicy.chromeVisible(true, locked = false, inPip = false))
        assertFalse(PipPolicy.chromeVisible(true, locked = false, inPip = true))
        assertFalse(PipPolicy.chromeVisible(true, locked = true, inPip = false))
        assertFalse(PipPolicy.chromeVisible(false, locked = false, inPip = false))
    }

    // ---- resume / history ---------------------------------------------------------------

    @Test
    fun resumeNeedsAPositionPastTheMinimum() {
        assertFalse(Player4Prefs.shouldResume(RESUME_MIN_MS - 1, 60_000, enabled = true))
        assertTrue(Player4Prefs.shouldResume(RESUME_MIN_MS, 60_000, enabled = true))
    }

    @Test
    fun finishedClipsStartOverInsteadOfReplayingTheEnd() {
        val dur = 45_000L
        assertFalse(Player4Prefs.shouldResume(dur - END_GUARD_MS + 1, dur, enabled = true))
        assertFalse(Player4Prefs.shouldResume(dur, dur, enabled = true))
        assertTrue(Player4Prefs.shouldResume(20_000, dur, enabled = true))
    }

    @Test
    fun resumeCanBeTurnedOff() {
        assertFalse(Player4Prefs.shouldResume(20_000, 45_000, enabled = false))
    }

    @Test
    fun unknownDurationStillResumes() {
        assertTrue(Player4Prefs.shouldResume(12_000, 0, enabled = true))
    }

    // ---- gesture zones -------------------------------------------------------------------

    @Test
    fun doubleTapZonesSplitTheSurfaceInThirds() {
        val w = 1920f
        assertEquals(Zone.LEFT, GestureZone.zoneFor(100f, w))
        assertEquals(Zone.LEFT, GestureZone.zoneFor(639f, w))
        assertEquals(Zone.CENTRE, GestureZone.zoneFor(960f, w))
        assertEquals(Zone.RIGHT, GestureZone.zoneFor(1281f, w))
        assertEquals(Zone.RIGHT, GestureZone.zoneFor(1900f, w))
    }

    @Test
    fun zeroWidthFallsBackToCentre() {
        assertEquals(Zone.CENTRE, GestureZone.zoneFor(10f, 0f))
    }

    // ---- sound boost (the audible check is hardware-only) --------------------------------

    @Test
    fun boostIsCappedAndWarnsBeforeClipping() {
        assertEquals(6f, SuperBoost.clampDb(11f), 0.001f)
        assertEquals(0f, SuperBoost.clampDb(-2f), 0.001f)
        assertFalse(SuperBoost.clippingRisk(3f))
        assertTrue(SuperBoost.clippingRisk(4f))
    }
}
