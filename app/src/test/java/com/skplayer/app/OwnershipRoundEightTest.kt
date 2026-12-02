package com.skplayer.app

import com.skplayer.app.playback.OwnerRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for audit R8-01.
 *
 * Defect: engine ownership was a counter attached only from `Activity.onStart`, which runs
 * before the player screen creates the engine. A holder created later was never attached, so
 * the service judged it unowned and could pause or release a player the activity was still
 * showing; and a second attach for the same activity inflated the count so last-owner cleanup
 * never fired.
 */
class OwnershipRoundEightTest {

    @Test
    fun attachingTheSameOwnerTwiceCountsOnce() {
        val registry = OwnerRegistry()
        val activity = Any()
        assertTrue(registry.attach(activity))
        assertFalse("second attach must be a no-op", registry.attach(activity))
        assertEquals(1, registry.size)
    }

    @Test
    fun detachingAnOwnerThatWasNeverAttachedChangesNothing() {
        val registry = OwnerRegistry()
        registry.attach(Any())
        assertFalse(registry.detach(Any()))
        assertEquals(1, registry.size)
    }

    @Test
    fun anEngineCreatedAfterOnStartStillGetsItsOwner() {
        // onStart ran against a null holder, then the player screen created one and claimed it.
        val registry = OwnerRegistry()
        assertEquals(0, registry.size)
        val screen = Any()
        registry.attach(screen)
        assertEquals(1, registry.size)
        assertTrue(registry.contains(screen))
    }

    @Test
    fun onlyTheExactInstanceIsDetached() {
        val registry = OwnerRegistry()
        val activity = Any()
        val screen = Any()
        registry.attach(activity)
        registry.attach(screen)
        assertEquals(2, registry.size)
        // A stale reference to another object must not remove a live owner.
        assertFalse(registry.detach(Any()))
        assertEquals(2, registry.size)
        assertTrue(registry.detach(screen))
        assertEquals(1, registry.size)
        assertTrue(registry.contains(activity))
    }

    @Test
    fun theLastOwnerIsReportedAsSuch() {
        val registry = OwnerRegistry()
        val activity = Any()
        registry.attach(activity)
        assertFalse(registry.isEmpty())
        registry.detach(activity)
        assertTrue("no owners left means the engine may be released", registry.isEmpty())
    }

    @Test
    fun releasingTheEngineDropsEveryOwner() {
        val registry = OwnerRegistry()
        registry.attach(Any())
        registry.attach(Any())
        registry.clear()
        assertEquals(0, registry.size)
    }
}
