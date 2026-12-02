package com.skplayer.app

import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaybackOwnershipPolicy.Release
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for audit round 7 (R7-01).
 *
 * The defect: the service decided whether to release the engine from `isPlaying` alone, so a
 * **paused or buffering** player was destroyed while the activity was still displaying it —
 * the user returned to a black screen and a released player.
 */
class OwnershipRoundSevenTest {

    @Test
    fun anAttachedActivityAlwaysKeepsTheEngine() {
        // The exact regression: not playing, but the screen is still showing it.
        assertEquals(Release.KEEP, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = 1, isPlaying = false,
        ))
        assertEquals(Release.KEEP, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = 1, isPlaying = true,
        ))
        // Two activities (split screen / rotation overlap) must not decrement to release.
        assertEquals(Release.KEEP, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = 2, isPlaying = false,
        ))
    }

    @Test
    fun aLiveServiceKeepsTheEngineRegardlessOfPlaybackState() {
        assertEquals(Release.KEEP, PlaybackOwnershipPolicy.decide(
            serviceActive = true, activitiesAttached = 0, isPlaying = false,
        ))
        assertEquals(Release.KEEP, PlaybackOwnershipPolicy.decide(
            serviceActive = true, activitiesAttached = 0, isPlaying = true,
        ))
    }

    @Test
    fun theLastOwnerPausesAudioBeforeReleasingIt() {
        // No activity, no service, audio running: silence it, never leave orphan sound.
        assertEquals(Release.PAUSE, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = 0, isPlaying = true,
        ))
    }

    @Test
    fun theLastIdleOwnerReleases() {
        assertEquals(Release.RELEASE, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = 0, isPlaying = false,
        ))
    }

    @Test
    fun aNegativeAttachmentCountIsTreatedAsNobodyAttached() {
        // Defensive: a double detach must not resurrect ownership and leak the engine.
        assertEquals(Release.RELEASE, PlaybackOwnershipPolicy.decide(
            serviceActive = false, activitiesAttached = -1, isPlaying = false,
        ))
    }
}
