package com.skplayer.app.ui.b2

import com.skplayer.app.data.StreamEntry
import com.skplayer.app.data.StreamLibrary
import com.skplayer.app.data.SidecarEntry
import com.skplayer.app.data.SubtitleIndex
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.player4.Player4MediaPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class B2NativePolicyTest {

    @Test
    fun formatsDurationAndBytesForMediaRows() {
        assertEquals("0:00", B2LibraryPolicy.formatDuration(0))
        assertEquals("42:18", B2LibraryPolicy.formatDuration(42 * 60_000L + 18_000L))
        assertEquals("1:02:03", B2LibraryPolicy.formatDuration(3_723_000L))
        assertEquals("0 B", B2LibraryPolicy.formatBytes(0))
        assertEquals("512 B", B2LibraryPolicy.formatBytes(512))
        assertEquals("1.5 KB", B2LibraryPolicy.formatBytes(1536))
        assertEquals("2.0 GB", B2LibraryPolicy.formatBytes(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun validatesRenameNamesSafely() {
        assertNull(B2LibraryPolicy.renameError("Monsoon Letters.mp4"))
        assertNull(B2LibraryPolicy.renameError("  Atlas of Dust.mkv  "))
        assertNotNull(B2LibraryPolicy.renameError(""))
        assertNotNull(B2LibraryPolicy.renameError("   "))
        assertNotNull(B2LibraryPolicy.renameError("."))
        assertNotNull(B2LibraryPolicy.renameError(".."))
        assertNotNull(B2LibraryPolicy.renameError("bad/name.mp4"))
        assertNotNull(B2LibraryPolicy.renameError("bad\\name.mp4"))
        assertNotNull(B2LibraryPolicy.renameError("a".repeat(201)))
    }

    @Test
    fun relativeTimeLabelsFavouritesAndRecent() {
        val now = 1_700_000_000_000L
        assertEquals("Saved favourite", B2LibraryPolicy.formatRelative(0, now))
        assertEquals("Just now", B2LibraryPolicy.formatRelative(now - 10_000, now))
        assertEquals("5 min ago", B2LibraryPolicy.formatRelative(now - 5 * 60_000, now))
        assertEquals("3h ago", B2LibraryPolicy.formatRelative(now - 3 * 3_600_000, now))
        assertEquals("Yesterday", B2LibraryPolicy.formatRelative(now - 26 * 3_600_000, now))
        assertEquals("4d ago", B2LibraryPolicy.formatRelative(now - 4 * 86_400_000, now))
    }

    @Test
    fun sortLabelsMatchApprovedB2Copy() {
        assertEquals("Newest first", B2LibraryPolicy.sortLabel(LibrarySort.NEWEST))
        assertEquals("Name A–Z", B2LibraryPolicy.sortLabel(LibrarySort.NAME))
        assertEquals(LibrarySort.entries.size, LibrarySort.entries.map(B2LibraryPolicy::sortLabel).toSet().size)
    }

    @Test
    fun subtitleSidecarMatchingIsFolderScopedAndPrefersSrt() {
        val index = SubtitleIndex.fromFiles(
            listOf(
                "Monsoon Letters.srt" to "Movies/",
                "Monsoon Letters.vtt" to "Movies/",
                "Night Market.ass" to "Movies/",
                "Signal.S01E04.vtt" to "Download/Series/",
                "Broken.xyz" to "Movies/",
            )
        )
        assertEquals("SRT", index.labelFor("Movies/", "Monsoon Letters.mp4"))
        assertEquals("ASS", index.labelFor("movies", "Night Market.mkv"))
        assertEquals("VTT", index.labelFor("/Download/Series/", "Signal.S01E04.mkv"))
        // Same stem in another folder must not borrow a sidecar.
        assertNull(index.labelFor("Camera/", "Monsoon Letters.mp4"))
        assertNull(index.labelFor("Movies/", "Unknown.mp4"))
        assertEquals("SRT", SubtitleIndex.labelOfFileName("Movie.SRT"))
        assertEquals("VTT", SubtitleIndex.labelOfFileName("Movie.vtt"))
        assertEquals("ASS", SubtitleIndex.labelOfFileName("Movie.ssa"))
        assertNull(SubtitleIndex.labelOfFileName("Movie.mp4"))
    }

    @Test
    fun sidecarIndexCarriesOpenableUriAndMime() {
        val index = SubtitleIndex.fromEntries(
            listOf(
                SidecarEntry("Monsoon Letters.vtt", "Movies/", "content://media/external/file/11"),
                SidecarEntry("Monsoon Letters.srt", "Movies/", "content://media/external/file/12"),
                SidecarEntry("Night Market.ass", "Movies/", "content://media/external/file/13"),
            ),
        )
        // SRT still wins the label preference and carries its own URI + MIME.
        val srt = index.sidecarFor("Movies/", "Monsoon Letters.mp4")
        assertNotNull(srt)
        assertEquals("SRT", srt?.label)
        assertEquals("content://media/external/file/12", srt?.uri)
        assertEquals("application/x-subrip", srt?.mime)
        val ass = index.sidecarFor("movies", "Night Market.mkv")
        assertEquals("text/x-ssa", ass?.mime)
        // A label-only index (fromFiles) must not pretend it has an openable URI.
        val labelsOnly = SubtitleIndex.fromFiles(listOf("Monsoon Letters.srt" to "Movies/"))
        assertEquals("SRT", labelsOnly.labelFor("Movies/", "Monsoon Letters.mp4"))
        assertNull(labelsOnly.sidecarFor("Movies/", "Monsoon Letters.mp4"))
    }

    @Test
    fun streamParsingValidatesAndDerivesRealFields() {
        val hls = StreamLibrary.parse("https://cdn.example.com/live/demo.m3u8?token=abc").getOrThrow()
        assertEquals("https://cdn.example.com/live/demo.m3u8?token=abc", hls.url)
        assertEquals("cdn.example.com", hls.host)
        assertEquals("HLS", hls.kind)
        assertEquals("demo.m3u8", hls.title)

        val dash = StreamLibrary.parse("https://cdn.example.com/vod/tears.mpd").getOrThrow()
        assertEquals("DASH", dash.kind)
        val rtsp = StreamLibrary.parse("rtsp://cam.example.com/live").getOrThrow()
        assertEquals("RTSP", rtsp.kind)
        assertEquals("live", rtsp.title)
        val direct = StreamLibrary.parse("https://cdn.example.com/video/file.mp4").getOrThrow()
        assertEquals("MP4", direct.kind)
        assertEquals("file.mp4", direct.title)
        assertEquals("https://example.com/video.mp4", StreamLibrary.parse("example.com/video.mp4").getOrThrow().url)
        assertTrue(StreamLibrary.parse("example.com").isFailure)

        assertTrue(StreamLibrary.parse("").isFailure)
        assertTrue(StreamLibrary.parse("magnet:?xt=urn:btih:abc").isFailure)
        assertTrue(StreamLibrary.parse("javascript:alert(1)").isFailure)
        assertTrue(StreamLibrary.parse("https://bad host/video.mp4").isFailure)
    }

    @Test
    fun streamHistoryKeepsFavouritesIndependentFromRecents() {
        val parsed = StreamLibrary.parse("https://cdn.example.com/a.m3u8").getOrThrow()
        val other = StreamLibrary.parse("https://cdn.example.com/b.mpd").getOrThrow()
        var entries = emptyList<StreamEntry>()
        entries = StreamLibrary.recordPlayed(entries, parsed, nowMs = 1000L)
        entries = StreamLibrary.recordPlayed(entries, other, nowMs = 2000L)
        // Replaying moves the existing entry to the top without duplicating it.
        entries = StreamLibrary.recordPlayed(entries, parsed, nowMs = 3000L)
        assertEquals(listOf("a.m3u8", "b.mpd"), entries.map { it.title })
        assertEquals("a.m3u8", StreamLibrary.recents(entries).first().title)

        entries = StreamLibrary.toggleFavourite(entries, parsed.url)
        assertEquals(listOf("a.m3u8"), StreamLibrary.favourites(entries).map { it.title })

        entries = StreamLibrary.clearRecents(entries)
        assertTrue(StreamLibrary.recents(entries).isEmpty())
        assertEquals(listOf("a.m3u8"), StreamLibrary.favourites(entries).map { it.title })
        assertEquals(1, entries.size)

        entries = StreamLibrary.recordPlayed(entries, other, nowMs = 4000L)
        entries = StreamLibrary.removeRecent(entries, other.url)
        assertEquals(listOf("a.m3u8"), entries.map { it.title })
        // Removing a favourite from recents keeps it in favourites; toggling off drops it.
        entries = StreamLibrary.removeRecent(entries, parsed.url)
        assertEquals(1, entries.size)
        assertTrue(StreamLibrary.recents(entries).isEmpty())
        entries = StreamLibrary.toggleFavourite(entries, parsed.url)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun streamHistoryIsBoundedToTwelveRecentsPlusFavourites() {
        var entries = emptyList<StreamEntry>()
        repeat(StreamLibrary.MAX_RECENTS + 5) { index ->
            val parsed = StreamLibrary.parse("https://cdn.example.com/stream$index.m3u8").getOrThrow()
            entries = StreamLibrary.recordPlayed(entries, parsed, nowMs = 1000L + index)
        }
        assertEquals(StreamLibrary.MAX_RECENTS, entries.size)
        assertFalse(entries.any { it.title == "stream0.m3u8" })

        val fav = StreamLibrary.parse("https://cdn.example.com/old.m3u8").getOrThrow()
        var withFav = StreamLibrary.recordPlayed(emptyList(), fav, nowMs = 1L)
        withFav = StreamLibrary.toggleFavourite(withFav, fav.url)
        repeat(StreamLibrary.MAX_RECENTS + 2) { index ->
            val parsed = StreamLibrary.parse("https://cdn.example.com/new-fav$index.m3u8").getOrThrow()
            withFav = StreamLibrary.recordPlayed(withFav, parsed, nowMs = 20_000L + index)
        }
        entries = withFav
        repeat(StreamLibrary.MAX_RECENTS + 2) { index ->
            val parsed = StreamLibrary.parse("https://cdn.example.com/new$index.m3u8").getOrThrow()
            entries = StreamLibrary.recordPlayed(entries, parsed, nowMs = 10_000L + index)
        }
        // The old favourite survives beyond the recent window.
        assertTrue(StreamLibrary.favourites(entries).any { it.url == fav.url })
        assertEquals(StreamLibrary.MAX_RECENTS, StreamLibrary.recents(entries).size)
    }

    @Test
    fun autoPlayNextPolicyPausesOnlyWhenOffAndLoopIsOff() {
        assertTrue(Player4MediaPolicy.pauseAtEndOfMediaItems(autoPlayNext = false, loopOff = true))
        assertFalse(Player4MediaPolicy.pauseAtEndOfMediaItems(autoPlayNext = false, loopOff = false))
        assertFalse(Player4MediaPolicy.pauseAtEndOfMediaItems(autoPlayNext = true, loopOff = true))
        assertFalse(Player4MediaPolicy.pauseAtEndOfMediaItems(autoPlayNext = true, loopOff = false))
    }

    @Test
    fun durableSessionRestoreIsSuppressedByAnyExplicitOpen() {
        assertTrue(Player4MediaPolicy.shouldRestoreDurableSession(true, false, false, false, false))
        assertFalse(Player4MediaPolicy.shouldRestoreDurableSession(false, false, false, false, false))
        assertFalse(Player4MediaPolicy.shouldRestoreDurableSession(true, true, false, false, false))
        assertFalse(Player4MediaPolicy.shouldRestoreDurableSession(true, false, true, false, false))
        assertFalse(Player4MediaPolicy.shouldRestoreDurableSession(true, false, false, true, false))
        assertFalse(Player4MediaPolicy.shouldRestoreDurableSession(true, false, false, false, true))
    }

    @Test
    fun trackGroupResolutionUsesStableIdentityThenBoundedFallback() {
        val groups = listOf(
            Player4MediaPolicy.TrackGroupRef(type = 1, identity = "audio-a"),
            Player4MediaPolicy.TrackGroupRef(type = 2, identity = "text-a"),
            Player4MediaPolicy.TrackGroupRef(type = 1, identity = "audio-b"),
        )
        // Identity wins even when the group moved after a queue transition.
        assertEquals(2, Player4MediaPolicy.resolveTrackGroupIndex(groups, "audio-b", 0, 1))
        // Null/unknown identity falls back only when the index is in bounds and has the right type.
        assertEquals(0, Player4MediaPolicy.resolveTrackGroupIndex(groups, null, 0, 1))
        assertNull(Player4MediaPolicy.resolveTrackGroupIndex(groups, "gone", 1, 1))
        assertNull(Player4MediaPolicy.resolveTrackGroupIndex(groups, null, 9, 1))
        assertNull(Player4MediaPolicy.resolveTrackGroupIndex(groups, null, -1, 1))
        // Same identity in a different track type must not match.
        assertNull(Player4MediaPolicy.resolveTrackGroupIndex(groups, "text-a", 0, 1))
    }
}
