package com.skplayer.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.MimeTypes

/** Resolved MIME type and display label for a user-picked external subtitle. */
data class ExternalSubtitle(
    val mimeType: String,
    val label: String,
)

/**
 * MIME resolution for external subtitles.
 *
 * A content URI from Android's DocumentsUI often has no usable file extension:
 * for example the Downloads provider returns
 * `content://com.android.providers.downloads.documents/document/msf%3A48`
 * and reports MIME `application/octet-stream`. Choosing the parser from the URI
 * extension alone therefore silently fed WebVTT/ASS files to the SubRip parser.
 *
 * Resolution order: display name extension, URI hint extension, provider MIME,
 * light content sniffing, then the historical SubRip fallback. All pure rules
 * are kept here so they can be unit tested on the JVM.
 */
object SubtitleMime {
    fun infer(
        displayName: String?,
        uriHint: String?,
        resolverMime: String?,
    ): String? {
        extensionMime(displayName)?.let { return it }
        extensionMime(uriHint)?.let { return it }
        mimeToSubtitle(resolverMime)?.let { return it }
        return null
    }

    fun sniff(prefix: ByteArray?): String? {
        if (prefix == null || prefix.isEmpty()) return null
        val text = String(prefix, Charsets.UTF_8).removePrefix("\uFEFF").trimStart()
        return when {
            text.startsWith("WEBVTT", ignoreCase = true) -> MimeTypes.TEXT_VTT
            text.startsWith("[Script Info]", ignoreCase = true) ||
                text.contains("\nDialogue:", ignoreCase = true) ||
                text.startsWith("Dialogue:", ignoreCase = true) -> MimeTypes.TEXT_SSA
            else -> null
        }
    }

    private fun extensionMime(value: String?): String? {
        val name = value
            ?.trim()
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.lowercase()
            ?: return null
        val dot = name.lastIndexOf('.')
        if (dot < 0 || dot == name.lastIndex) return null
        val extension = name.substring(dot + 1)
        return when (extension) {
            "vtt", "webvtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            else -> null
        }
    }

    private fun mimeToSubtitle(value: String?): String? {
        val mime = value?.trim()?.lowercase()?.substringBefore(';') ?: return null
        return when (mime) {
            MimeTypes.TEXT_VTT, "text/webvtt", MimeTypes.APPLICATION_MP4VTT -> MimeTypes.TEXT_VTT
            MimeTypes.TEXT_SSA, "text/x-ass", "application/x-ass",
            "application/x-ssa" -> MimeTypes.TEXT_SSA
            MimeTypes.APPLICATION_SUBRIP, "text/srt", "text/x-srt" ->
                MimeTypes.APPLICATION_SUBRIP
            else -> null
        }
    }
}

/**
 * Resolves the display name, MIME type and safe label of an external subtitle on
 * an IO thread. The provider MIME is queried first; if it is unhelpful (the
 * Downloads provider reports `application/octet-stream` even for WebVTT) the
 * display name is used, then the first bytes of the file.
 */
fun resolveExternalSubtitle(context: Context, uri: Uri): ExternalSubtitle {
    val resolver = context.contentResolver
    val displayName = if (uri.scheme == "file") {
        uri.lastPathSegment?.substringAfterLast('/')
    } else {
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst() && cursor.columnCount > 0) cursor.getString(0) else null
            }
        }.getOrNull()
    }
    val resolverMime = runCatching { resolver.getType(uri) }.getOrNull()
    var mime = SubtitleMime.infer(displayName, uri.toString(), resolverMime)
    if (mime == null) {
        val prefix = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArray(128)
                val read = stream.read(buffer)
                if (read > 0) buffer.copyOf(read) else null
            }
        }.getOrNull()
        mime = SubtitleMime.sniff(prefix)
    }
    val label = UriSafety.safeLabel(
        displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.contains('.') },
        "Subtitle",
    )
    return ExternalSubtitle(
        mimeType = mime ?: MimeTypes.APPLICATION_SUBRIP,
        label = label,
    )
}
