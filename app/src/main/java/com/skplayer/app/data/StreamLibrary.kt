package com.skplayer.app.data

import android.content.Context
import androidx.core.content.edit
import com.skplayer.app.StreamLinks
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/** A real network stream the user played, validated and persisted locally. */
data class StreamEntry(
    val url: String,
    val title: String,
    val host: String,
    val kind: String,
    val favourite: Boolean = false,
    val lastPlayedAt: Long = 0L,
)

/** Pure stream history/favourites rules, JVM-testable and independent of Android storage. */
object StreamLibrary {
    const val MAX_RECENTS = 12

    data class Parsed(val url: String, val title: String, val host: String, val kind: String)

    /** Validates with the existing central link policy and derives display fields. */
    fun parse(raw: String): Result<Parsed> {
        val check = StreamLinks.validate(raw)
        if (check.error != null || check.url == null) {
            return Result.failure(IllegalArgumentException(check.error ?: "Invalid link"))
        }
        val url = check.url
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host?.takeIf { it.isNotBlank() } ?: "Stream"
        val rawTitle = uri?.path?.substringAfterLast('/', "")
            ?.takeIf { it.isNotBlank() }
            ?.let { UriSafety.sanitize(it) }
            ?.takeIf { it.isNotBlank() }
            ?: host
        val scheme = uri?.scheme?.lowercase(Locale.ROOT)
        val path = uri?.path.orEmpty().lowercase(Locale.ROOT)
        val kind = when {
            scheme == "rtsp" -> "RTSP"
            path.endsWith(".m3u8") || path.endsWith(".m3u") -> "HLS"
            path.endsWith(".mpd") -> "DASH"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "MP4"
            path.endsWith(".webm") -> "WebM"
            path.endsWith(".mkv") -> "MKV"
            path.endsWith(".mov") -> "MOV"
            else -> "Direct"
        }
        return Result.success(Parsed(url, rawTitle, host, kind))
    }

    fun recents(entries: List<StreamEntry>): List<StreamEntry> =
        entries.filter { it.lastPlayedAt > 0L }
            .sortedByDescending { it.lastPlayedAt }
            .take(MAX_RECENTS)

    fun favourites(entries: List<StreamEntry>): List<StreamEntry> =
        entries.filter { it.favourite }.sortedBy { it.title.lowercase(Locale.ROOT) }

    /** Adds/updates the stream as the most recent one, keeping its favourite flag. */
    fun recordPlayed(entries: List<StreamEntry>, parsed: Parsed, nowMs: Long): List<StreamEntry> {
        val existing = entries.firstOrNull { it.url == parsed.url }
        val updated = StreamEntry(
            url = parsed.url,
            title = parsed.title,
            host = parsed.host,
            kind = parsed.kind,
            favourite = existing?.favourite ?: false,
            lastPlayedAt = nowMs,
        )
        val rest = entries.filterNot { it.url == parsed.url }
        return prune(listOf(updated) + rest)
    }

    fun toggleFavourite(entries: List<StreamEntry>, url: String): List<StreamEntry> {
        val updated = entries.map {
            if (it.url == url) it.copy(favourite = !it.favourite) else it
        }
        return prune(updated)
    }

    /** Removes one stream from recent history; a favourite-only entry stays in favourites. */
    fun removeRecent(entries: List<StreamEntry>, url: String): List<StreamEntry> = prune(
        entries.mapNotNull { entry ->
            if (entry.url != url) entry
            else if (entry.favourite) entry.copy(lastPlayedAt = 0L) else null
        }
    )

    /** Clears recent history; favourites are preserved. */
    fun clearRecents(entries: List<StreamEntry>): List<StreamEntry> = prune(
        entries.mapNotNull { entry ->
            if (entry.favourite) entry.copy(lastPlayedAt = 0L) else null
        }
    )

    /** Keeps storage bounded: favourites plus the newest [MAX_RECENTS] recents. */
    fun prune(entries: List<StreamEntry>): List<StreamEntry> {
        val recentUrls = recents(entries).map { it.url }.toSet()
        return entries.filter { it.favourite || it.url in recentUrls }
    }
}

/** JSON persistence for [StreamEntry] in app-private SharedPreferences. */
class StreamStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sk_b2_streams", Context.MODE_PRIVATE)

    fun load(): List<StreamEntry> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val out = ArrayList<StreamEntry>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                val check = StreamLinks.validate(url)
                if (check.error != null || check.url == null) continue
                val parsed = StreamLibrary.parse(check.url).getOrNull() ?: continue
                out.add(
                    StreamEntry(
                        url = parsed.url,
                        title = obj.optString("title").takeIf { it.isNotBlank() } ?: parsed.title,
                        host = obj.optString("host").takeIf { it.isNotBlank() } ?: parsed.host,
                        kind = obj.optString("kind").takeIf { it.isNotBlank() } ?: parsed.kind,
                        favourite = obj.optBoolean("favourite", false),
                        lastPlayedAt = obj.optLong("lastPlayedAt", 0L).coerceAtLeast(0L),
                    )
                )
            }
            StreamLibrary.prune(out)
        }.getOrDefault(emptyList())
    }

    fun save(entries: List<StreamEntry>) {
        val array = JSONArray()
        StreamLibrary.prune(entries).forEach { entry ->
            array.put(
                JSONObject()
                    .put("url", entry.url)
                    .put("title", entry.title)
                    .put("host", entry.host)
                    .put("kind", entry.kind)
                    .put("favourite", entry.favourite)
                    .put("lastPlayedAt", entry.lastPlayedAt)
            )
        }
        prefs.edit { putString(KEY, array.toString()) }
    }

    private companion object {
        const val KEY = "entries"
    }
}
