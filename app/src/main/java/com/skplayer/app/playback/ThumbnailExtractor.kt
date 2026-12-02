package com.skplayer.app.playback

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Seek-bar thumbnails, using the platform `MediaMetadataRetriever`.
 *
 * Real extraction (master plan P4), with the three properties that keep it from
 * hurting playback:
 *
 * - **Off the main thread.** Extraction costs 5–30 ms per frame; it runs on
 *   `Dispatchers.IO` and never on the UI thread.
 * - **Cancellable.** The caller runs it in a coroutine keyed by the frame index, so
 *   dragging past 20 frames cancels the 19 that are no longer wanted instead of
 *   queueing them. `ensureActive()` stops a job that was cancelled mid-frame.
 * - **Byte-bounded cache.** `LruCache` sized by bitmap bytes under
 *   [ThumbnailPolicy.MAX_CACHE_BYTES], never by count, so a long film cannot grow
 *   the heap without limit.
 *
 * The retriever is created lazily per media URI and closed when it changes or when
 * [release] is called: a leaked `MediaMetadataRetriever` holds a decoder open.
 *
 * Device verification of latency and memory is BLOCKED (no hardware here).
 */
class ThumbnailExtractor(
    private val context: Context,
    private val targetWidthPx: Int = 320,
) {

    private val cache = object : LruCache<String, Bitmap>(ThumbnailPolicy.MAX_CACHE_BYTES.toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val lock = Any()
    private var retriever: MediaMetadataRetriever? = null
    private var retrieverSource: String? = null

    /** Cached frame only; never extracts. Safe on the UI thread. */
    fun cached(mediaId: String, positionMs: Long, durationMs: Long): Bitmap? {
        val index = frameIndex(positionMs, durationMs) ?: return null
        return cache.get(ThumbnailPolicy.cacheKey(mediaId, index))
    }

    private fun frameIndex(positionMs: Long, durationMs: Long): Int? {
        if (!ThumbnailPolicy.shouldExtract(positionMs, durationMs)) return null
        val interval = ThumbnailPolicy.effectiveInterval(durationMs)
        return ThumbnailPolicy.frameIndex(positionMs, interval)
    }

    /**
     * Returns the frame for [positionMs], extracting it if needed.
     * Returns null for live/unknown timelines, on cancellation, or when the platform
     * cannot produce a frame (never throws).
     */
    suspend fun thumbnail(
        mediaId: String,
        source: String,
        positionMs: Long,
        durationMs: Long,
    ): Bitmap? {
        val index = frameIndex(positionMs, durationMs) ?: return null
        val interval = ThumbnailPolicy.effectiveInterval(durationMs)
        val key = ThumbnailPolicy.cacheKey(mediaId, index)
        cache.get(key)?.let { return it }
        if (ThumbnailPolicy.cacheCapacity(targetWidthPx.toLong() * targetWidthPx * 4) <= 0) return null

        return withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            val frame = synchronized(lock) { extract(source, ThumbnailPolicy.frameTimeMs(index, interval)) }
            coroutineContext.ensureActive()
            frame?.also { cache.put(key, it) }
        }
    }

    private fun extract(source: String, timeMs: Long): Bitmap? = try {
        val active = retrieverFor(source) ?: return null
        active.getFrameAtTime(
            timeMs * 1_000L,
            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
        )?.let { frame ->
            // Keep the preview small: the panel shows it at ~160 dp.
            Bitmap.createScaledBitmap(
                frame,
                targetWidthPx,
                (targetWidthPx * frame.height / frame.width.coerceAtLeast(1)).coerceAtLeast(1),
                true,
            ).also { if (it !== frame) frame.recycle() }
        }
    } catch (error: Exception) {
        // A corrupt or unsupported container simply has no preview.
        null
    }

    private fun retrieverFor(source: String): MediaMetadataRetriever? {
        if (source == retrieverSource) return retriever
        closeRetriever()
        retrieverSource = source
        retriever = try {
            MediaMetadataRetriever().apply { setDataSource(context, android.net.Uri.parse(source)) }
        } catch (error: Exception) {
            retrieverSource = null
            null
        }
        return retriever
    }

    private fun closeRetriever() {
        runCatching { retriever?.release() }
        retriever = null
        retrieverSource = null
    }

    /** Releases the retriever and drops every cached bitmap. Idempotent. */
    fun release() {
        synchronized(lock) {
            closeRetriever()
            cache.evictAll()
        }
    }
}
