package com.skplayer.app.data

import android.net.Uri

/**
 * A read-only view of every stored resume point (audit 4.1, session 32).
 *
 * The library used to answer "has this video been started?" by calling
 * [PlaybackHistory.resumePoint] once **per video**, from a `remember` block that runs on the
 * composition thread. Each call did two SHA-256 digests of the URI and three
 * SharedPreferences reads (`h_…`, `ht_…`, plus the legacy fallback), and the legacy fallback
 * could even *write* preferences. A 5,000-video library therefore did ~10,000 digests and
 * ~15,000 preference lookups on the UI thread every time the list changed.
 *
 * This snapshot is built once, off the UI thread, straight from the preference map — no
 * per-URI hashing while reading. Lookups still hash the URI, but they now happen once per
 * video in a background pass instead of three times on the main thread.
 */
class ResumeLookup(private val byKey: Map<String, ResumePoint>) {

    /** The resume point for [uriString], or null when the video was never played. */
    fun pointFor(uriString: String): ResumePoint? = byKey[HistoryKeys.key(uriString)]

    fun pointFor(uri: Uri): ResumePoint? = pointFor(uri.toString())

    val size: Int get() = byKey.size

    companion object {
        val EMPTY = ResumeLookup(emptyMap())

        /**
         * Builds the snapshot from an already-loaded preference map (pure, unit-tested): a
         * position entry `h_x` is paired with its timestamp `ht_x`, and legacy `pos_`/`ts_`
         * entries are ignored here because [PlaybackHistory.resumePoint] still migrates them
         * for the single video the player opens.
         */
        fun fromEntries(entries: Map<String, *>): ResumeLookup {
            val out = HashMap<String, ResumePoint>()
            entries.forEach { (key, value) ->
                if (!HistoryKeys.isPositionKey(key)) return@forEach
                val position = (value as? Long) ?: return@forEach
                if (position <= 0L) return@forEach
                val stampKey = HistoryKeys.TIMESTAMP_PREFIX + key.removePrefix(HistoryKeys.PREFIX)
                val stamp = (entries[stampKey] as? Long) ?: 0L
                out[key] = ResumePoint(position, stamp)
            }
            return ResumeLookup(out)
        }
    }
}

/**
 * The two library lists that depend on resume history, computed in one background pass.
 *
 * Pure so the rules are testable without a device:
 * - [newIds] are the videos added inside the "new" window that have never been started.
 * - [continueWatching] is the most recently resumed, unfinished list, newest first.
 */
data class LibraryDerived(
    val newIds: Set<Long>,
    val continueWatching: List<VideoItem>,
    /** Resume points precomputed in the background pass, keyed by [VideoItem.id]. */
    val resumes: Map<Long, ResumePoint> = emptyMap(),
) {
    companion object {
        /** How recently a file must have been added to count as new. */
        const val NEW_WINDOW_MS = 7L * 24 * 60 * 60 * 1000

        /** A resume point under this is "opened", not "in progress". */
        const val MIN_RESUME_MS = 5_000L

        /** The Continue-watching rail is bounded; it is a shortcut, not a library view. */
        const val MAX_CONTINUE = 20

        /** Pure resume-point precomputation, unit-testable without Android Uri. */
        fun resumePointsFor(
            identities: List<Pair<Long, String>>,
            lookup: ResumeLookup,
        ): Map<Long, ResumePoint> {
            val out = HashMap<Long, ResumePoint>(identities.size)
            identities.forEach { (id, uri) ->
                lookup.pointFor(uri)?.let { out[id] = it }
            }
            return out
        }

        fun compute(
            videos: List<VideoItem>,
            lookup: ResumeLookup,
            nowMs: Long,
            newWindowMs: Long = NEW_WINDOW_MS,
        ): LibraryDerived {
            if (videos.isEmpty()) return LibraryDerived(emptySet(), emptyList())
            val newIds = HashSet<Long>()
            val resumed = ArrayList<Pair<VideoItem, Long>>()
            val resumes = resumePointsFor(
                videos.map { it.id to it.uri.toString() },
                lookup,
            )
            videos.forEach { video ->
                val point = resumes[video.id]
                if (LibraryRules.isNew(video.dateAddedMs, point != null, nowMs, newWindowMs)) {
                    newIds += video.id
                }
                if (point != null &&
                    LibraryRules.isContinueWatching(
                        point.positionMs,
                        video.durationMs,
                        point.updatedAtMs,
                    )
                ) {
                    resumed += video to point.updatedAtMs
                }
            }
            resumed.sortByDescending { it.second }
            return LibraryDerived(
                newIds = newIds,
                continueWatching = resumed.take(MAX_CONTINUE).map { it.first },
                resumes = resumes,
            )
        }
    }
}

/**
 * The library's two resume-based rules, as primitives (audit 4.1, session 32).
 *
 * Split out so they can be tested without an Android `Uri`, and so the rule and the batching that
 * applies it cannot drift apart.
 */
object LibraryRules {

    /** A video is "new" when it arrived inside the window and has never been started. */
    fun isNew(
        dateAddedMs: Long,
        hasResumePoint: Boolean,
        nowMs: Long,
        newWindowMs: Long = LibraryDerived.NEW_WINDOW_MS,
    ): Boolean = !hasResumePoint && dateAddedMs >= (nowMs - newWindowMs)

    /**
     * Continue watching needs a real start (not a stray tap) and a timeline that is not near the
     * end - a finished video restarts from the beginning instead of resuming into the credits.
     */
    fun isContinueWatching(positionMs: Long, durationMs: Long, updatedAtMs: Long): Boolean =
        positionMs >= LibraryDerived.MIN_RESUME_MS &&
            PlaybackHistory.shouldResume(positionMs, durationMs) &&
            updatedAtMs >= 0L
}
