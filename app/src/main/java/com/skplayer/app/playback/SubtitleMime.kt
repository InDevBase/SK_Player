package com.skplayer.app.playback

import androidx.media3.common.MimeTypes

/**
 * Subtitle MIME mapping for a side-loaded subtitle file.
 *
 * Pure so it is testable, and shared by every media-replacement path so an .ass
 * file is never labelled as SubRip depending on which screen loaded it (audit
 * item: inconsistent media replacement).
 */
object SubtitleMime {

    fun of(path: String?): String {
        val extension = path?.substringAfterLast('/')?.substringAfterLast('.')?.lowercase()
        return when (extension) {
            "vtt", "webvtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "dfxp", "xml" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}
