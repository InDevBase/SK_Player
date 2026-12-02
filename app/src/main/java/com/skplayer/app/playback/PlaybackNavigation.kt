package com.skplayer.app.playback

import androidx.media3.common.Player

/**
 * Repeat-mode labels and next/previous routing (audit round: competing
 * implementations).
 *
 * The player used to have two ways to advance: the library callback
 * (`onPlayNext`) and the queue manager. When both were live, the label, the
 * engine's timeline and the persisted queue could disagree. The rule is now
 * explicit and pure: the queue drives navigation whenever the engine timeline
 * actually contains the queue; otherwise the single-item library callback does.
 */
object PlaybackNavigation {

    enum class Target {
        /** The engine has several items: the queue is authoritative. */
        QUEUE,

        /** One item in play: the library's own next/previous. */
        LIBRARY,

        /** Nothing to do. */
        NONE,
    }

    /**
     * @param queueSize  items in the persistent queue
     * @param engineSize items in the engine timeline
     * @param hasCallback whether the host screen provided a next/previous callback
     */
    fun decide(queueSize: Int, engineSize: Int, hasCallback: Boolean): Target = when {
        engineSize > 1 && queueSize > 1 -> Target.QUEUE
        hasCallback -> Target.LIBRARY
        queueSize > 1 -> Target.QUEUE
        else -> Target.NONE
    }

    /** Labels for the three real Media3 repeat modes; unknown values read "Off". */
    fun repeatLabel(mode: Int): String = when (mode) {
        Player.REPEAT_MODE_ONE -> "One"
        Player.REPEAT_MODE_ALL -> "All"
        Player.REPEAT_MODE_OFF -> "Off"
        else -> "Off"
    }

    /** The next mode in the Off → One → All → Off cycle. */
    fun nextRepeatMode(mode: Int): Int = when (mode) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
        Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_OFF
        else -> Player.REPEAT_MODE_OFF
    }

    /** The mode order used by the settings sheet. */
    val repeatModes: List<Int> = listOf(
        Player.REPEAT_MODE_OFF,
        Player.REPEAT_MODE_ONE,
        Player.REPEAT_MODE_ALL,
    )
}
