@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Process-scoped sleep timer.
 *
 * The previous timer lived in the player screen's composition coroutine, so with background
 * audio enabled it was cancelled the moment the screen was destroyed (audit G13-04). The
 * deadline is persisted in [Player4Prefs] and the pending pause runs on the main looper,
 * independent of any screen or composition:
 *
 *  - while a player screen is attached, its callback pauses that screen's engine and shows
 *    the toast;
 *  - after the screen is gone (background audio), the timer pauses the process-owned engine
 *    directly, and the media notification's own listener flips it to "Paused".
 *
 * The pure arithmetic lives in [SleepTimerPolicy] so it is testable on the JVM.
 */
object SleepTimer {
    private val handler = Handler(Looper.getMainLooper())
    private var owner: Any? = null
    private var onFire: (() -> Unit)? = null
    private var deadlineWallMs = 0L

    private val fireRunnable = Runnable {
        val callback = onFire
        deadlineWallMs = 0L
        owner = null
        onFire = null
        if (callback != null) {
            runCatching { callback() }
        } else {
            // No screen is attached: pause the process engine (background audio) if there is one.
            runCatching {
                com.skplayer.app.playback.PlaybackEngineHolder.peek()
                    ?.takeIf { !it.isClosed() }
                    ?.backend?.exoPlayer?.pause()
            }
        }
    }

    /** Attaches the screen that should receive the fire callback. */
    fun attach(key: Any, callback: () -> Unit) {
        owner = key
        onFire = callback
    }

    /** Detaches [key]; a later timer still pauses the process engine when one exists. */
    fun detach(key: Any) {
        if (owner === key) {
            owner = null
            onFire = null
        }
    }

    /**
     * Schedules a pause after [durationMs]. [minutesForUi] is what the dialog shows as selected
     * (0 = off). Persists the deadline so a screen recreation keeps the remaining time.
     */
    fun schedule(context: Context, durationMs: Long, minutesForUi: Int) {
        val app = context.applicationContext
        handler.removeCallbacks(fireRunnable)
        val prefs = Player4Prefs(app)
        if (durationMs <= 0L) {
            deadlineWallMs = 0L
            prefs.clearSleepTimer()
            return
        }
        deadlineWallMs = System.currentTimeMillis() + durationMs
        prefs.saveSleepTimer(deadlineWallMs, minutesForUi)
        handler.postDelayed(fireRunnable, durationMs)
    }

    /**
     * Restores a timer persisted before a screen/process recreation. Returns the minutes the UI
     * should show as selected (0 when nothing is pending).
     */
    fun restore(context: Context): Int {
        val app = context.applicationContext
        val prefs = Player4Prefs(app)
        val deadline = prefs.sleepDeadlineMs
        if (deadline <= 0L) return 0
        val remaining = SleepTimerPolicy.remainingMs(deadline, System.currentTimeMillis())
        if (remaining <= 0L) {
            prefs.clearSleepTimer()
            return 0
        }
        deadlineWallMs = deadline
        handler.removeCallbacks(fireRunnable)
        handler.postDelayed(fireRunnable, remaining)
        return prefs.sleepMinutes
    }

    /** Milliseconds until the pending pause, or 0 when no timer is armed. */
    fun remainingMs(): Long {
        if (deadlineWallMs <= 0L) return 0L
        return SleepTimerPolicy.remainingMs(deadlineWallMs, System.currentTimeMillis())
    }

    /** Cancels the timer (off). */
    fun cancel(context: Context) = schedule(context, 0L, 0)

    /** Test-only: does not remain scheduled after process death; persisted deadline is cleared. */
    internal fun resetForTests() {
        handler.removeCallbacks(fireRunnable)
        owner = null
        onFire = null
        deadlineWallMs = 0L
    }
}

/** Pure arithmetic for the sleep timer, testable without Android. */
object SleepTimerPolicy {
    fun remainingMs(deadlineWallMs: Long, nowWallMs: Long): Long =
        (deadlineWallMs - nowWallMs).coerceAtLeast(0L)

    fun isActive(deadlineWallMs: Long, nowWallMs: Long): Boolean =
        remainingMs(deadlineWallMs, nowWallMs) > 0L

    /** Whole minutes left, rounded up, for the dialog's "ends in N min" line. */
    fun remainingMinutesCeil(remainingMs: Long): Int =
        if (remainingMs <= 0L) 0 else ((remainingMs + 59_999L) / 60_000L).toInt()

    /** The selected chip: the stored choice when still pending, else off. */
    fun selectedMinutes(storedMinutes: Int, deadlineWallMs: Long, nowWallMs: Long): Int =
        if (isActive(deadlineWallMs, nowWallMs)) storedMinutes else 0
}
