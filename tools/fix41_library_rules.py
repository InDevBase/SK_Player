"""Split the library's two resume rules into primitives so they are testable on the JVM.

`Uri.parse` is not available in a plain JVM unit test (the mockable android.jar returns null), so a
test that builds `VideoItem`s cannot run. The rules themselves need no Uri at all: whether a video
is "new" depends on its date and whether it has a resume point, and whether it belongs in Continue
watching depends on position, duration and timestamp. Those are now `LibraryRules`, used by
`LibraryDerived.compute` and tested with primitives.
"""

PATH = "app/src/main/java/com/skplayer/app/data/ResumeLookup.kt"
src = open(PATH).read()

old = '''        fun compute(
            videos: List<VideoItem>,
            lookup: ResumeLookup,
            nowMs: Long,
            newWindowMs: Long = NEW_WINDOW_MS,
        ): LibraryDerived {
            if (videos.isEmpty()) return LibraryDerived(emptySet(), emptyList())
            val cutoff = nowMs - newWindowMs
            val newIds = HashSet<Long>()
            val resumed = ArrayList<Pair<VideoItem, Long>>()
            videos.forEach { video ->
                val point = lookup.pointFor(video.uri.toString())
                if (video.dateAddedMs >= cutoff && point == null) newIds += video.id
                if (point != null &&
                    point.positionMs >= MIN_RESUME_MS &&
                    PlaybackHistory.shouldResume(point.positionMs, video.durationMs)
                ) {
                    resumed += video to point.updatedAtMs
                }
            }
            resumed.sortByDescending { it.second }
            return LibraryDerived(
                newIds = newIds,
                continueWatching = resumed.take(MAX_CONTINUE).map { it.first },
            )
        }'''

new = '''        fun compute(
            videos: List<VideoItem>,
            lookup: ResumeLookup,
            nowMs: Long,
            newWindowMs: Long = NEW_WINDOW_MS,
        ): LibraryDerived {
            if (videos.isEmpty()) return LibraryDerived(emptySet(), emptyList())
            val newIds = HashSet<Long>()
            val resumed = ArrayList<Pair<VideoItem, Long>>()
            videos.forEach { video ->
                val point = lookup.pointFor(video.uri.toString())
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
            )
        }'''

assert old in src
src = src.replace(old, new, 1)

rules = '''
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
'''

if "object LibraryRules" not in src:
    src = src.rstrip() + "\n" + rules

open(PATH, "w").write(src)
print("ok")
