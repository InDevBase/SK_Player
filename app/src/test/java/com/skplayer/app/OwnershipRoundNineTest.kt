package com.skplayer.app

import com.skplayer.app.playback.OwnerRegistry
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaybackOwnershipPolicy.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for audit round 9 (service ownership).
 *
 * R9-01: the service flagged "active" on whatever `peek()` returned at `onCreate`. In the
 * normal start order the engine did not exist yet, so the flag was set on nothing and the
 * policy later saw an unowned engine while the service was actively serving it.
 * R9-02: the last owner paused and stopped there, leaking the engine, its equalizer and its
 * audio session.
 */
class OwnershipRoundNineTest {

    @Test
    fun aServiceOwnerCountsTowardsTheOwnershipDecision() {
        val registry = OwnerRegistry()
        val service = Any()
        registry.attach(service)
        assertEquals(1, registry.size)

        // While the service owns the engine, nothing may be released even with no activity.
        assertEquals(
            Release.KEEP,
            PlaybackOwnershipPolicy.decide(
                serviceActive = registry.contains(service),
                activitiesAttached = 0,
                isPlaying = false,
            ),
        )
    }

    @Test
    fun theServiceDropsItsOwnClaimAndNotAnotherOwners() {
        val registry = OwnerRegistry()
        val service = Any()
        val activity = Any()
        registry.attach(service)
        registry.attach(activity)

        assertTrue(registry.detach(service))
        assertFalse("detaching twice must not remove the activity", registry.detach(service))
        assertEquals(1, registry.size)
        assertTrue(registry.contains(activity))

        // The activity still owns the engine: it must survive the service dying.
        assertEquals(
            Release.KEEP,
            PlaybackOwnershipPolicy.decide(
                serviceActive = registry.contains(service),
                activitiesAttached = registry.size,
                isPlaying = false,
            ),
        )
    }

    @Test
    fun afterTheServiceLeavesTheLastOwnerMustPauseAndRelease() {
        val registry = OwnerRegistry()
        val service = Any()
        registry.attach(service)
        registry.detach(service)

        // Playing audio with nobody left: pause it *and* release it (round 9 semantics).
        assertEquals(
            Release.PAUSE,
            PlaybackOwnershipPolicy.decide(
                serviceActive = false,
                activitiesAttached = registry.size,
                isPlaying = true,
            ),
        )
        // Idle with nobody left: release outright.
        assertEquals(
            Release.RELEASE,
            PlaybackOwnershipPolicy.decide(
                serviceActive = false,
                activitiesAttached = registry.size,
                isPlaying = false,
            ),
        )
    }

    @Test
    fun bufferingCountsAsOwnedEvenWhenNotPlaying() {
        // A buffering player reports isPlaying=false. With an owner present it must be kept.
        assertEquals(
            Release.KEEP,
            PlaybackOwnershipPolicy.decide(serviceActive = true, activitiesAttached = 0, isPlaying = false),
        )
        assertEquals(
            Release.KEEP,
            PlaybackOwnershipPolicy.decide(serviceActive = false, activitiesAttached = 1, isPlaying = false),
        )
    }
}
