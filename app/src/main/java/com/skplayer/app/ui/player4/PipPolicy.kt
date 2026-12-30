package com.skplayer.app.ui.player4

/**
 * When the player may enter Picture-in-Picture.
 *
 * Pure so it can be tested: PiP only makes sense while the player screen is showing playing
 * video, and never while the screen is locked (the lock is a deliberate "do not touch" mode).
 */
object PipPolicy {
    fun shouldEnter(
        inPlayer: Boolean,
        isPlaying: Boolean,
        locked: Boolean,
        isPreviewSession: Boolean = false,
    ): Boolean = inPlayer && isPlaying && !locked && !isPreviewSession

    /** Android 8.0 (API 26) is the floor for activity Picture-in-Picture. */
    fun canEnterPip(sdkInt: Int): Boolean = sdkInt >= 26

    /** While in PiP the chrome must stand down so the video fills the small window. */
    fun chromeVisible(chromeWanted: Boolean, locked: Boolean, inPip: Boolean): Boolean =
        chromeWanted && !locked && !inPip
}

/**
 * Which third of the surface a double tap landed in.
 *
 * Pure so the rule is testable: two taps close enough for `detectTapGestures` cannot be injected
 * over adb in this container, so the mapping is verified in a JVM test and the single-tap plumbing
 * on the device.
 */
object GestureZone {
    fun zoneFor(x: Float, width: Float): Zone {
        if (width <= 0f) return Zone.CENTRE
        val third = width / 3f
        return when {
            x < third -> Zone.LEFT
            x > third * 2 -> Zone.RIGHT
            else -> Zone.CENTRE
        }
    }
}
