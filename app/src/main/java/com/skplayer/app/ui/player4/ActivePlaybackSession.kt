package com.skplayer.app.ui.player4

import java.util.concurrent.atomic.AtomicLong

/**
 * Pure, JVM-testable Picture-in-Picture transition classification (`P1-PIP-01`).
 *
 * Follows Android's documented PiP lifecycle contract:
 * - Expanding PiP back to fullscreen calls `onPictureInPictureModeChanged(false)` while the
 *   activity lifecycle is `STARTED` or `RESUMED`.
 * - Dismissing/closing the PiP window calls `onStop()` first (moving lifecycle to `CREATED`)
 *   and then `onPictureInPictureModeChanged(false)`.
 */
enum class PipExitAction {
    NO_CHANGE,
    EXPANDED_TO_FULLSCREEN,
    DISMISSED_BY_USER,
}

object PipLifecyclePolicy {
    fun classifyTransition(
        wasInPip: Boolean,
        isInPip: Boolean,
        lifecycleAtLeastStarted: Boolean,
    ): PipExitAction = when {
        wasInPip && !isInPip && !lifecycleAtLeastStarted -> PipExitAction.DISMISSED_BY_USER
        wasInPip && !isInPip && lifecycleAtLeastStarted -> PipExitAction.EXPANDED_TO_FULLSCREEN
        else -> PipExitAction.NO_CHANGE
    }
}

/**
 * Handle registered by each live [Player4Activity] instance with [ActivePlaybackSession].
 */
interface PlaybackSessionHandle {
    val sessionId: Long

    /**
     * Called when a newer player session supersedes this one (for example, if an OEM ROM or
     * cross-task launch created a second activity while another was pinned in PiP).
     * Implementations MUST synchronously pause/release local decoders and finish the stale screen.
     */
    fun yieldToNewSession()
}

/**
 * Process-wide single-active-playback-session coordinator (`P1-PIP-01`).
 *
 * Defense-in-depth alongside `android:launchMode="singleTask"`: guarantees strictly ONE active
 * player session (and zero parallel audio/video decoders) can ever exist in the process at any
 * time, even across PiP reparenting, external `ACTION_VIEW` intents, or OEM task-routing quirks.
 *
 * Identity-safe: a late `release()` from a superseded activity never clears the newer session.
 */
object ActivePlaybackSession {
    private val lock = Any()
    private val idGenerator = AtomicLong(1L)

    @Volatile
    private var current: PlaybackSessionHandle? = null

    fun nextSessionId(): Long = idGenerator.getAndIncrement()

    /**
     * Claims exclusive foreground/PiP playback session ownership for [handle].
     * If a distinct previous session is still alive, it is yielded OUTSIDE the lock.
     *
     * @return the superseded handle if one was yielded, else `null`.
     */
    fun claim(handle: PlaybackSessionHandle): PlaybackSessionHandle? {
        val previous: PlaybackSessionHandle? = synchronized(lock) {
            val prev = current
            if (prev === handle) return null
            current = handle
            prev
        }
        if (previous != null) {
            runCatching { previous.yieldToNewSession() }
        }
        return previous
    }

    /** Releases ownership ONLY if [handle] is still the active session. */
    fun release(handle: PlaybackSessionHandle): Boolean = synchronized(lock) {
        if (current === handle) {
            current = null
            true
        } else {
            false
        }
    }

    fun isCurrent(handle: PlaybackSessionHandle): Boolean = current === handle

    /** Count of active registered sessions (strictly `0` or `1`). */
    fun activeCount(): Int = if (current != null) 1 else 0

    fun currentSessionId(): Long? = current?.sessionId

    internal fun resetForTest() {
        synchronized(lock) { current = null }
    }
}
