package com.skplayer.app

import com.skplayer.app.playback.OwnerRegistry
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaybackOwnershipPolicy.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for audit round 10 (ownership transitions).
 *
 * R10-01: the destroy path still had a `peek()` fallback, so a service that never claimed an
 * engine - or whose session construction failed - could act on "whatever engine exists right
 * now" and destroy a player owned by the activity. The service now claims the exact instance
 * while constructing the session and has no fallback at all.
 *
 * These tests walk the transition sequences in the order Android produces them.
 */
class OwnershipRoundTenTest {

    private val activity = Any()
    private val screen = Any()
    private val service = Any()

    private fun decide(registry: OwnerRegistry, serviceFlag: Boolean, playing: Boolean) =
        PlaybackOwnershipPolicy.decide(
            serviceActive = serviceFlag,
            activitiesAttached = registry.size,
            isPlaying = playing,
        )

    @Test
    fun screenClaimsAfterTheActivityEvenWhenTheEngineAppearsLater() {
        val registry = OwnerRegistry()
        registry.attach(activity)          // Activity.onStart, engine may not exist yet
        registry.attach(screen)            // player screen creates and claims the engine
        assertEquals(2, registry.size)
        assertEquals(Release.KEEP, decide(registry, serviceFlag = false, playing = false))
    }

    @Test
    fun leavingTheScreenKeepsTheEngineForTheActivity() {
        val registry = OwnerRegistry()
        registry.attach(activity)
        registry.attach(screen)
        assertTrue(registry.detach(screen))
        assertEquals(1, registry.size)
        assertEquals(Release.KEEP, decide(registry, serviceFlag = false, playing = true))
    }

    @Test
    fun theServiceClaimSurvivesTheActivityLeaving() {
        val registry = OwnerRegistry()
        registry.attach(activity)
        registry.attach(service)
        assertTrue(registry.detach(activity))
        assertEquals(1, registry.size)
        assertTrue(registry.contains(service))
        assertEquals(Release.KEEP, decide(registry, serviceFlag = true, playing = true))
    }

    @Test
    fun aServiceThatNeverClaimedMustNotActOnAnotherOwnersEngine() {
        // Construction failed before the claim: the registry has only the activity.
        val registry = OwnerRegistry()
        registry.attach(activity)
        assertFalse(registry.contains(service))
        assertEquals(Release.KEEP, decide(registry, serviceFlag = false, playing = false))
        assertEquals(1, registry.size)
    }

    @Test
    fun failedConstructionCleansUpOnlyItsOwnClaim() {
        val registry = OwnerRegistry()
        registry.attach(activity)
        registry.attach(service)           // claimed, then the session build threw
        assertTrue(registry.detach(service))
        assertEquals(1, registry.size)
        assertTrue("the activity's claim must survive", registry.contains(activity))
        assertEquals(Release.KEEP, decide(registry, serviceFlag = false, playing = false))
    }

    @Test
    fun theVeryLastOwnerReleases() {
        val registry = OwnerRegistry()
        registry.attach(activity)
        registry.detach(activity)
        assertEquals(0, registry.size)
        assertEquals(Release.RELEASE, decide(registry, serviceFlag = false, playing = false))
    }
}
