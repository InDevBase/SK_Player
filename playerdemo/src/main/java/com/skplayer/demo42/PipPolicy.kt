package com.skplayer.demo42

/**
 * When the player may enter Picture-in-Picture.
 *
 * Pure so it can be tested: PiP only makes sense while the player screen is showing playing
 * video, and never while the screen is locked (the lock is a deliberate "do not touch" mode).
 */
object PipPolicy {
    fun shouldEnter(inPlayer: Boolean, isPlaying: Boolean, locked: Boolean): Boolean =
        inPlayer && isPlaying && !locked

    /** While in PiP the chrome must stand down so the video fills the small window. */
    fun chromeVisible(chromeWanted: Boolean, locked: Boolean, inPip: Boolean): Boolean =
        chromeWanted && !locked && !inPip
}
