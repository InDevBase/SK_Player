package com.skplayer.app.playback

import java.security.MessageDigest

/**
 * Audio/subtitle synchronisation (master plan P2/P3, first measurable slice).
 *
 * The arithmetic is pure and unit tested; the engine wiring is explicitly NOT
 * claimed here — Media3 1.4.1 has no audio/subtitle delay parameter, so applying
 * an offset needs either a cue-timing wrapper (subtitles) or a custom audio sink
 * (audio). `docs/4.0_FEATURE_RESEARCH.md` records that finding. What this file
 * guarantees is that the offset the UI shows is bounded, stable and safe:
 *
 * - clamped to ±[MAX_OFFSET_MS] so a stuck key cannot desynchronise playback forever;
 * - quantised to [STEP_MS] so repeated taps do not accumulate float noise;
 * - 0 means "no offset" exactly, so a reset is unambiguous;
 * - keyed per media by a hash, never by a path or URL.
 */
enum class SyncTarget { SUBTITLE, AUDIO }

data class SyncOffset(val target: SyncTarget, val offsetMs: Long) {

    /** Positive moves the track later, negative earlier. */
    fun label(): String {
        if (offsetMs == 0L) return "Off"
        val seconds = offsetMs / 1000.0
        val sign = if (offsetMs > 0) "+" else "−"
        return "$sign${"%.2f".format(java.util.Locale.US, kotlin.math.abs(seconds))} s"
    }

    fun nudged(steps: Int): SyncOffset = of(target, offsetMs + steps * SyncOffsetPolicy.STEP_MS)

    fun reset(): SyncOffset = of(target, 0L)

    companion object {
        /** A deterministic, bounded offset — the only way to build one. */
        fun of(target: SyncTarget, offsetMs: Long): SyncOffset {
            val clamped = offsetMs.coerceIn(
                -SyncOffsetPolicy.MAX_OFFSET_MS,
                SyncOffsetPolicy.MAX_OFFSET_MS,
            )
            val quantised = (clamped / SyncOffsetPolicy.STEP_MS) * SyncOffsetPolicy.STEP_MS
            return SyncOffset(target, if (quantised == 0L) 0L else quantised)
        }
    }
}

object SyncOffsetPolicy {
    /** Half a second either side is plenty for a mis-encoded file. */
    const val MAX_OFFSET_MS = 5_000L

    /** One tap moves the track by this much. */
    const val STEP_MS = 50L

    fun shiftCue(startUs: Long, endUs: Long, offsetMs: Long): LongRange {
        val deltaUs = offsetMs * 1_000L
        val start = (startUs + deltaUs).coerceAtLeast(0L)
        val end = (endUs + deltaUs).coerceAtLeast(start)
        return start..end
    }

    /** True when a cue is outside the new window and must be skipped. */
    fun isCueVisible(cueStartUs: Long, cueEndUs: Long, positionUs: Long, offsetMs: Long): Boolean {
        val range = shiftCue(cueStartUs, cueEndUs, offsetMs)
        return positionUs in range.first..range.last
    }

    /**
     * Where the subtitle decoder must start reading for media position [positionUs]
     * when cues are displayed [offsetUs] later. Clamped at 0 so the first cue of a
     * file is never skipped.
     */
    fun decoderPositionUs(positionUs: Long, offsetUs: Long): Long =
        (positionUs - offsetUs).coerceAtLeast(0L)

    /** The time stamp a parsed chunk must carry so its cues land [offsetUs] later. */
    fun inputTimeUs(timeUs: Long, offsetUs: Long): Long = timeUs + offsetUs

    fun key(mediaId: String, target: SyncTarget): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(mediaId.toByteArray())
        val hash = digest.joinToString("") { "%02x".format(it) }.take(24)
        return "sync_${target.name.lowercase()}_$hash"
    }
}
