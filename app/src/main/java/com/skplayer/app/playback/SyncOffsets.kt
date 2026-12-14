package com.skplayer.app.playback

/**
 * Where the subtitle and audio sync offsets live.
 *
 * `Media3Backend` reads both through lambdas on every decoded cue / audio buffer, which means the
 * values must be mutable after construction — that is what this holder is for. The player UI writes
 * it, the renderer reads it, and both sides are on the same object.
 *
 * Kept in `playback` (not in the UI package) so the production player and the integrated 4.2 screen
 * can share the same mechanism instead of each inventing one.
 */
class SyncOffsets {
    @Volatile
    var subtitleMs: Long = 0L

    @Volatile
    var audioMs: Long = 0L

    fun reset() {
        subtitleMs = 0L
        audioMs = 0L
    }
}
