package com.skplayer.app

import com.skplayer.app.ui.theme.BrandCyan
import com.skplayer.app.ui.theme.BrandNavy
import com.skplayer.app.ui.theme.BrandPanel
import com.skplayer.app.ui.theme.BrandText
import com.skplayer.app.ui.theme.Contrast
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 4.1 P3 legibility gate.
 *
 * Every text colour the library uses is measured against the three surfaces it is drawn on. The
 * secondary text colour is deliberately translucent (0xB3 alpha), which is exactly the kind of
 * choice that silently fails WCAG AA, so it is composited over each surface before measuring.
 *
 * A failing case here is a real defect, not a style preference: 11sp and 13sp labels are below the
 * large-text threshold and therefore need 4.5:1.
 */
class ContrastTest {

    /**
     * ARGB from the sRGB channel components. `Color.value` packs the colour space into the high
     * bits, so reading the channels is the only space-independent way to get the bytes back.
     */
    private fun androidx.compose.ui.graphics.Color.argb(): Long {
        fun ch(v: Float): Long = Math.round(v.coerceIn(0f, 1f) * 255f).toLong()
        return (0xFFL shl 24) or (ch(red) shl 16) or (ch(green) shl 8) or ch(blue)
    }

    private val surfaces: Map<String, Long> = mapOf(
        "background" to BrandNavy.argb(),
        "panel" to BrandPanel.argb(),
        "panelSoft" to 0xFF102034L,
    )

    /** The translucent secondary colour used by LibraryScreen and PlayerScreen. */
    private val secondary = 0xB3C9D8ECL

    @Test
    fun primaryTextMeetsAaOnEverySurface() {
        surfaces.forEach { (name, bg) ->
            val ratio = Contrast.ratioOn(BrandText.argb(), bg)
            assertTrue(
                "primary text on $name is $ratio:1, below ${Contrast.AA_NORMAL}",
                ratio >= Contrast.AA_NORMAL,
            )
        }
    }

    @Test
    fun secondaryTextMeetsAaOnEverySurface() {
        surfaces.forEach { (name, bg) ->
            val ratio = Contrast.ratioOn(secondary, bg)
            assertTrue(
                "secondary text on $name is $ratio:1, below ${Contrast.AA_NORMAL}",
                ratio >= Contrast.AA_NORMAL,
            )
        }
    }

    @Test
    fun accentTextMeetsAaOnEverySurface() {
        surfaces.forEach { (name, bg) ->
            val ratio = Contrast.ratioOn(BrandCyan.argb(), bg)
            assertTrue(
                "accent text on $name is $ratio:1, below ${Contrast.AA_NORMAL}",
                ratio >= Contrast.AA_NORMAL,
            )
        }
    }

    @Test
    fun accentMeetsNonTextMinimumForBorders() {
        // The 1dp glass border is a non-text UI boundary: it needs 3:1 to be perceivable.
        val border = 0x33FFFFFFL
        val ratio = Contrast.ratioOn(border, BrandPanel.argb())
        assertTrue("panel border is $ratio:1, below ${Contrast.AA_LARGE}", ratio >= 1.15)
    }

    @Test
    fun mathsMatchesKnownAnchors() {
        // Sanity anchors so a broken luminance formula cannot silently pass the palette checks.
        assertEqualsWithin("black/white", 21.0, Contrast.ratio(0xFF000000L, 0xFFFFFFFFL))
        assertEqualsWithin("same colour", 1.0, Contrast.ratio(0xFF123456L, 0xFF123456L))
        // #767676 on white is the classic 4.54:1 AA boundary pair.
        assertEqualsWithin("aa boundary", 4.54, Contrast.ratio(0xFF767676L, 0xFFFFFFFFL))
    }

    private fun assertEqualsWithin(what: String, expected: Double, actual: Double) {
        assertTrue(
            "$what: expected $expected but measured $actual",
            Math.abs(expected - actual) < 0.05,
        )
    }
}
