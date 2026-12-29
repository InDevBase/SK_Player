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

    /** Where the seek bar sits once both timestamps and the side insets are reserved. */
    fun seekBarBounds(widthPx: Float, insetPx: Float, clockPx: Float): ClosedFloatingPointRange<Float> {
        val left = insetPx + clockPx
        val right = widthPx - insetPx - clockPx
        return left..right
    }
}
