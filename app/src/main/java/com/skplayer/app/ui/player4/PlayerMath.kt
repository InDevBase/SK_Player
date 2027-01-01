package com.skplayer.app.ui.player4

/**
 * Small pure functions the player layout depends on, extracted so regressions are cheap to
 * catch in a JVM test instead of on a device.
 */
object PlayerMath {

    /**
     * Bottom padding fraction for the subtitle view.
     *
     * The subtitle must end `overlapPx` inside the bottom chrome band: the reference box ends at
     * 723 px with the band starting at 702 px on a 1080 px tall frame, i.e. a 0.33 fraction.
     */
    fun subtitlePadFraction(
        videoBottomPx: Float,
        chromeTopPx: Float,
        overlapPx: Float,
        videoHeightPx: Float,
    ): Float {
        if (videoHeightPx <= 0f) return 0f
        val bandPx = (videoBottomPx - chromeTopPx) - overlapPx
        return (bandPx / videoHeightPx).coerceIn(0f, 0.6f)
    }

    /**
     * Computes subtitle bottom padding fraction with safe fallback and proper upward lift.
     *
     * - While [chromeShowing] is true (including initial frames before layout measurement or after
     *   an orientation change where [measuredChromeTopPx] is 0 or stale `>= videoBottomPx`),
     *   falls back to `videoBottomPx - fallbackChromeHeightPx` so captions never drop under the
     *   seek bar.
     * - Adds [clearancePx] above the chrome edge while visible and adds [raisePx] upward when
     *   "Lift above the chrome" is enabled (strictly increasing the bottom padding fraction).
     */
    fun subtitleBottomPaddingFraction(
        chromeShowing: Boolean,
        videoBottomPx: Float,
        measuredChromeTopPx: Float,
        fallbackChromeHeightPx: Float,
        screenHeightPx: Float,
        navInsetPx: Float,
        clearancePx: Float,
        raisePx: Float,
        videoHeightPx: Float,
    ): Float {
        if (videoHeightPx <= 0f) return 0f
        val effectiveTopPx = if (chromeShowing) {
            if (measuredChromeTopPx > 0f && measuredChromeTopPx < videoBottomPx) {
                measuredChromeTopPx
            } else {
                (videoBottomPx - fallbackChromeHeightPx).coerceAtLeast(0f)
            }
        } else {
            (screenHeightPx - navInsetPx).coerceAtLeast(0f)
        }
        val extraLiftPx = (if (chromeShowing) clearancePx else 0f) + raisePx
        val reservePx = (videoBottomPx - effectiveTopPx) + extraLiftPx
        return (reservePx / videoHeightPx).coerceIn(0f, 0.6f)
    }

    /**
     * Physical bottom viewport inset (in px) for the un-zoomed `SubtitleView` overlay (`R2-03`).
     *
     * Because the `SubtitleView` bounds themselves end above the bottom chrome dock, ALL cue types
     * — including `mov_text`/Tx3g, WebVTT, ASS, multiline Tamil/English captions, and 1.35x–2.0x
     * font scales — are physically prevented from rendering underneath the transport controls,
     * regardless of pinch-to-zoom scale or explicit `Cue.line` positioning.
     */
    fun subtitleSafeBottomInsetPx(
        chromeShowing: Boolean,
        measuredChromeTopPx: Float,
        fallbackChromeHeightPx: Float,
        screenHeightPx: Float,
        navInsetPx: Float,
        clearancePx: Float,
        raisePx: Float,
    ): Float {
        if (screenHeightPx <= 0f) return 0f
        return if (chromeShowing) {
            val chromeHeightPx = if (measuredChromeTopPx > 0f && measuredChromeTopPx < screenHeightPx) {
                screenHeightPx - measuredChromeTopPx
            } else {
                fallbackChromeHeightPx.coerceAtLeast(navInsetPx)
            }
            (chromeHeightPx + clearancePx + raisePx).coerceIn(0f, screenHeightPx * 0.62f)
        } else {
            (navInsetPx + clearancePx + raisePx).coerceIn(0f, screenHeightPx * 0.45f)
        }
    }

    /** Where the seek bar sits once both timestamps and the side insets are reserved. */
    fun seekBarBounds(widthPx: Float, insetPx: Float, clockPx: Float): ClosedFloatingPointRange<Float> {
        val left = insetPx + clockPx
        val right = widthPx - insetPx - clockPx
        return left..right
    }
}
