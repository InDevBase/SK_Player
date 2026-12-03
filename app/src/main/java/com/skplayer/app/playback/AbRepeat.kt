package com.skplayer.app.playback

import java.security.MessageDigest

/**
 * A-B repeat: loop a chosen segment of one video (master plan P4).
 *
 * Pure on purpose: the player asks [AbRepeatState] where to seek, so the loop
 * policy is unit tested instead of being discovered on a phone.
 *
 * Rules:
 * - A mark alone does nothing; the loop starts only when both marks exist and
 *   A is strictly before B.
 * - A segment shorter than [MIN_SEGMENT_MS] is refused: a two-frame loop strobes.
 * - A mark is clamped to the media duration, so a stray tap near the end cannot
 *   create a segment that can never be reached (audit item 5).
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
    fun markA(positionMs: Long, durationMs: Long = 0L): AbRepeatState {
        // A known duration that is too short cannot hold a valid segment. An
        // unknown duration (0) must still allow marking: the marks are clamped and
        // validated again once the timeline is known.
        if (durationMs > 0L &&
            !AbRepeatPolicy.canLoop(durationMs = durationMs, isLive = false, isSeekable = true)
        ) {
            return AbRepeatState()
        }
        return AbRepeatState(aMs = positionMs.coerceIn(0L, maxPosition(durationMs)), bMs = null)
    }

    /**
     * Sets B. Refused (state unchanged) when it would create a segment shorter
     * than [MIN_SEGMENT_MS], so a mis-tap cannot produce an unusable loop.
     */
    fun markB(positionMs: Long, durationMs: Long = 0L): AbRepeatState {
        val a = aMs ?: return this
        val b = positionMs.coerceIn(0L, maxPosition(durationMs))
        if (b - a < MIN_SEGMENT_MS) return this
        return AbRepeatState(aMs = a, bMs = b)
    }

    fun clear(): AbRepeatState = AbRepeatState()

    /**
     * The target position for [positionMs], or null when no seek is due.
     * Called on every position update, so it stays allocation-free and cheap.
     */
    fun loopTarget(positionMs: Long): Long? {
        if (!isActive) return null
        val a = aMs ?: return null
        val b = bMs ?: return null
        return when {
            // Overshoot tolerance absorbs the delay between the position update and
            // the seek actually being applied.
            positionMs >= b - END_TOLERANCE_MS -> a
            // Before the segment starts (e.g. the user seeked out of it) or inside
            // the segment: nothing to do.
            else -> null
        }
    }

    /** What the menu entry shows: "Set A", "Set B", "A-B looping". */
    fun label(): String = when {
        isActive -> "A-B looping"
        aMs == null -> "Set A"
        else -> "Set B"
    }

    private fun maxPosition(durationMs: Long): Long =
        if (durationMs > 0L) durationMs - END_TOLERANCE_MS else Long.MAX_VALUE

    companion object {
        /** Anything shorter than this is a strobe, not a loop. */
        const val MIN_SEGMENT_MS = 1_000L

        /** Loop slightly before B so the last frame is not skipped. */
        const val END_TOLERANCE_MS = 120L
    }
}

/**
 * Whether looping makes sense at all for this media (audit item: A-B bounds).
 *
 * Three cases are refused instead of producing a segment that can never loop
 * correctly:
 * - **Live streams** have no stable timeline: seeking back to A is either ignored
 *   or jumps the live edge, so the loop would stutter.
 * - **Non-seekable** sources cannot return to A at all.
 * - **Extremely short media** cannot contain a valid A-to-B pair.
 */
object AbRepeatPolicy {

    fun canLoop(durationMs: Long, isLive: Boolean, isSeekable: Boolean): Boolean {
        if (isLive || !isSeekable) return false
        if (durationMs <= 0L) return false
        return durationMs >= AbRepeatState.MIN_SEGMENT_MS + AbRepeatState.END_TOLERANCE_MS
    }
}

/**
 * Persistence for the loop, per media.
 *
 * The key is a SHA-256 of the media id — the same rule the playback history uses
 * (`data/HistoryKeys.kt`) — so a file path or a stream URL never becomes a
 * preference name (audit item 5).
 */
object AbRepeatKeys {
    fun forMedia(mediaId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(mediaId.toByteArray())
        return "ab_" + digest.joinToString("") { "%02x".format(it) }.take(32)
    }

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

/**
 * Drives the loop from the player's position updates (audit item 5).
 *
 * Two things this exists to prevent:
 * - **Repeated pending seeks.** A position update can arrive several times before
 *   the seek is applied; without a latch the player would issue the same seek
 *   again and again and stutter.
 * - **Unbounded segments.** Marks are clamped to the real duration, and the
 *   controller is reset on every media change so a loop never leaks to the next
 *   video.
 */
class AbRepeatController {

    private var current = AbRepeatState()
    private var seekPending = false
    private var loopAllowed = true

    /**
     * Called for every media load. Live, non-seekable and very short media are
     * excluded up front, so the loop can never be armed where it cannot work.
     */
    fun onMediaReady(durationMs: Long, isLive: Boolean, isSeekable: Boolean) {
        loopAllowed = AbRepeatPolicy.canLoop(durationMs, isLive, isSeekable)
        if (!loopAllowed) {
            current = AbRepeatState()
            seekPending = false
        }
    }

    /** True when this media can hold a segment at all. */
    fun canLoop(): Boolean = loopAllowed

    fun state(): AbRepeatState = current

    val isActive: Boolean get() = current.isActive

    /** Loads a persisted segment for the media that is starting. */
    fun restore(state: AbRepeatState) {
        current = state
        seekPending = false
    }

    fun setA(positionMs: Long, durationMs: Long): AbRepeatState {
        if (!loopAllowed) return current
        current = current.markA(positionMs, durationMs)
        seekPending = false
        return current
    }

    fun setB(positionMs: Long, durationMs: Long): AbRepeatState {
        if (!loopAllowed) return current
        current = current.markB(positionMs, durationMs)
        seekPending = false
        return current
    }

    fun clear(): AbRepeatState {
        current = current.clear()
        seekPending = false
        return current
    }

    /** One tap of the menu entry: A → B → clear. Returns the new state. */
    fun cycle(positionMs: Long, durationMs: Long): AbRepeatState = when {
        !loopAllowed -> current
        !current.isActive && current.aMs == null -> setA(positionMs, durationMs)
        !current.isActive -> setB(positionMs, durationMs)
        else -> clear()
    }

    /**
     * Called for every position update. Returns the seek target exactly once per
     * loop boundary: the latch is released when the seek lands inside the segment.
     */
    fun onPosition(positionMs: Long): Long? {
        if (!loopAllowed) return null
        if (seekPending) {
            val b = current.bMs
            if (b == null || positionMs < b - AbRepeatState.END_TOLERANCE_MS) {
                seekPending = false
            }
            return null
        }
        val target = current.loopTarget(positionMs) ?: return null
        seekPending = true
        return target
    }
}
