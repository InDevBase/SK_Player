package com.skplayer.app

import com.skplayer.app.ui.TransportLayout
import com.skplayer.app.ui.TransportSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the transport deck: single Play/Pause (BUG01), fitting
 * the smallest screens (BUG02), 48dp targets (BUG08) and the width actually
 * available to the row (R09).
 */
class TransportPlanTest {

    private fun compact() = TransportLayout.plan(
        availableWidthDp = 320,
        hasPrev = true,
        hasNext = true,
    )

    @Test
    fun deckFitsASmallScreenAfterPagePadding() {
        for (screen in listOf(320, 360, 480, 640, 1080)) {
            for (hasPrev in listOf(false, true)) {
                for (hasNext in listOf(false, true)) {
                    val plan = TransportLayout.planForScreen(screen, hasPrev, hasNext)
                    assertTrue(
                        "screen=$screen required=${plan.contentWidthDp}",
                        plan.fits(TransportLayout.availableForScreen(screen)),
                    )
                }
            }
        }
    }

    @Test
    fun splitScreenWidthsStillFit() {
        // R09: a 260dp window leaves 248dp for the row; a 200dp window leaves 188dp.
        for (screen in listOf(240, 260, 280, 300, 320)) {
            val available = TransportLayout.availableForScreen(screen)
            val plan = TransportLayout.plan(available, hasPrev = true, hasNext = true)
            assertTrue(
                "screen=$screen available=$available required=${plan.contentWidthDp}",
                plan.fits(available),
            )
        }
    }

    @Test
    fun everyInteractiveTargetIsAtLeast48Dp() {
        for (available in listOf(100, 188, 260, 320, 468, 800, 1080)) {
            for (hasPrev in listOf(false, true)) {
                for (hasNext in listOf(false, true)) {
                    val plan = TransportLayout.plan(available, hasPrev, hasNext)
                    assertTrue(plan.allTargetsLargeEnough)
                    assertTrue("play=${plan.playSizeDp}", plan.playSizeDp >= 48)
                    assertTrue("target=${plan.targetDp}", plan.targetDp >= 48)
                }
            }
        }
    }

    @Test
    fun compactDeckMovesSecondaryControlsIntoTheOverflow() {
        val plan = compact()
        assertEquals(
            listOf(
                TransportSlot.LOCK,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.MORE,
            ),
            plan.slots,
        )
        assertFalse(plan.slots.contains(TransportSlot.PIP))
        assertFalse(plan.slots.contains(TransportSlot.ASPECT))
    }

    @Test
    fun narrowSplitScreenKeepsPlayAndOverflowOnly() {
        val plan = TransportLayout.plan(180, hasPrev = true, hasNext = true)
        assertEquals(listOf(TransportSlot.PLAY, TransportSlot.MORE), plan.slots)
        assertTrue(plan.fits(180))
    }

    @Test
    fun wideDeckKeepsEveryControl() {
        val plan = TransportLayout.plan(500, hasPrev = true, hasNext = true)
        assertTrue(plan.slots.contains(TransportSlot.PIP))
        assertTrue(plan.slots.contains(TransportSlot.ASPECT))
        assertTrue(plan.slots.contains(TransportSlot.PREV))
        assertTrue(plan.slots.contains(TransportSlot.NEXT))
        assertTrue(plan.fits(500))
    }

    @Test
    fun thereIsExactlyOnePlayControlInEveryDeck() {
        for (available in listOf(120, 188, 260, 320, 456, 600, 1200)) {
            for (hasPrev in listOf(false, true)) {
                for (hasNext in listOf(false, true)) {
                    val plays = TransportLayout.plan(available, hasPrev, hasNext)
                        .slots.count { it == TransportSlot.PLAY }
                    assertEquals("available=$available", 1, plays)
                }
            }
        }
    }

    @Test
    fun absentQueueNeighboursAreNotRenderedOnWideScreens() {
        val plan = TransportLayout.plan(700, hasPrev = false, hasNext = false)
        assertFalse(plan.slots.contains(TransportSlot.PREV))
        assertFalse(plan.slots.contains(TransportSlot.NEXT))
    }
}
