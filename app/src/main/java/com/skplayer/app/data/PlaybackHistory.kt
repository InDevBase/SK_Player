package com.skplayer.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.edit

data class ResumePoint(
    val positionMs: Long,
    val updatedAtMs: Long,
)

/**
 * Playback positions, keyed by a hashed identifier (never the raw URI).
 * Legacy `pos_<uri>` / `ts_<uri>` entries are migrated on first read.
 */
/**
 * History retention: positions are kept for the most recently played items
 * only. Bounded storage means a long-lived install cannot accumulate an
 * unbounded preference file.
 */
object HistoryRetention {

    /** Timestamp keys of the records that fall outside the newest [limit]. */
    fun keysToPrune(timestamps: Map<String, Long>, limit: Int): Set<String> {
        if (limit < 0 || timestamps.size <= limit) return emptySet()
        return timestamps.entries
            .sortedByDescending { it.value }
            .drop(limit)
            .map { it.key }
            .toSet()
    }

    /** `ht_abc` -> `h_abc`, so the paired position record is removed too. */
    fun positionKeyFor(timestampKey: String): String =
        if (timestampKey.startsWith(HistoryKeys.TIMESTAMP_PREFIX)) {
            HistoryKeys.PREFIX + timestampKey.removePrefix(HistoryKeys.TIMESTAMP_PREFIX)
        } else {
            timestampKey
        }
}

object PlaybackHistory {

    private const val PREFS = "sk_positions"

    /** Keep this many resume/watched records; older ones are pruned on scan. */
    const val MAX_RECORDS = 500

    /** A resume point this close to the end counts as finished (BUG11). */
    const val COMPLETED_TAIL_MS = 3_000L

    /**
     * BUG11: resuming two seconds before the credits is not a resume, it is an
     * immediate `ENDED`. Finished videos restart from the beginning instead.
     */
    fun shouldResume(positionMs: Long, durationMs: Long): Boolean =
        positionMs > 0L && (durationMs <= 0L || positionMs < durationMs - COMPLETED_TAIL_MS)

    fun resumeStartMs(savedPositionMs: Long, durationMs: Long): Long =
        if (shouldResume(savedPositionMs, durationMs)) savedPositionMs else 0L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, uri: Uri, positionMs: Long) {
        if (positionMs <= 0L) return
        save(context, uri.toString(), positionMs)
    }

    fun save(context: Context, uriString: String, positionMs: Long) {
        if (positionMs <= 0L) return
        prefs(context).edit {
            putLong(HistoryKeys.key(uriString), positionMs)
            putLong(HistoryKeys.timestampKey(uriString), System.currentTimeMillis())
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }
    }

    /**
     * Every resume point at once, loaded from the preference map (audit 4.1, session 32).
     *
     * Called off the UI thread by the library; it performs **no** per-URI hashing while reading,
     * unlike [resumePoint], which the library used to call once per video on the composition
     * thread.
     */
    fun snapshot(context: Context): ResumeLookup =
        ResumeLookup.fromEntries(prefs(context).all.orEmpty())

    /**
     * R03: a finished video keeps a durable "watched" record instead of being
     * deleted from history. The library needs that record to show the watched
     * mark after a restart, while [shouldResume] still refuses to resume into
     * the credits.
     */
    fun markCompleted(context: Context, uriString: String, durationMs: Long) {
        if (durationMs <= 0L) {
            clear(context, uriString)
            return
        }
        save(context, uriString, durationMs)
    }

    /** True when the stored record says the video was watched to the end. */
    fun isCompleted(context: Context, uriString: String, durationMs: Long): Boolean {
        val record = resumePoint(context, uriString) ?: return false
        return !shouldResume(record.positionMs, durationMs)
    }

    fun resumePoint(context: Context, uri: Uri): ResumePoint? =
        resumePoint(context, uri.toString())

    fun resumePoint(context: Context, uriString: String): ResumePoint? {
        val p = prefs(context)
        val key = HistoryKeys.key(uriString)
        val position = p.getLong(key, 0L)
        if (position > 0L) {
            return ResumePoint(position, p.getLong(HistoryKeys.timestampKey(uriString), 0L))
        }
        // One-time backward-compatible migration from 3.4 and older.
        val legacy = p.getLong(HistoryKeys.legacyPositionKey(uriString), 0L)
        if (legacy <= 0L) return null
        val stamp = p.getLong(HistoryKeys.legacyTimestampKey(uriString), 0L)
        p.edit {
            putLong(key, legacy)
            putLong(HistoryKeys.timestampKey(uriString), stamp)
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }
        return ResumePoint(legacy, stamp)
    }

    fun clear(context: Context, uri: Uri) {
        clear(context, uri.toString())
    }

    fun clear(context: Context, uriString: String) {
        prefs(context).edit {
            remove(HistoryKeys.key(uriString))
            remove(HistoryKeys.timestampKey(uriString))
            remove(HistoryKeys.legacyPositionKey(uriString))
            remove(HistoryKeys.legacyTimestampKey(uriString))
        }
    }

    /** Drops the oldest records beyond [limit]; safe to call from the IO scan. */
    fun prune(context: Context, limit: Int = MAX_RECORDS) {
        val preferences = prefs(context)
        val timestamps = preferences.all.entries
            .filter { it.key.startsWith(HistoryKeys.TIMESTAMP_PREFIX) && it.value is Long }
            .associate { it.key to it.value as Long }
        val stale = HistoryRetention.keysToPrune(timestamps, limit)
        if (stale.isEmpty()) return
        preferences.edit {
            stale.forEach { timestampKey ->
                remove(timestampKey)
                remove(HistoryRetention.positionKeyFor(timestampKey))
            }
        }
    }

    /** P3-050: user-initiated removal of all resume data. */
    fun clearAll(context: Context) {
        prefs(context).edit { clear() }
    }

    fun progress(context: Context, video: VideoItem): Float {
        val resume = resumePoint(context, video.uri) ?: return 0f
        if (video.durationMs <= 0L) return 0f
        return (resume.positionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)
    }

    /** Videos started but not finished, most recently played first. */
    fun continueWatching(context: Context, videos: List<VideoItem>): List<VideoItem> {
        return videos.mapNotNull { video ->
            val resume = resumePoint(context, video.uri) ?: return@mapNotNull null
            val duration = video.durationMs
            val unfinished = shouldResume(resume.positionMs, duration)
            if (resume.positionMs < 5_000L || !unfinished) return@mapNotNull null
            video to resume.updatedAtMs
        }
            .sortedByDescending { it.second }
            .take(20)
            .map { it.first }
    }
}
