package com.skplayer.app.data

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.util.Locale

/**
 * Detects real subtitle sidecar files next to library videos (same relative folder and stem).
 *
 * The query is one batch pass off the main thread; failures degrade to "no sidecar known" so a
 * non-standard provider can never break the library. Matching is pure and unit-tested.
 */
/** One detected sidecar: its label, the MediaStore URI the player can open, and its MIME. */
data class SubtitleSidecar(val label: String, val uri: String, val mime: String)

/** A sidecar row from the provider: display name, folder and content URI. */
data class SidecarEntry(val name: String, val path: String?, val uri: String?)

data class SubtitleIndex(private val sidecars: Map<String, SubtitleSidecar>) {

    fun sidecarFor(relativePath: String?, videoName: String): SubtitleSidecar? {
        val stem = stemOf(videoName) ?: return null
        return sidecars[key(relativePath, stem)]?.takeIf { it.uri.isNotBlank() }
    }

    fun sidecarFor(video: VideoItem): SubtitleSidecar? = sidecarFor(video.relativePath, video.name)

    fun labelFor(relativePath: String?, videoName: String): String? {
        val stem = stemOf(videoName) ?: return null
        return sidecars[key(relativePath, stem)]?.label
    }

    fun labelFor(video: VideoItem): String? = labelFor(video.relativePath, video.name)

    companion object {
        val EMPTY = SubtitleIndex(emptyMap())

        fun mimeOfLabel(label: String): String = when (label) {
            "VTT" -> "text/vtt"
            "ASS" -> "text/x-ssa"
            else -> "application/x-subrip"
        }

        fun labelOfFileName(fileName: String): String? = when (extension(fileName)) {
            "srt" -> "SRT"
            "vtt" -> "VTT"
            "ass", "ssa" -> "ASS"
            else -> null
        }

        fun extension(name: String): String =
            name.substringAfterLast('.', "").lowercase(Locale.ROOT)

        fun stemOf(name: String): String? {
            val dot = name.lastIndexOf('.')
            val stem = if (dot > 0) name.substring(0, dot) else name
            return stem.trim().takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        }

        fun normalizeFolder(path: String?): String {
            if (path.isNullOrBlank()) return ""
            return path.replace('\\', '/').trim('/').lowercase(Locale.ROOT)
        }

        fun key(relativePath: String?, stem: String): String =
            "${normalizeFolder(relativePath)}|$stem"

        /** Pure index build from (displayName, relativePath/dataPath) pairs (labels only). */
        fun fromFiles(files: List<Pair<String, String?>>): SubtitleIndex =
            fromEntries(files.map { SidecarEntry(it.first, it.second, null) })

        /** Pure index build carrying the openable sidecar URI for each match. */
        fun fromEntries(entries: List<SidecarEntry>): SubtitleIndex {
            val sidecars = HashMap<String, SubtitleSidecar>()
            // Prefer SRT when multiple sidecars share a stem.
            val priority = mapOf("SRT" to 3, "VTT" to 2, "ASS" to 1)
            entries.forEach { entry ->
                val label = labelOfFileName(entry.name) ?: return@forEach
                val stem = stemOf(entry.name) ?: return@forEach
                val k = key(entry.path, stem)
                val existing = sidecars[k]
                if (existing == null || priority.getValue(label) > priority.getValue(existing.label)) {
                    sidecars[k] = SubtitleSidecar(
                        label = label,
                        uri = entry.uri.orEmpty(),
                        mime = mimeOfLabel(label),
                    )
                }
            }
            return SubtitleIndex(sidecars)
        }
    }
}

object SubtitleSidecars {
    private const val MAX_FILES = 2000

    /** One MediaStore.Files pass; returns EMPTY on any provider failure. */
    fun load(context: Context): SubtitleIndex {
        val resolver = context.applicationContext.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.MediaColumns.DISPLAY_NAME,
            pathColumn,
            MediaStore.MediaColumns._ID,
        )
        val nameCol = MediaStore.MediaColumns.DISPLAY_NAME
        val idCol = MediaStore.MediaColumns._ID
        val selection = "LOWER($nameCol) LIKE '%.srt' OR LOWER($nameCol) LIKE '%.vtt' " +
            "OR LOWER($nameCol) LIKE '%.ass' OR LOWER($nameCol) LIKE '%.ssa'"
        return runCatching {
            val files = ArrayList<SidecarEntry>()
            resolver.query(collection, projection, selection, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(nameCol)
                val pathIdx = cursor.getColumnIndex(pathColumn)
                val idIdx = cursor.getColumnIndex(idCol)
                if (nameIdx < 0) return@use
                while (cursor.moveToNext() && files.size < MAX_FILES) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val rawPath = if (pathIdx >= 0 && !cursor.isNull(pathIdx)) cursor.getString(pathIdx) else null
                    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath
                    } else {
                        rawPath?.substringBeforeLast('/', "")
                    }
                    val contentUri = if (idIdx >= 0 && !cursor.isNull(idIdx)) {
                        android.content.ContentUris.withAppendedId(collection, cursor.getLong(idIdx)).toString()
                    } else {
                        null
                    }
                    files.add(SidecarEntry(name, folder, contentUri))
                }
            }
            SubtitleIndex.fromEntries(files)
        }.getOrDefault(SubtitleIndex.EMPTY)
    }
}
