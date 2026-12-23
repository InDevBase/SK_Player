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
data class SubtitleIndex(private val labels: Map<String, String>) {

    fun labelFor(relativePath: String?, videoName: String): String? {
        val stem = stemOf(videoName) ?: return null
        return labels[key(relativePath, stem)]
    }

    fun labelFor(video: VideoItem): String? = labelFor(video.relativePath, video.name)

    companion object {
        val EMPTY = SubtitleIndex(emptyMap())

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

        /** Pure index build from (displayName, relativePath/dataPath) pairs. */
        fun fromFiles(files: List<Pair<String, String?>>): SubtitleIndex {
            val labels = HashMap<String, String>()
            // Prefer SRT when multiple sidecars share a stem.
            val priority = mapOf("SRT" to 3, "VTT" to 2, "ASS" to 1)
            files.forEach { (name, path) ->
                val label = labelOfFileName(name) ?: return@forEach
                val stem = stemOf(name) ?: return@forEach
                val k = key(path, stem)
                val existing = labels[k]
                if (existing == null || priority.getValue(label) > priority.getValue(existing)) {
                    labels[k] = label
                }
            }
            return SubtitleIndex(labels)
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
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, pathColumn)
        val nameCol = MediaStore.MediaColumns.DISPLAY_NAME
        val selection = "LOWER($nameCol) LIKE '%.srt' OR LOWER($nameCol) LIKE '%.vtt' " +
            "OR LOWER($nameCol) LIKE '%.ass' OR LOWER($nameCol) LIKE '%.ssa'"
        return runCatching {
            val files = ArrayList<Pair<String, String?>>()
            resolver.query(collection, projection, selection, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(nameCol)
                val pathIdx = cursor.getColumnIndex(pathColumn)
                if (nameIdx < 0) return@use
                while (cursor.moveToNext() && files.size < MAX_FILES) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val rawPath = if (pathIdx >= 0 && !cursor.isNull(pathIdx)) cursor.getString(pathIdx) else null
                    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath
                    } else {
                        rawPath?.substringBeforeLast('/', "")
                    }
                    files.add(name to folder)
                }
            }
            SubtitleIndex.fromFiles(files)
        }.getOrDefault(SubtitleIndex.EMPTY)
    }
}
