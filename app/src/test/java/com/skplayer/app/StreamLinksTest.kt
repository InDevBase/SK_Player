package com.skplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamLinksTest {

    @Test
    fun acceptsDirectHttpsVideo() {
        val result = StreamLinks.validate("https://cdn.example.com/movies/trailer.mp4")
        assertEquals("https://cdn.example.com/movies/trailer.mp4", result.url)
        assertNull(result.error)
    }

    @Test
    fun addsHttpsWhenSchemeIsMissing() {
        val result = StreamLinks.validate("example.com/video.mkv")
        assertEquals("https://example.com/video.mkv", result.url)
    }

    @Test
    fun acceptsRtsp() {
        val result = StreamLinks.validate("rtsp://camera.local/live")
        assertEquals("rtsp://camera.local/live", result.url)
    }

    @Test
    fun trimsQuotesAndWhitespace() {
        val result = StreamLinks.validate("  \"https://example.com/a.mp4\"  ")
        assertEquals("https://example.com/a.mp4", result.url)
    }

    @Test
    fun rejectsEmptyInput() {
        assertEquals("Paste a video link to continue.", StreamLinks.validate("   ").error)
    }

    @Test
    fun rejectsUnsupportedScheme() {
        assertEquals(
            "Only http, https and rtsp links are supported.",
            StreamLinks.validate("ftp://example.com/a.mp4").error,
        )
    }

    @Test
    fun rejectsMagnetWithClearMessage() {
        assertEquals(
            "Magnet links aren't supported here. Paste a direct video URL.",
            StreamLinks.validate("magnet:?xt=urn:btih:abc").error,
        )
    }

    @Test
    fun rejectsLocalSchemesOnNetworkScreen() {
        assertEquals(
            "Use the folder library to play a video stored on this phone.",
            StreamLinks.validate("content://media/external/video/1").error,
        )
    }

    @Test
    fun rejectsLinksWithSpaces() {
        assertEquals(
            "Links can't contain spaces. Paste the full URL.",
            StreamLinks.validate("https://example.com/my video.mp4").error,
        )
    }

    @Test
    fun rejectsMissingHost() {
        assertEquals(
            "The link is missing a server address.",
            StreamLinks.validate("https:///video.mp4").error,
        )
    }

    @Test
    fun externalHttpsVideoIntentIsAccepted() {
        assertTrue(
            StreamLinks.acceptsExternal(
                "https",
                "video/mp4",
                "https://cdn.example.com/trailer.mp4",
            )
        )
    }

    @Test
    fun externalRtspIntentIsAccepted() {
        assertTrue(StreamLinks.acceptsExternal("rtsp", null, "rtsp://camera.local/live"))
    }

    @Test
    fun externalContentUriFromTheSystemIsAccepted() {
        assertTrue(
            StreamLinks.acceptsExternal(
                "content",
                "video/mp4",
                "content://media/external/video/media/9",
            )
        )
    }

    @Test
    fun externalUnsupportedSchemeIsRejected() {
        assertFalse(StreamLinks.acceptsExternal("ftp", "video/mp4", "ftp://host/a.mp4"))
        assertFalse(StreamLinks.acceptsExternal(null, "video/mp4", "https://host/a.mp4"))
        assertFalse(StreamLinks.acceptsExternal("javascript", null, "javascript:alert(1)"))
    }

    @Test
    fun externalNonVideoHttpIntentIsRejected() {
        assertFalse(
            StreamLinks.acceptsExternal("https", "text/html", "https://example.com/article")
        )
    }

    @Test
    fun externalMalformedMediaIntentIsRejected() {
        assertFalse(StreamLinks.acceptsExternal("https", "video/mp4", "https:///broken.mp4"))
    }

    @Test
    fun insecureHttpLinksAreFlagged() {
        assertTrue(StreamLinks.isInsecure(" http://example.com/a.mp4"))
        assertFalse(StreamLinks.isInsecure("https://example.com/a.mp4"))
        assertFalse(StreamLinks.isInsecure("rtsp://camera.local/live"))
    }
}
