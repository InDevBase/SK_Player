package com.skplayer.app

import com.skplayer.app.ui.ChromePlan
import com.skplayer.app.ui.RailSlot
import com.skplayer.app.ui.TransportLayout
import com.skplayer.app.ui.TransportSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the player chrome: one Play/Pause (BUG01), fitting the
 * smallest windows (BUG02), 48dp targets (BUG08), the width actually available
 * (R09) and the MX-familiar arrangement requested from device feedback (P2).
 */
class TransportPlanTest {

    private fun plan(available: Int, hasPrev: Boolean = true, hasNext: Boolean = true) =
        TransportLayout.plan(available, hasPrev, hasNext)

    @Test
    fun deckFitsASmallScreenAfterPagePadding() {
        for (screen in listOf(320, 360, 480, 640, 1080)) {
            for (hasPrev in listOf(false, true)) {
                for (hasNext in listOf(false, true)) {
                    val deck = TransportLayout.planForScreen(screen, hasPrev, hasNext)
                    assertTrue(
                        "screen=$screen required=${deck.contentWidthDp}",
                        deck.fits(TransportLayout.availableForScreen(screen)),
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
            val deck = plan(available)
            assertTrue(
                "screen=$screen available=$available required=${deck.contentWidthDp}",
                deck.fits(available),
            )
        }
    }

    @Test
    fun everyInteractiveTargetIsAtLeast48Dp() {
        for (available in listOf(100, 188, 260, 320, 468, 800, 1080)) {
            val deck = plan(available)
            assertTrue(deck.allTargetsLargeEnough)
            assertTrue("play=${deck.playSizeDp}", deck.playSizeDp >= 48)
            assertTrue("target=${deck.targetDp}", deck.targetDp >= 48)
        }
    }

    @Test
    fun phoneDeckIsTheFamiliarFiveControlRow() {
        val deck = plan(320)
        assertEquals(
            listOf(
                TransportSlot.PREV,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.NEXT,
            ),
            deck.slots,
        )
        assertTrue(deck.transportOrderCorrect)
        // Lock, aspect and PiP moved out of the transport row.
        assertFalse(deck.slots.map { it.name }.contains("LOCK"))
        assertFalse(deck.slots.map { it.name }.contains("ASPECT"))
    }

    @Test
    fun theSmallestSupportedWidthStillFitsTheFiveControlRow() {
        // 272 is the documented threshold: 4 x 48 + 64 + 4 gaps of 4 = 272.
        val deck = plan(272)
        assertEquals(5, deck.slots.size)
        assertEquals(272, deck.contentWidthDp)
        assertTrue(deck.fits(272))
    }

    @Test
    fun wideScreensGetLargerControls() {
        val wide = plan(600)
        assertEquals(TransportLayout.LARGE_TARGET_DP, wide.targetDp)
        assertEquals(TransportLayout.LARGE_PLAY_SIZE_DP, wide.playSizeDp)
        assertTrue(wide.fits(600))
        assertTrue(wide.targetDp > plan(320).targetDp)
    }

    @Test
    fun narrowSplitScreenKeepsPlayAndOverflowOnly() {
        val deck = plan(180)
        assertEquals(listOf(TransportSlot.PLAY, TransportSlot.MORE), deck.slots)
        assertTrue(deck.fits(180))
        assertTrue(deck.transportOrderCorrect)
    }

    @Test
    fun thereIsExactlyOnePlayControlInEveryDeck() {
        for (available in listOf(120, 188, 260, 320, 456, 600, 1200)) {
            assertEquals("available=$available", 1, plan(available).playSlotCount)
        }
    }

    @Test
    fun queueNeighboursAreAlwaysLaidOutAndOnlyTheirAvailabilityChanges() {
        // A stable five-control row is what makes the layout familiar; an empty
        // queue greys the buttons out instead of moving everything sideways.
        assertEquals(plan(700, true, true).slots, plan(700, false, false).slots)
        assertTrue(plan(700, false, false).slots.contains(TransportSlot.PREV))
        assertTrue(plan(700, false, false).slots.contains(TransportSlot.NEXT))
    }

    // ---- side rails (P2) -------------------------------------------------

    @Test
    fun portraitPhoneGetsLockOnTheLeftAndDisplayOnTheRight() {
        val chrome: ChromePlan = TransportLayout.planChrome(
            availableWidthDp = 348,   // 360dp phone minus page padding
            availableHeightDp = 640,
            hasPrev = true,
            hasNext = true,
        )
        assertTrue(chrome.railsVisible)
        assertEquals(listOf(RailSlot.LOCK), chrome.leftRail)
        assertEquals(
            listOf(RailSlot.ASPECT, RailSlot.ORIENTATION, RailSlot.FULLSCREEN),
            chrome.rightRail,
        )
    }

    @Test
    fun landscapePhoneKeepsBothRails() {
        val chrome = TransportLayout.planChrome(788, 348, hasPrev = true, hasNext = true)
        assertTrue(chrome.railsVisible)
        assertEquals(listOf(RailSlot.LOCK), chrome.leftRail)
        assertEquals(3, chrome.rightRail.size)
        assertTrue(chrome.transport.fits(788))
    }

    @Test
    fun aVeryShortWindowDropsTheRailsInsteadOfClipping() {
        val chrome = TransportLayout.planChrome(300, 180, hasPrev = true, hasNext = true)
        assertFalse(chrome.railsVisible)
        assertTrue(chrome.leftRail.isEmpty())
        assertTrue(chrome.rightRail.isEmpty())
        // The transport row is still complete and usable.
        assertEquals(5, chrome.transport.slots.size)
    }

    @Test
    fun aNarrowWindowDropsTheRailsEvenWhenTall() {
        val chrome = TransportLayout.planChrome(200, 800, hasPrev = true, hasNext = true)
        assertFalse(chrome.railsVisible)
    }
}
