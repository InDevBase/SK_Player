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

    /** Where the seek bar sits once both timestamps and the side insets are reserved. */
    fun seekBarBounds(widthPx: Float, insetPx: Float, clockPx: Float): ClosedFloatingPointRange<Float> {
        val left = insetPx + clockPx
        val right = widthPx - insetPx - clockPx
        return left..right
    }
}
