package com.skplayer.app

import com.skplayer.app.ui.theme.Sizes
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.1 P3 / V03 — the resume rail card width.
 *
 * The rail shipped a fixed 164dp card. On the QA emulator (320dp wide) that is more than half the
 * window per card, so only ~1.5 cards were visible and the rail read as oversized and half empty;
 * on a 411dp phone the same fixed number left the same dead space. A single number cannot be right
 * on a 240dp watch-sized window and a 1024dp tablet, so the width is derived and these properties
 * are what "premium density" means concretely.
 */
class RailCardWidthTest {

    private val rails = listOf(240, 320, 360, 411, 480, 600, 800, 1024)

    @Test
    fun everyWindowShowsAtLeastTwoCards() {
        rails.forEach { width ->
            val visible = Sizes.railCardsVisible(width)
            assertTrue(
                "a ${width}dp window shows only $visible cards at " +
                    "${Sizes.railCardWidthDp(width)}dp each",
                visible >= 2.0f,
            )
        }
    }

    @Test
    fun typicalPhoneWindowsShowTheTargetNumberOfCards() {
        // 320dp (the QA emulator) and 360/411dp (common phones) are the windows V03 was reported on.
        listOf(320, 360, 411).forEach { width ->
            val visible = Sizes.railCardsVisible(width)
            assertTrue(
                "a ${width}dp window shows $visible cards, expected the ${Sizes.RAIL_VISIBLE_CARDS} " +
                    "target within 10%",
                visible >= Sizes.RAIL_VISIBLE_CARDS * 0.9f,
            )
        }
    }

    @Test
    fun widthStaysInsideTheFloorAndCeiling() {
        (200..1200).forEach { width ->
            val w = Sizes.railCardWidthDp(width)
            assertTrue("$width dp -> $w, below the ${Sizes.RAIL_MIN_CARD_DP} floor", w >= Sizes.RAIL_MIN_CARD_DP)
            assertTrue("$width dp -> $w, above the ${Sizes.RAIL_MAX_CARD_DP} ceiling", w <= Sizes.RAIL_MAX_CARD_DP)
        }
    }

    @Test
    fun widthNeverShrinksAsTheWindowGrows() {
        var previous = 0f
        (200..1200).forEach { width ->
            val w = Sizes.railCardWidthDp(width)
            assertTrue("width fell from $previous to $w at $width dp", w >= previous)
            previous = w
        }
    }

    @Test
    fun tinyAndHugeWindowsAreClampedNotExtrapolated() {
        assertTrue(
            "a 200dp window must fall back to the floor",
            Sizes.railCardWidthDp(200) == Sizes.RAIL_MIN_CARD_DP,
        )
        assertTrue(
            "a 1200dp window must stop at the ceiling",
            Sizes.railCardWidthDp(1200) == Sizes.RAIL_MAX_CARD_DP,
        )
    }

    @Test
    fun emulatorWindowIsSmallerThanTheOldFixedCard() {
        // The regression V03 named: 164dp cards on the 320dp emulator.
        val derived = Sizes.railCardWidthDp(320)
        assertTrue(
            "320dp still uses $derived, not smaller than the old fixed 164dp",
            derived < 164f,
        )
        assertTrue(
            "rail shows ${Sizes.railCardsVisible(320)} cards, no better than the 1.5 of 164dp",
            Sizes.railCardsVisible(320) > 1.6f,
        )
    }
}
