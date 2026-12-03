package com.skplayer.app.ui.theme

/**
 * WCAG 2.1 relative-luminance and contrast maths, used by [ContrastTest] to keep the brand
 * palette legible.
 *
 * The 4.1 review found no automated guard on text legibility: a colour could be adjusted for a
 * nicer look and quietly drop secondary text below the WCAG AA floor. These functions make the
 * palette checkable in plain JVM unit tests instead of relying on someone eyeballing a device.
 */
object Contrast {

    /** WCAG AA for normal-size text (below 18sp regular / 14sp bold). */
    const val AA_NORMAL = 4.5

    /** WCAG AA for large text and for non-text UI shapes such as borders and icons. */
    const val AA_LARGE = 3.0

    /** Converts one 0..255 sRGB channel to linear light. */
    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    /** WCAG relative luminance of an opaque 0xAARRGGBB colour. Alpha is ignored on purpose. */
    fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    /** Composites a translucent foreground over an opaque background, as the screen does. */
    fun composite(fgArgb: Long, bgArgb: Long): Long {
        val a = ((fgArgb shr 24) and 0xFF) / 255.0
        if (a >= 1.0) return fgArgb
        fun mix(shift: Int): Long {
            val f = ((fgArgb shr shift) and 0xFF).toDouble()
            val b = ((bgArgb shr shift) and 0xFF).toDouble()
            return Math.round(a * f + (1.0 - a) * b)
        }
        return (0xFFL shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    /** Contrast ratio between two opaque colours, from 1.0 (identical) to 21.0 (black/white). */
    fun ratio(fgArgb: Long, bgArgb: Long): Double {
        val a = luminance(fgArgb)
        val b = luminance(bgArgb)
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Contrast of a translucent colour as it actually appears over [bgArgb]. */
    fun ratioOn(fgArgb: Long, bgArgb: Long): Double = ratio(composite(fgArgb, bgArgb), bgArgb)
}
