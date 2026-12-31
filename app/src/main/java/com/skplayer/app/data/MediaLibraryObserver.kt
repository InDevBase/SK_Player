package com.skplayer.app.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore

/**
 * Pure, JVM-testable MediaStore observer coalescing & URI relevance policy (`P1-LIBRARY-01`).
 *
 * Ensures newly added, renamed, or deleted videos (and sidecar `.srt`/`.vtt` subtitles) appear
 * automatically without hammering MediaStore during multi-file downloads or MTP transfers.
 */
object MediaObserverDebouncePolicy {
    /** Quiet window after the last MediaStore notification before reloading. */
    const val DEBOUNCE_MS: Long = 450L

    /** Maximum latency ceiling during continuous MediaStore writes so UI still updates promptly. */
    const val MAX_COALESCE_MS: Long = 1_500L

    /**
     * Returns true for MediaStore video/file URIs (or null wildcard notifications), and false for
     * unrelated authorities/collections (e.g. images, audio, contacts).
     */
    fun isRelevantUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return true
        val lower = uriString.lowercase()
        if (!lower.startsWith("content://media/")) return false
        return lower.contains("/video") ||
            lower.contains("/file") ||
            lower.endsWith("content://media/external") ||
            lower.endsWith("content://media/external/") ||
            lower.endsWith("content://media/external_primary") ||
            lower.endsWith("content://media/external_primary/")
    }

    /**
     * Computes the delay in milliseconds until the next library refresh should fire.
     * Returns `0L` if [MAX_COALESCE_MS] has already elapsed since [firstPendingAtMs].
     */
    fun nextDelayMs(nowMs: Long, firstPendingAtMs: Long): Long {
        if (firstPendingAtMs <= 0L) return DEBOUNCE_MS
        val elapsed = (nowMs - firstPendingAtMs).coerceAtLeast(0L)
        val remainingMax = MAX_COALESCE_MS - elapsed
        return if (remainingMax <= 0L) 0L else minOf(DEBOUNCE_MS, remainingMax)
    }
}

/**
 * Lifecycle-scoped MediaStore [ContentObserver] that automatically invalidates [VideoRepository]
 * and notifies the library UI whenever external videos or subtitle sidecars are added, renamed,
 * or deleted (`P1-LIBRARY-01`).
 */
class MediaLibraryObserver(
    context: Context,
    private val onLibraryChanged: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false
    private var firstPendingAtMs = 0L

    private val dispatchRefresh = Runnable {
        firstPendingAtMs = 0L
        VideoRepository.invalidate()
        onLibraryChanged()
    }

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            onChange(selfChange, null)
        }

        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (!MediaObserverDebouncePolicy.isRelevantUri(uri?.toString())) return
            val now = SystemClock.elapsedRealtime()
            if (firstPendingAtMs <= 0L) firstPendingAtMs = now
            val delayMs = MediaObserverDebouncePolicy.nextDelayMs(now, firstPendingAtMs)
            handler.removeCallbacks(dispatchRefresh)
            if (delayMs <= 0L) {
                handler.post(dispatchRefresh)
            } else {
                handler.postDelayed(dispatchRefresh, delayMs)
            }
        }
    }

    fun register() {
        if (registered) return
        val resolver = appContext.contentResolver
        val uris = linkedSetOf(
            VideoRepository.collectionUri(),
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external"),
        )
        var anyRegistered = false
        for (uri in uris) {
            val ok = runCatching {
                resolver.registerContentObserver(uri, true, observer)
            }.isSuccess
            if (ok) anyRegistered = true
        }
        registered = anyRegistered
    }

    fun unregister() {
        handler.removeCallbacks(dispatchRefresh)
        firstPendingAtMs = 0L
        if (!registered) return
        registered = false
        runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
    }
}
