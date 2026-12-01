package com.skplayer.app.ui

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure gesture / playback maths used by [PlayerScreen] and covered by unit tests.
 *
 * Keeping these functions free of Android types makes the gesture policy
 * deterministic and testable on the JVM (no emulator required).
 */
object PlayerMath {

    /** Full-width horizontal drag maps to this bounded window, never to the whole movie. */
    const val SEEK_WINDOW_MS = 90_000L

    const val MIN_BRIGHTNESS = 0.01f
    const val MAX_ZOOM = 4f

    /**
     * Duration-independent horizontal seek (P1-016 / P1-017).
     *
     * A full edge-to-edge swipe always covers [windowMs] (clamped to the
     * duration), so a 3-hour movie and a 30-second clip feel the same.
     */
    fun horizontalSeekTarget(
        basePositionMs: Long,
        durationMs: Long,
        dragFraction: Float,
        windowMs: Long = SEEK_WINDOW_MS,
    ): Long {
        val base = basePositionMs.coerceAtLeast(0L)
        if (durationMs <= 0L) return base
        val span = windowMs.coerceAtLeast(1L).coerceAtMost(durationMs)
        val fraction = if (dragFraction.isFinite()) dragFraction.coerceIn(-1f, 1f) else 0f
        val delta = (fraction * span).roundToLong()
        return (base + delta).coerceIn(0L, durationMs)
    }

    /** Clamp any timeline value to a valid range; non-seekable media stays untouched. */
    fun clampPosition(positionMs: Long, durationMs: Long): Long =
        if (durationMs <= 0L) positionMs.coerceAtLeast(0L)
        else positionMs.coerceIn(0L, durationMs)

    /** Vertical swipe on the left side: swipe up brightens, swipe down dims. */
    fun brightness(base: Float, verticalFraction: Float): Float =
        (finite(base, 1f) - finite(verticalFraction, 0f)).coerceIn(MIN_BRIGHTNESS, 1f)

    /** Vertical swipe on the right side: swipe up raises the volume. */
    fun volume(base: Float, verticalFraction: Float): Float =
        (finite(base, 1f) - finite(verticalFraction, 0f)).coerceIn(0f, 1f)

    fun zoom(current: Float, factor: Float): Float =
        (finite(current, 1f) * finite(factor, 1f)).coerceIn(1f, MAX_ZOOM)

    fun panLimit(sizePx: Float, zoom: Float): Float =
        finite(sizePx, 0f) * ((finite(zoom, 1f) - 1f) / 2f).coerceAtLeast(0f)

    fun clampPan(pan: Float, sizePx: Float, zoom: Float): Float {
        val limit = panLimit(sizePx, zoom)
        return finite(pan, 0f).coerceIn(-limit, limit)
    }

    /**
     * A gesture fraction derived from a zero-sized surface can be NaN or
     * infinite. A non-finite value must never reach window brightness, the
     * volume stream or the zoom scale, so it is replaced by a neutral one.
     */
    private fun finite(value: Float, fallback: Float): Float =
        if (value.isFinite()) value else fallback

    /**
     * Sleep-timer remaining time in ms (0 when inactive or already elapsed).
     * Used to show a live countdown instead of a stale "15 min" label (P1-067).
     */
    fun sleepRemainingMs(startedAtMs: Long, minutes: Int, nowMs: Long): Long {
        if (minutes <= 0 || startedAtMs <= 0L) return 0L
        val total = minutes * 60_000L
        return (startedAtMs + total - nowMs).coerceIn(0L, total)
    }

    /**
     * Orientation policy for the player (P2-003 … P2-006).
     * Unknown dimensions keep the classic landscape player; a clearly portrait
     * source is never silently forced into landscape.
     */
    fun prefersLandscape(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return true
        return width >= height
    }
}

/** Which third of the video surface a tap landed in. */
enum class TapZone {
    LEFT,
    CENTRE,
    RIGHT,
}

/** What a single-pointer drag on the video surface means (P1-025). */
enum class GestureMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME,
    INERT,
}

object GesturePolicy {

    /**
     * Classification is deliberately independent of the video duration and of
     * the player: horizontal drags seek, the left edge dims, the right edge
     * sets the volume, and a vertical drag in the middle does nothing (P1-019).
     */
    fun classify(
        dx: Float,
        dy: Float,
        startX: Float,
        width: Float,
    ): GestureMode {
        if (dx == 0f && dy == 0f) return GestureMode.NONE
        if (width <= 0f) return GestureMode.NONE
        if (abs(dx) > abs(dy)) return GestureMode.SEEK
        val third = width / 3f
        return when {
            startX < third -> GestureMode.BRIGHTNESS
            startX > width * 2f / 3f -> GestureMode.VOLUME
            else -> GestureMode.INERT
        }
    }

    /** A tap only toggles the controls when it stays inside the slop. */
    fun isTap(dx: Float, dy: Float, slop: Float): Boolean =
        abs(dx) <= slop && abs(dy) <= slop

    /**
     * BUG03: a gesture is only a tap candidate when it stayed in the idle mode
     * and did not turn into a long press. Releasing a 2x long press used to
     * fall through into the tap path and toggle the controls.
     */
    fun isTapCandidate(dragMode: Int, longPress: Boolean): Boolean =
        dragMode == 0 && !longPress

    fun zone(x: Float, width: Float): TapZone = when {
        width <= 0f -> TapZone.CENTRE
        x < width / 3f -> TapZone.LEFT
        x > width * 2f / 3f -> TapZone.RIGHT
        else -> TapZone.CENTRE
    }

    /**
     * R06: a double tap needs both taps close together in **two** dimensions,
     * inside the double-tap window, and inside the same third of the screen.
     * A tap at the top-left followed by one at the bottom-left is two single
     * taps, not a rewind.
     *
     * @param firstAtMs 0 when there is no pending first tap.
     */
    fun doubleTapZone(
        firstX: Float,
        firstY: Float,
        firstAtMs: Long,
        secondX: Float,
        secondY: Float,
        secondAtMs: Long,
        width: Float,
        doubleTapSlop: Float,
        windowMs: Long = 280L,
    ): TapZone? {
        if (firstAtMs <= 0L) return null
        if (width <= 0f) return null
        val delta = secondAtMs - firstAtMs
        if (delta !in 1..windowMs) return null
        val dx = secondX - firstX
        val dy = secondY - firstY
        if (dx * dx + dy * dy > doubleTapSlop * doubleTapSlop) return null
        val first = zone(firstX, width)
        return if (first == zone(secondX, width)) first else null
    }
}

/** Explicit user orientation override for the player. */
enum class OrientationMode(val label: String) {
    AUTO("Auto"),
    LANDSCAPE("Landscape"),
    PORTRAIT("Portrait");

    fun next(): OrientationMode = entries[(ordinal + 1) % entries.size]
}

/** The orientation that should actually be requested for this video. */
fun resolveOrientation(mode: OrientationMode, width: Int, height: Int): OrientationMode =
    if (mode == OrientationMode.AUTO) {
        if (PlayerMath.prefersLandscape(width, height)) OrientationMode.LANDSCAPE
        else OrientationMode.PORTRAIT
    } else {
        mode
    }
