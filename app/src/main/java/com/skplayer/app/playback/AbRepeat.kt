package com.skplayer.app.playback

/**
 * A-B repeat: loop a chosen segment of one video (master plan P4).
 *
 * Pure on purpose: the player asks [AbRepeatState] where to seek, so the loop
 * policy is unit tested instead of being discovered on a phone. Nothing here
 * touches the engine, and no engine feature is claimed.
 *
 * Rules:
 * - A mark alone does nothing; the loop starts only when both marks exist and
 *   A is strictly before B.
 * - A segment shorter than [MIN_SEGMENT_MS] is refused: a two-frame loop strobes
 *   and is never what a user asked for.
 * - The end-of-segment test has a small tolerance so a seek that lands a frame
 *   past B still loops instead of falling out of the segment.
 */
data class AbRepeatState(
    val aMs: Long? = null,
    val bMs: Long? = null,
) {
    val isActive: Boolean
        get() = aMs != null && bMs != null && (bMs!! - aMs!!) >= MIN_SEGMENT_MS

    /** Sets A and clears B: a new segment always starts from a clean pair. */
    fun markA(positionMs: Long): AbRepeatState = AbRepeatState(aMs = positionMs.coerceAtLeast(0L), bMs = null)

    /**
     * Sets B. Refused (state unchanged) when it would create a segment shorter
     * than [MIN_SEGMENT_MS], so a mis-tap cannot produce an unusable loop.
     */
    fun markB(positionMs: Long): AbRepeatState {
        val a = aMs ?: return this
        val b = positionMs.coerceAtLeast(0L)
        if (b - a < MIN_SEGMENT_MS) return this
        return AbRepeatState(aMs = a, bMs = b)
    }

    fun clear(): AbRepeatState = AbRepeatState()

    /**
     * The target position for [positionMs], or null when no seek is due.
     * Called on every position update, so it must stay allocation-free and cheap.
     */
    fun loopTarget(positionMs: Long): Long? {
        if (!isActive) return null
        val a = aMs ?: return null
        val b = bMs ?: return null
        return when {
            // Overshoot tolerance absorbs the delay between the position update and
            // the seek actually being applied.
            positionMs >= b - END_TOLERANCE_MS -> a
            positionMs < a - END_TOLERANCE_MS -> null
            else -> null
        }
    }

    /** What the button/should-shows: "Set A", "Set B", "Looping". */
    fun label(): String = when {
        isActive -> "A-B looping"
        aMs == null -> "Set A"
        else -> "Set B"
    }

    companion object {
        /** Anything shorter than this is a strobe, not a loop. */
        const val MIN_SEGMENT_MS = 1_000L

        /** Loop slightly before B so the last frame is not skipped. */
        const val END_TOLERANCE_MS = 120L
    }
}

/** Persistence key for a segment, per media id, so a loop does not leak to the next video. */
object AbRepeatKeys {
    fun forMedia(mediaId: String): String = "ab:$mediaId"

    /** Encodes a segment as `a-b`, or "" for none. */
    fun encode(state: AbRepeatState): String {
        if (!state.isActive) return ""
        return "${state.aMs}-${state.bMs}"
    }

    /** Decodes `a-b`; anything malformed or too short becomes an empty state. */
    fun decode(raw: String?): AbRepeatState {
        if (raw.isNullOrBlank()) return AbRepeatState()
        val parts = raw.split('-')
        if (parts.size != 2) return AbRepeatState()
        val a = parts[0].toLongOrNull() ?: return AbRepeatState()
        val b = parts[1].toLongOrNull() ?: return AbRepeatState()
        val state = AbRepeatState(aMs = a.coerceAtLeast(0L), bMs = b.coerceAtLeast(0L))
        return if (state.isActive) state else AbRepeatState()
    }
}
