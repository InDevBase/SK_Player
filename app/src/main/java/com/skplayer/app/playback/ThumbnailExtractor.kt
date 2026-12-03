package com.skplayer.app.playback

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.core.graphics.scale
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import androidx.core.net.toUri

/**
 * Seek-bar thumbnails, using the platform `MediaMetadataRetriever`.
 *
 * Audit fixes in this version:
 *
 * - **Nothing blocks the main thread.** `release()` used to take the extractor lock
 *   and close the retriever inline, which can block for tens of milliseconds while a
 *   frame is being produced. It now detaches immediately and closes on
 *   `Dispatchers.IO`; a frame in flight is still completed or cancelled by its own
 *   coroutine.
 * - **No full-resolution allocation.** `getScaledFrameAtTime` decodes straight to
 *   the preview size on API 27+, so a 4K frame is never materialised in full. Older
 *   devices fall back to `getFrameAtTime` + scale, and the bitmap is recycled.
 * - **Bounded, byte-sized cache** and **cancellable** extraction (unchanged, still
 *   required): the caller keys the job by frame index so a fast drag cancels the
 *   frames it no longer needs.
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

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** Guards the retriever only; never held while waiting for the UI. */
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
     * Null for live/unknown timelines, on cancellation, or when the platform cannot
     * produce a frame. Never throws.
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

        return withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            val frame = synchronized(lock) {
                extract(source, ThumbnailPolicy.frameTimeMs(index, interval))
            }
            coroutineContext.ensureActive()
            frame?.also { cache.put(key, it) }
        }
    }

    private fun extract(source: String, timeMs: Long): Bitmap? = try {
        val active = retrieverFor(source) ?: return null
        val targetHeight = (targetWidthPx * 9 / 16).coerceAtLeast(1)
        val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            // Decode straight to preview size: a 4K frame is never allocated.
            active.getScaledFrameAtTime(
                timeMs * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                targetWidthPx,
                targetHeight,
            )
        } else {
            active.getFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
        frame?.let { bitmap ->
            if (bitmap.width == targetWidthPx) {
                bitmap
            } else {
                bitmap.scale(
                    targetWidthPx,
                    (targetWidthPx * bitmap.height / bitmap.width.coerceAtLeast(1)).coerceAtLeast(1),
                    true,
                ).also { if (it !== bitmap) bitmap.recycle() }
            }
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
            MediaMetadataRetriever().apply { setDataSource(context, source.toUri()) }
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

    /**
     * Drops the cache now and closes the retriever **off the main thread**.
     * Idempotent; safe to call from a composable dispose.
     */
    fun release() {
        cache.evictAll()
        scope.launch {
            synchronized(lock) { closeRetriever() }
        }
    }
}
