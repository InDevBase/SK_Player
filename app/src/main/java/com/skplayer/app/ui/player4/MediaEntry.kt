package com.skplayer.app.ui.player4

import android.content.Context
import android.net.Uri

/**
 * One playable item in the 4.2 player.
 *
 * The prototype shipped three bundled assets; the real app plays whatever the library holds, an
 * external `ACTION_VIEW` URI, or a picked file. Everything the chrome needs about an item lives
 * here, so nothing below this type knows where the media came from.
 */
data class MediaEntry(
    /** Stable identity: the content/asset URI string. Used for resume history and sync offsets. */
    val key: String,
    val title: String,
    /** The stream the engine opens: `content://`, `file://`, `http(s)://` or `asset:///`. */
    val uri: String,
    val subtitleUri: String? = null,
    /** MIME type of [subtitleUri] when the source knows it (a sidecar content URI has no extension). */
    val subtitleMime: String? = null,
    /** One-line description for the share sheet and the properties sheet. */
    val description: String = "",
    /** Playable length when the source already knows it (MediaStore), else 0. */
    val knownDurationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val bucket: String? = null,
) {
    companion object {
        /** A bundled asset (used by the debug bridge and the JVM tests). */
        fun asset(
            assetPath: String,
            title: String,
            subtitle: String? = null,
            description: String = "",
        ) = MediaEntry(
            key = "asset:///$assetPath",
            title = title,
            uri = "asset:///$assetPath",
            subtitleUri = subtitle,
            description = description,
        )

        /** The three clips bundled with the preview build, in their original order. */
        fun demoEntries(): List<MediaEntry> = listOf(
            asset(
                "demo42/demo_16x9.mp4", "demo_16x9", "asset:///demo42/subs/demo.srt",
                "854 x 480 · 45 s · H.264 + AAC + SRT",
            ),
            asset(
                "demo42/demo_multitrack.mkv", "demo_multitrack",
                "asset:///demo42/subs/demo_multitrack.srt",
                "640 x 360 · 30 s · 2 audio tracks + embedded subtitle",
            ),
            asset("demo42/demo_4x3.mp4", "demo_4x3", null, "640 x 480 · 20 s · 4:3 source"),
        )

        /** A real library row. */
        /** String form, so the mapping is testable without an Android `Uri`. */
        fun of(
            uri: String,
            name: String,
            durationMs: Long = 0L,
            width: Int = 0,
            height: Int = 0,
            bucket: String? = null,
        ): MediaEntry = MediaEntry(
            key = uri,
            title = name,
            uri = uri,
            description = listOfNotNull(
                width.takeIf { it > 0 }?.let { w -> "$w x $height" },
                durationMs.takeIf { it > 0 }?.let { ms -> "${ms / 1000} s" },
                bucket,
            ).joinToString(" · "),
            knownDurationMs = durationMs,
            width = width,
            height = height,
            bucket = bucket,
        )

        /** A real library row from MediaStore, with its detected sidecar subtitle (if any). */
        fun of(
            video: com.skplayer.app.data.VideoItem,
            subtitle: com.skplayer.app.data.SubtitleSidecar? = null,
        ): MediaEntry = of(
            uri = video.uri.toString(),
            name = video.name,
            durationMs = video.durationMs,
            width = video.width,
            height = video.height,
            bucket = video.bucket,
        ).copy(
            subtitleUri = subtitle?.uri,
            subtitleMime = subtitle?.mime,
        )

        /** An external open (`ACTION_VIEW` / shared file). */
        fun ofUri(context: Context, uri: Uri, title: String? = null): MediaEntry {
            // A bare MediaStore id ("53") is not a title: prefer the real display name from the
            // provider, and only fall back to whatever the caller had.
            val named = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null, null, null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()?.takeIf { it.isNotBlank() }
            // G19-04: one provider query is enough; the same lookup ran twice before.
            // Sanitize untrusted provider DISPLAY_NAME / URL path segments before showing in UI.
            val raw = named ?: title ?: uri.lastPathSegment ?: "Video"
            val resolved = com.skplayer.app.data.UriSafety.safeLabel(raw, "Video")
            return MediaEntry(key = uri.toString(), title = resolved, uri = uri.toString())
        }
    }
}
