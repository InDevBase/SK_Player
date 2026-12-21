package com.skplayer.app

import androidx.media3.common.MimeTypes
import com.skplayer.app.data.SubtitleMime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Regression tests for external subtitle MIME detection.
 *
 * Reproduced on Android 11 and Android 16: picking a subtitle through
 * DocumentsUI/Downloads yields a document URI such as
 * `content://com.android.providers.downloads.documents/document/msf%3A48`
 * with provider MIME `application/octet-stream`. The old code only looked at
 * `Uri.lastPathSegment`, fell back to SubRip, and WebVTT/ASS files showed no
 * captions even though the track appeared selected.
 */
class SubtitleMimeTest {

    private val downloadsVtt =
        "content://com.android.providers.downloads.documents/document/msf%3A48"

    @Test
    fun displayNameWinsOverAnOpaqueProviderUriAndOctetStreamMime() {
        assertEquals(
            MimeTypes.TEXT_VTT,
            SubtitleMime.infer("external.vtt", downloadsVtt, "application/octet-stream"),
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            SubtitleMime.infer("external.ass", downloadsVtt, "application/octet-stream"),
        )
        assertEquals(
            MimeTypes.APPLICATION_SUBRIP,
            SubtitleMime.infer("external.srt", downloadsVtt, "application/octet-stream"),
        )
    }

    @Test
    fun opaqueDocumentUriAloneIsNotMistakenForSubRip() {
        assertNull(SubtitleMime.infer(null, downloadsVtt, "application/octet-stream"))
    }

    @Test
    fun uriHintWorksWhenTheDisplayNameIsUnavailable() {
        assertEquals(
            MimeTypes.TEXT_VTT,
            SubtitleMime.infer(null, "content://example/document/movie.vtt", null),
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            SubtitleMime.infer(null, "file:///sdcard/Movies/track.SSA", null),
        )
        assertEquals(
            MimeTypes.APPLICATION_SUBRIP,
            SubtitleMime.infer(null, "content://example/document/sub.srt?token=x#frag", null),
        )
    }

    @Test
    fun providerMimeIsUsedWhenThereIsNoExtension() {
        assertEquals(
            MimeTypes.TEXT_VTT,
            SubtitleMime.infer("captions", downloadsVtt, "text/vtt; charset=utf-8"),
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            SubtitleMime.infer(null, downloadsVtt, "text/x-ssa"),
        )
        assertEquals(
            MimeTypes.APPLICATION_SUBRIP,
            SubtitleMime.infer(null, downloadsVtt, "application/x-subrip"),
        )
    }

    @Test
    fun unknownExtensionsAndMimesStayUnknownForSniffing() {
        assertNull(SubtitleMime.infer("clip.txt", downloadsVtt, "text/plain"))
        assertNull(SubtitleMime.infer("no-extension", downloadsVtt, "application/octet-stream"))
    }

    @Test
    fun contentSniffingRecognisesWebVttAndAss() {
        assertEquals(
            MimeTypes.TEXT_VTT,
            SubtitleMime.sniff("WEBVTT\n\n00:00.000 --> 00:01.000\nhi".toByteArray()),
        )
        assertEquals(
            MimeTypes.TEXT_VTT,
            SubtitleMime.sniff("\uFEFFWEBVTT - test".toByteArray()),
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            SubtitleMime.sniff("[Script Info]\nTitle: sample".toByteArray()),
        )
        assertEquals(
            MimeTypes.TEXT_SSA,
            SubtitleMime.sniff("Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,hi".toByteArray()),
        )
        assertNull(SubtitleMime.sniff(null))
        assertNull(SubtitleMime.sniff(ByteArray(0)))
        assertNull(SubtitleMime.sniff("1\n00:00:01,000 --> 00:00:02,000\nSRT".toByteArray()))
    }
}
