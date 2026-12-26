package com.skplayer.app.ui.player4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the round-19/20 audit corrections and the preview.6 completion work.
 *
 * Everything here is a pure decision used by `MainActivity`, `Player4State`,
 * `Player4Activity` and `SleepTimer`; the device harness (`harness/p6_suite.sh`) covers the
 * Android-only parts (content resolver, real picker, real notification actions).
 */
class Round22PolicyTest {

    // ---- G19-02: external open gating ------------------------------------------------

    @Test
    fun contentShareOpensImmediatelyEvenWithoutStoragePermission() {
        assertTrue(
            Player4MediaPolicy.externalOpensImmediately("content", hasReadGrant = false, hasStoragePermission = false),
        )
        assertTrue(
            Player4MediaPolicy.externalOpensImmediately("content", hasReadGrant = true, hasStoragePermission = false),
        )
        assertTrue(
            Player4MediaPolicy.externalOpensImmediately("CONTENT", hasReadGrant = true, hasStoragePermission = true),
        )
    }

    @Test
    fun fileUriWaitsForPermissionUnlessGranted() {
        assertFalse(
            Player4MediaPolicy.externalOpensImmediately("file", hasReadGrant = false, hasStoragePermission = false),
        )
        assertTrue(
            Player4MediaPolicy.externalOpensImmediately("file", hasReadGrant = true, hasStoragePermission = false),
        )
        assertTrue(
            Player4MediaPolicy.externalOpensImmediately("file", hasReadGrant = false, hasStoragePermission = true),
        )
        assertFalse(
            Player4MediaPolicy.externalOpensImmediately(null, hasReadGrant = false, hasStoragePermission = false),
        )
    }

    // ---- G20-08: queue entry reconciliation ------------------------------------------

    private val a = MediaEntry("content://a", "A", "content://a")
    private val b = MediaEntry("content://b", "B", "content://b")

    @Test
    fun mediaIdMatchWinsOverIndex() {
        val resolved = Player4MediaPolicy.resolveQueueEntry(listOf(a, b), "content://b", index = 0, mediaItemCount = 2)
        assertEquals(b, resolved)
    }

    @Test
    fun indexFallbackOnlyWhenTimelineMatchesTheList() {
        // A restored background timeline can have more items than this screen was launched with.
        assertNull(
            Player4MediaPolicy.resolveQueueEntry(listOf(a), "content://other", index = 0, mediaItemCount = 3),
        )
        assertEquals(
            b,
            Player4MediaPolicy.resolveQueueEntry(listOf(a, b), "content://other", index = 1, mediaItemCount = 2),
        )
    }

    // ---- G20-05: delete without disturbing the playing item ---------------------------

    @Test
    fun nonCurrentDeleteShortensTimelineWithoutRebuild() {
        assertTrue(Player4MediaPolicy.shouldRemoveInPlace(false, 2, 3, 3))
        assertFalse(Player4MediaPolicy.shouldRemoveInPlace(true, 0, 3, 3))
        assertFalse(Player4MediaPolicy.shouldRemoveInPlace(false, -1, 3, 3))
        assertFalse(Player4MediaPolicy.shouldRemoveInPlace(false, 2, 3, 1))
    }

    // ---- G20-06: share intent kind ---------------------------------------------------

    @Test
    fun networkLinksShareAsTextNotAsAStream() {
        assertEquals(Player4MediaPolicy.ShareKind.TEXT, Player4MediaPolicy.shareKind("http://example.com/v.mp4"))
        assertEquals(Player4MediaPolicy.ShareKind.TEXT, Player4MediaPolicy.shareKind("https://example.com/live.m3u8"))
        assertEquals(Player4MediaPolicy.ShareKind.TEXT, Player4MediaPolicy.shareKind("rtsp://cam/stream"))
        assertEquals(Player4MediaPolicy.ShareKind.TEXT, Player4MediaPolicy.shareKind("asset:///demo42/demo_16x9.mp4"))
        assertEquals(Player4MediaPolicy.ShareKind.VIDEO, Player4MediaPolicy.shareKind("content://media/external/video/media/53"))
        assertEquals(Player4MediaPolicy.ShareKind.VIDEO, Player4MediaPolicy.shareKind("file:///sdcard/Movies/t.mp4"))
    }

    // ---- G20-09: honest properties ---------------------------------------------------

    @Test
    fun missingMetadataIsSaidNotShownAsZero() {
        assertEquals("not provided by the source", Player4MediaPolicy.detailsSummary(""))
        assertEquals("not provided by the source", Player4MediaPolicy.detailsSummary("   "))
        assertEquals("1920 x 1080 · Movies", Player4MediaPolicy.detailsSummary("1920 x 1080 · Movies"))
        assertEquals("unknown", Player4MediaPolicy.durationLabel(0L, 0L))
        assertEquals("1:00", Player4MediaPolicy.durationLabel(0L, 60_023L))
        assertEquals("2:00", Player4MediaPolicy.durationLabel(120_000L, 0L))
        assertEquals("1:01:01", Player4MediaPolicy.durationLabel(3_661_000L, 0L))
    }

    // ---- queue metadata survives the player intent -----------------------------------

    @Test
    fun encodedQueueRoundTripsMetadata() {
        val entries = listOf(
            MediaEntry.of(
                uri = "content://media/external/video/media/53",
                name = "long_60s.mp4",
                durationMs = 60_023L,
                width = 1280,
                height = 720,
                bucket = "Movies",
            ),
            MediaEntry("content://media/external/video/media/54", "vp9.webm", "content://media/external/video/media/54"),
        )
        val encoded = Player4MediaPolicy.encodeQueue(entries)
        val decoded = Player4MediaPolicy.decodeQueue(
            encoded.uris, encoded.titles, encoded.descriptions, encoded.durations,
            encoded.widths, encoded.heights, encoded.buckets,
        )
        assertEquals(entries, decoded)
        assertEquals("1280 x 720 · 60 s · Movies", decoded[0].description)
        assertEquals(60_023L, decoded[0].knownDurationMs)
        assertEquals(1280, decoded[0].width)
        assertEquals("Movies", decoded[0].bucket)
    }

    @Test
    fun decodingOldIntentWithoutMetadataStillWorks() {
        val decoded = Player4MediaPolicy.decodeQueue(
            uris = arrayOf("content://x/video/1", "content://x/video/2"),
            titles = arrayOf("One"),
            descriptions = null, durations = null, widths = null, heights = null, buckets = null,
        )
        assertEquals(2, decoded.size)
        assertEquals("One", decoded[0].title)
        assertEquals("2", decoded[1].title)
        assertEquals(0L, decoded[0].knownDurationMs)
        assertEquals("", decoded[0].description)
        assertNull(decoded[0].bucket)
    }

    // ---- start position convention (library "Play from beginning") ----------------------

    @Test
    fun startPositionSeparatesResumeFromPlayFromBeginning() {
        assertEquals(Player4MediaPolicy.StartPolicy.RESUME, Player4MediaPolicy.startPolicy(-1L))
        assertEquals(Player4MediaPolicy.StartPolicy.FROM_BEGINNING, Player4MediaPolicy.startPolicy(0L))
        assertEquals(Player4MediaPolicy.StartPolicy.AT_POSITION, Player4MediaPolicy.startPolicy(12_000L))
    }

    // ---- sleep timer (G13-04 completion) ---------------------------------------------

    @Test
    fun sleepTimerCountsDownAndExpires() {
        val deadline = 1_000_000L
        assertEquals(90_000L, SleepTimerPolicy.remainingMs(deadline, 910_000L))
        assertTrue(SleepTimerPolicy.isActive(deadline, 910_000L))
        assertEquals(0L, SleepTimerPolicy.remainingMs(deadline, 1_000_000L))
        assertFalse(SleepTimerPolicy.isActive(deadline, 1_000_000L))
        assertEquals(0L, SleepTimerPolicy.remainingMs(deadline, 2_000_000L))
    }

    @Test
    fun sidecarSubtitleSurvivesTheQueueIntent() {
        val entry = MediaEntry(
            key = "content://media/external/video/media/60",
            title = "ClipOne",
            uri = "content://media/external/video/media/60",
            subtitleUri = "content://media/external/file/71",
            subtitleMime = "text/vtt",
        )
        val encoded = Player4MediaPolicy.encodeQueue(listOf(entry))
        val decoded = Player4MediaPolicy.decodeQueue(
            encoded.uris, encoded.titles, encoded.descriptions, encoded.durations,
            encoded.widths, encoded.heights, encoded.buckets,
            encoded.subtitleUris, encoded.subtitleMimes,
        )
        assertEquals("content://media/external/file/71", decoded[0].subtitleUri)
        assertEquals("text/vtt", decoded[0].subtitleMime)
        // Older callers that do not pass subtitle arrays still decode with no subtitle.
        val legacy = Player4MediaPolicy.decodeQueue(
            encoded.uris, encoded.titles, encoded.descriptions, encoded.durations,
            encoded.widths, encoded.heights, encoded.buckets,
        )
        assertNull(legacy[0].subtitleUri)
    }

    @Test
    fun remainingMinutesRoundUpAndSelectionMatchesPending() {
        assertEquals(0, SleepTimerPolicy.remainingMinutesCeil(0L))
        assertEquals(1, SleepTimerPolicy.remainingMinutesCeil(1L))
        assertEquals(2, SleepTimerPolicy.remainingMinutesCeil(60_001L))
        assertEquals(15, SleepTimerPolicy.selectedMinutes(15, 1_000_000L, 100_000L))
        assertEquals(0, SleepTimerPolicy.selectedMinutes(15, 1_000_000L, 2_000_000L))
    }
}
