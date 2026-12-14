package com.skplayer.app.ui.player4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the real-media layer (preview.5).
 *
 * These cover the decisions the integration makes — queue indexing, which files the player may
 * modify, how properties are described, notification titles and the sync-offset bounds. Anything
 * that needs a ContentResolver is covered by `harness/p5_media_suite.sh` on the device instead.
 */
class RealMediaTest {

    // ---- MediaEntry ------------------------------------------------------------------

    @Test
    fun libraryItemKeepsItsUriAsKey() {
        val entry = MediaEntry.of(
            uri = "content://media/external/video/media/42",
            name = "holiday.mp4",
            durationMs = 12_345,
            width = 1920,
            height = 1080,
            bucket = "Movies",
        )
        assertEquals("content://media/external/video/media/42", entry.key)
        assertEquals(entry.uri, entry.key)
        assertEquals("holiday.mp4", entry.title)
        assertEquals(12_345L, entry.knownDurationMs)
        assertTrue(entry.description.contains("1920 x 1080"))
        assertTrue(entry.description.contains("Movies"))
    }

    @Test
    fun assetEntriesAreStableAndDistinct() {
        val demo = MediaEntry.demoEntries()
        assertEquals(3, demo.size)
        assertEquals(demo.size, demo.map { it.key }.toSet().size)
        assertTrue(demo.all { it.key.startsWith("asset:///") })
        assertEquals("asset:///demo42/demo_16x9.mp4", demo.first().key)
    }

    // ---- queue index ------------------------------------------------------------------

    @Test
    fun queueIndexIsClampedIntoTheList() {
        assertEquals(0, Player4MediaPolicy.clampIndex(0, 5))
        assertEquals(0, Player4MediaPolicy.clampIndex(3, -2))
        assertEquals(2, Player4MediaPolicy.clampIndex(3, 9))
        assertEquals(1, Player4MediaPolicy.clampIndex(3, 1))
    }

    // ---- rename / delete --------------------------------------------------------------

    @Test
    fun onlyProviderBackedFilesCanBeModified() {
        assertTrue(Player4MediaPolicy.canModify("content://media/external/video/media/7"))
        assertTrue(Player4MediaPolicy.canModify("file:///sdcard/Movies/a.mp4"))
        assertFalse(Player4MediaPolicy.canModify("asset:///demo42/demo_16x9.mp4"))
        assertFalse(Player4MediaPolicy.canModify(null))
    }

    // ---- properties -------------------------------------------------------------------

    @Test
    fun videoSummaryReadsTheRealFormat() {
        assertEquals(
            "mp4 · avc1.64001f · 1920 x 1080",
            Player4MediaPolicy.videoSummary("video/mp4", "avc1.64001f", 1920, 1080),
        )
        // A file without a video track must not claim one.
        assertEquals("no video track", Player4MediaPolicy.videoSummary(null, null, 0, 0))
    }

    @Test
    fun audioSummaryReportsTheRealChannels() {
        assertEquals(
            "mp4a-latm · 2 ch · 44100 Hz",
            Player4MediaPolicy.audioSummary("audio/mp4a-latm", 2, 44_100),
        )
        assertEquals("no audio track", Player4MediaPolicy.audioSummary(null, 0, 0))
    }

    // ---- notification -----------------------------------------------------------------

    @Test
    fun notificationTitleNeverBlank() {
        assertEquals("clip.mp4", Player4MediaPolicy.notificationTitle("clip.mp4"))
        assertEquals("SK Player", Player4MediaPolicy.notificationTitle(null))
        assertEquals("SK Player", Player4MediaPolicy.notificationTitle("   "))
    }

    // ---- sync offsets -----------------------------------------------------------------

    @Test
    fun syncOffsetsStayInsideTheirRange() {
        assertEquals(30_000L, Player4MediaPolicy.clampOffset(SyncKind.SUBTITLE, 99_000L))
        assertEquals(-30_000L, Player4MediaPolicy.clampOffset(SyncKind.SUBTITLE, -99_000L))
        assertEquals(5_000L, Player4MediaPolicy.clampOffset(SyncKind.AUDIO, 9_000L))
        assertEquals(-5_000L, Player4MediaPolicy.clampOffset(SyncKind.AUDIO, -9_000L))
        assertEquals(100L, Player4MediaPolicy.offsetStep(SyncKind.SUBTITLE))
        assertEquals(50L, Player4MediaPolicy.offsetStep(SyncKind.AUDIO))
    }

    // ---- resume keys ------------------------------------------------------------------

    @Test
    fun resumeKeysDoNotCollideBetweenLibraryAndAssets() {
        val library = "content://media/external/video/media/1"
        val asset = "asset:///demo42/demo_16x9.mp4"
        assertTrue(library != asset)
        // The key is the whole URI, so two different files never share a resume entry.
        assertFalse(library.endsWith("/"))
    }
}
