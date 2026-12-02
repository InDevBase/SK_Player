package com.skplayer.app.ui

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Decides whether a brightness/volume gesture value is worth a *system* call.
 *
 * Device feedback: brightness and volume gestures felt laggy. The gesture path
 * used to push a window-brightness transaction and an `AudioManager` call on
 * every pointer move, even when the resulting value had not changed. Both are
 * Binder calls that can land mid-frame and compete with playback.
 *
 * Rule: apply when the effective value really moved, never for non-finite input,
 * and never twice for the same quantised step. All of this is pure so it is
 * unit tested without a device.
 */
object LevelGate {

    /** Brightness resolution: a 8-bit panel cannot show less than 1/255. */
    const val BRIGHTNESS_STEP = 1f / 255f

    /** No previously applied value (the first movement always applies). */
    const val NOT_APPLIED = -1f

    /**
     * True when [next] differs from [applied] by at least one panel step.
     * Non-finite input is refused, so NaN can never reach the window.
     */
    fun shouldApplyBrightness(applied: Float, next: Float): Boolean {
        if (!next.isFinite()) return false
        val target = next.coerceIn(PlayerMath.MIN_BRIGHTNESS, 1f)
        if (!applied.isFinite() || applied < 0f) return true
        return abs(target - applied.coerceIn(PlayerMath.MIN_BRIGHTNESS, 1f)) >=
            BRIGHTNESS_STEP * 0.999f
    }

    /** The stream index a fraction maps to; -1 when the input is unusable. */
    fun volumeIndex(fraction: Float, maxIndex: Int): Int {
        if (maxIndex <= 0 || !fraction.isFinite()) return -1
        return (fraction.coerceIn(0f, 1f) * maxIndex).roundToInt().coerceIn(0, maxIndex)
    }

    /** True when the stream index actually changed. */
    fun shouldApplyVolume(appliedIndex: Int, nextIndex: Int): Boolean =
        nextIndex >= 0 && nextIndex != appliedIndex

    /**
     * The percentage a HUD shows. Used to decide whether the overlay text needs
     * a new frame at all: a 1 % change is invisible, so it is skipped.
     */
    fun displayPercent(fraction: Float): Int =
        if (!fraction.isFinite()) 0 else (fraction.coerceIn(0f, 1f) * 100f).roundToInt()

    /** True when [next] is a different HUD reading from [shown]. */
    fun shouldUpdateHud(shownPercent: Int, nextPercent: Int): Boolean =
        nextPercent != shownPercent
}
