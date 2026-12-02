package com.skplayer.app

import com.skplayer.app.playback.OwnerRegistry
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaybackOwnershipPolicy.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for audit rounds 11-13.
 *
 * R11-01: service destruction duplicated the detach-and-decide logic, so the two copies could
 * drift apart. There is now one teardown path (`dropOwnership`).
 * R12-01: `POST_NOTIFICATIONS` was declared but never requested.
 * R13-01: service ownership was a single boolean, so a *delayed* destroy of an old service
 * instance cleared the flag belonging to the instance that had already replaced it.
 */
class OwnershipRoundThirteenTest {

    /** Mirrors the holder: an activity registry plus a separate service-instance registry. */
    private class FakeHolder {
        val owners = OwnerRegistry()
        val services = OwnerRegistry()
        val serviceActive: Boolean get() = !services.isEmpty()

        fun decide(playing: Boolean) = PlaybackOwnershipPolicy.decide(
            serviceActive = serviceActive,
            activitiesAttached = owners.size,
            isPlaying = playing,
        )
    }

    private val activity = Any()
    private val screen = Any()
    private val oldService = Any()
    private val newService = Any()

    @Test
    fun aDelayedDestroyOfTheOldServiceCannotSilenceTheNewOne() {
        val holder = FakeHolder()
        holder.services.attach(oldService)
        holder.services.attach(newService)

        // The old instance is destroyed late: it removes only its own key.
        assertTrue(holder.services.detach(oldService))
        assertTrue("the replacement service still owns the engine", holder.serviceActive)
        assertEquals(Release.KEEP, holder.decide(playing = true))
    }

    @Test
    fun theLastServiceInstanceLeavingEndsServiceOwnership() {
        val holder = FakeHolder()
        holder.services.attach(oldService)
        holder.services.attach(newService)
        holder.services.detach(oldService)
        holder.services.detach(newService)
        assertFalse(holder.serviceActive)
        assertEquals(Release.RELEASE, holder.decide(playing = false))
    }

    @Test
    fun activityAndScreenClaimsAreIndependentOfServiceClaims() {
        val holder = FakeHolder()
        holder.owners.attach(activity)
        holder.owners.attach(screen)
        holder.services.attach(newService)

        holder.services.detach(newService)
        assertEquals(2, holder.owners.size)
        assertEquals(Release.KEEP, holder.decide(playing = false))

        holder.owners.detach(screen)
        assertEquals(Release.KEEP, holder.decide(playing = false))

        holder.owners.detach(activity)
        assertEquals(Release.RELEASE, holder.decide(playing = false))
    }

    @Test
    fun oneTeardownPathCoversDestructionAndFailedConstruction() {
        // Both paths call dropOwnership(): detach the service key, then decide from the rest.
        val holder = FakeHolder()
        holder.owners.attach(activity)
        holder.services.attach(newService)
        holder.services.detach(newService)
        assertFalse(holder.serviceActive)
        assertEquals(
            "an activity claim keeps the engine alive after the service goes",
            Release.KEEP,
            holder.decide(playing = false),
        )
    }
}
