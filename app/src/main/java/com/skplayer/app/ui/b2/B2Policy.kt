package com.skplayer.app.ui.b2

import com.skplayer.app.data.FolderIdentity
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.ResumePoint
import com.skplayer.app.data.VideoItem
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.sortVideos
import com.skplayer.app.ui.player4.Player4Prefs
import java.util.Locale
import kotlin.math.roundToInt

/** The final B2 list layout options. */
enum class B2ViewMode { GRID, LIST }

/** A folder group derived from the real MediaStore rows, never mock data. */
data class B2Folder(
    val key: String,
    val name: String,
    val videos: List<VideoItem>,
    val cover: VideoItem?,
    val count: Int,
    val totalBytes: Long,
    val newestMs: Long,
    val oldestMs: Long,
    val totalDurationMs: Long,
)

/** Pure B2 library rules: groups, search, formatting and validation, all JVM-testable. */
object B2LibraryPolicy {

    fun sortLabel(sort: LibrarySort): String = when (sort) {
        LibrarySort.NAME -> "Name A–Z"
        else -> sort.label
    }

    fun folderKey(video: VideoItem): String = FolderIdentity.key(video)

    fun folderName(key: String, videos: List<VideoItem>): String {
        if (key == FolderIdentity.UNCATEGORIZED_KEY) return "Uncategorized"
        return videos.firstOrNull { folderKey(it) == key }?.bucket
            ?.takeIf { it.isNotBlank() }
            ?: key.substringAfter(':').ifBlank { "Folder" }
    }

    /** All folders (including hidden ones) with real counts/sizes/dates. */
    fun allFolders(videos: List<VideoItem>, sort: LibrarySort): List<B2Folder> {
        val grouped = videos.groupBy { folderKey(it) }
        val folders = grouped.map { (key, items) ->
            val ordered = sortVideos(items, sort)
            B2Folder(
                key = key,
                name = folderName(key, items),
                videos = ordered,
                cover = ordered.firstOrNull(),
                count = ordered.size,
                totalBytes = ordered.sumOf { it.sizeBytes },
                newestMs = ordered.maxOfOrNull { it.dateAddedMs } ?: 0L,
                oldestMs = ordered.minOfOrNull { it.dateAddedMs } ?: 0L,
                totalDurationMs = ordered.sumOf { it.durationMs },
            )
        }
        return sortFolders(folders, sort)
    }

    fun sortFolders(folders: List<B2Folder>, sort: LibrarySort): List<B2Folder> = when (sort) {
        LibrarySort.NEWEST -> folders.sortedWith(
            compareByDescending<B2Folder> { it.newestMs }.thenBy { it.name.lowercase(Locale.ROOT) }
        )
        LibrarySort.OLDEST -> folders.sortedWith(
            compareBy<B2Folder> { it.oldestMs }.thenBy { it.name.lowercase(Locale.ROOT) }
        )
        LibrarySort.NAME -> folders.sortedBy { it.name.lowercase(Locale.ROOT) }
        LibrarySort.LARGEST -> folders.sortedByDescending { it.totalBytes }
        LibrarySort.LONGEST -> folders.sortedByDescending { it.totalDurationMs }
    }

    fun visibleFolders(
        videos: List<VideoItem>,
        hiddenKeys: Set<String>,
        sort: LibrarySort,
    ): List<B2Folder> = allFolders(videos, sort).filter { it.key !in hiddenKeys }

    fun hiddenFolders(
        videos: List<VideoItem>,
        hiddenKeys: Set<String>,
        sort: LibrarySort,
    ): List<B2Folder> = allFolders(videos, sort).filter { it.key in hiddenKeys }

    fun videosInFolder(videos: List<VideoItem>, key: String, sort: LibrarySort): List<VideoItem> =
        sortVideos(videos.filter { folderKey(it) == key }, sort)

    /** Pure eligibility & ordering rule for Continue Watching (JVM-testable without android.net.Uri). */
    data class ContinueCandidate(
        val id: Long,
        val folderKey: String,
        val positionMs: Long,
        val durationMs: Long,
        val updatedAtMs: Long,
    )

    fun isContinueWatchingEligible(positionMs: Long, durationMs: Long): Boolean =
        positionMs >= Player4Prefs.RESUME_MIN_MS &&
            (durationMs <= 0L || PlaybackHistory.shouldResume(positionMs, durationMs))

    fun selectContinueWatchingIds(
        candidates: List<ContinueCandidate>,
        hiddenKeys: Set<String>,
        limit: Int = 5,
    ): List<Long> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        return candidates
            .filter { it.folderKey !in hiddenKeys && isContinueWatchingEligible(it.positionMs, it.durationMs) }
            .sortedByDescending { it.updatedAtMs }
            .take(limit)
            .map { it.id }
    }

    /**
     * Visible, unfinished videos with a meaningful saved position (>= 5s), ordered most recently
     * watched first for the Home Continue Watching strip (UX-13). Never leaks hidden folders.
     */
    fun continueWatching(
        videos: List<VideoItem>,
        hiddenKeys: Set<String>,
        resumes: Map<Long, ResumePoint>,
        limit: Int = 5,
    ): List<Pair<VideoItem, ResumePoint>> {
        if (videos.isEmpty() || resumes.isEmpty() || limit <= 0) return emptyList()
        val byId = videos.associateBy { it.id }
        val candidates = videos.mapNotNull { video ->
            val point = resumes[video.id] ?: return@mapNotNull null
            ContinueCandidate(
                id = video.id,
                folderKey = folderKey(video),
                positionMs = point.positionMs,
                durationMs = video.durationMs,
                updatedAtMs = point.updatedAtMs,
            )
        }
        return selectContinueWatchingIds(candidates, hiddenKeys, limit).mapNotNull { id ->
            val video = byId[id] ?: return@mapNotNull null
            val point = resumes[id] ?: return@mapNotNull null
            video to point
        }
    }

    /** Offline library search that never leaks videos from hidden folders. */
    fun search(
        videos: List<VideoItem>,
        hiddenKeys: Set<String>,
        query: String,
        sort: LibrarySort,
        subtitles: Map<Long, String> = emptyMap(),
    ): List<VideoItem> {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return emptyList()
        val visible = FolderIdentity.visibleVideos(videos, hiddenKeys)
        val matches = visible.filter { video ->
            val haystack = buildList {
                add(video.name)
                add(video.bucket.orEmpty())
                add(resolutionLabel(video).orEmpty())
                add(subtitles[video.id].orEmpty())
            }.joinToString(" ").lowercase(Locale.ROOT)
            haystack.contains(needle)
        }
        return sortVideos(matches, sort)
    }

    /** Short resolution label from real MediaStore width/height, or null when unknown. */
    fun resolutionLabel(video: VideoItem): String? {
        val w = video.width
        val h = video.height
        if (w <= 0 || h <= 0) return null
        val short = minOf(w, h)
        return when {
            short >= 2160 -> "4K"
            short >= 1440 -> "1440p"
            short >= 1080 -> "1080p"
            short >= 720 -> "720p"
            short >= 480 -> "480p"
            short >= 360 -> "360p"
            else -> "${short}p"
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0L) / 1000L
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit++
        }
        return if (unit == 0) {
            "$bytes B"
        } else {
            val rounded = (value * 10).roundToInt() / 10.0
            if (rounded >= 10.0) "${rounded.roundToInt()} ${units[unit]}" else String.format(Locale.US, "%.1f %s", rounded, units[unit])
        }
    }

    fun formatCount(count: Int): String = if (count == 1) "1 video" else "$count videos"

    fun formatDate(ms: Long): String {
        if (ms <= 0L) return "Unknown"
        return java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.util.Date(ms))
    }

    fun formatRelative(lastPlayedAt: Long, nowMs: Long): String {
        if (lastPlayedAt <= 0L) return "Saved favourite"
        val delta = (nowMs - lastPlayedAt).coerceAtLeast(0L)
        val minutes = delta / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1L -> "Just now"
            minutes < 60L -> "$minutes min ago"
            hours < 24L -> "${hours}h ago"
            days == 1L -> "Yesterday"
            else -> "${days}d ago"
        }
    }

    /** One line of real metadata for a media row. */
    fun videoMeta(
        video: VideoItem,
        subtitleLabel: String?,
        folderName: String? = null,
    ): String {
        val parts = buildList {
            resolutionLabel(video)?.let { add(it) }
            subtitleLabel?.let { add("CC $it") }
            if (video.sizeBytes > 0L) add(formatBytes(video.sizeBytes))
            if (folderName != null) add(folderName)
        }
        return parts.joinToString(" · ").ifBlank { "Video" }
    }

    /** Name validation before sending a rename to MediaStore. */
    fun renameError(newName: String): String? {
        val trimmed = newName.trim()
        return when {
            trimmed.isEmpty() -> "Name cannot be empty"
            trimmed == "." || trimmed == ".." -> "That name cannot be used"
            trimmed.length > 200 -> "Name is too long"
            trimmed.any { it == '/' || it == '\\' || it == '\u0000' } -> "Name can't contain / or \\"
            else -> null
        }
    }
}
