package com.skplayer.app.playback

import java.security.MessageDigest

/**
 * Seek-bar thumbnail policy (master plan P4, first slice).
 *
 * Deciding *which* frames to extract and how many to keep is pure arithmetic; the
 * extraction itself (`MediaMetadataRetriever.getFrameAtTime`, off the main thread)
 * and the memory behaviour stay device-dependent and BLOCKED.
 *
 * Bounds exist because an unbounded preview cache is a common way to leak tens of
 * megabytes on a long video: a 2-hour film would otherwise produce thousands of
 * bitmaps.
 */
data class ThumbnailRequest(val positionMs: Long, val cacheIndex: Int)

object ThumbnailPolicy {

    /** One preview frame per this interval of the timeline. */
    const val INTERVAL_MS = 10_000L

    /** Hard cap on cached frames, whatever the duration. */
    const val MAX_CACHED_FRAMES = 120

    /** Approximate bitmap budget for the preview cache. */
    const val MAX_CACHE_BYTES = 16L * 1024L * 1024L

    /**
     * The frame index for a position. The grid is anchored at 0, so the same
     * position always maps to the same frame and a seek back does not re-extract.
     */
    fun frameIndex(positionMs: Long, intervalMs: Long = INTERVAL_MS): Int {
        if (intervalMs <= 0L) return 0
        return (positionMs.coerceAtLeast(0L) / intervalMs).toInt()
    }

    /** The timestamp that frame index represents (the frame's own time base). */
    fun frameTimeMs(index: Int, intervalMs: Long = INTERVAL_MS): Long =
        index.coerceAtLeast(0) * intervalMs

    /**
     * Total frames a timeline would need, clamped by [MAX_CACHED_FRAMES].
     * An unknown or live duration returns 0: there is nothing stable to pre-extract.
     */
    fun frameCount(durationMs: Long, intervalMs: Long = INTERVAL_MS): Int {
        if (durationMs <= 0L || intervalMs <= 0L) return 0
        val raw = (durationMs / intervalMs).toInt() + 1
        return raw.coerceIn(0, MAX_CACHED_FRAMES)
    }

    /**
     * Effective interval after applying the cache cap: a long film gets a coarser
     * grid instead of an unbounded cache.
     */
    fun effectiveInterval(durationMs: Long, intervalMs: Long = INTERVAL_MS): Long {
        if (durationMs <= 0L) return intervalMs
        val needed = durationMs / MAX_CACHED_FRAMES + 1
        return maxOf(intervalMs, needed)
    }

    /** How many frames a bounded cache can hold for this bitmap size. */
    fun cacheCapacity(bytesPerFrame: Long): Int {
        if (bytesPerFrame <= 0L) return 0
        return minOf(MAX_CACHED_FRAMES.toLong(), MAX_CACHE_BYTES / bytesPerFrame).toInt()
    }

    /** True when the frame for this position is worth extracting now. */
    fun shouldExtract(positionMs: Long, durationMs: Long): Boolean =
        durationMs > 0L && positionMs in 0..durationMs

    /** Cache key: hashed, so no path or URL ends up in a key or a filename. */
    fun cacheKey(mediaId: String, index: Int): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(mediaId.toByteArray())
        val hash = digest.joinToString("") { "%02x".format(it) }.take(20)
        return "thumb_${hash}_$index"
    }
}
