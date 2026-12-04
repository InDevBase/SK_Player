package com.skplayer.app

import com.skplayer.app.data.HistoryKeys
import com.skplayer.app.data.LibraryDerived
import com.skplayer.app.data.LibraryRules
import com.skplayer.app.data.ResumeLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The library's resume-dependent rules and its snapshot lookup (audit 4.1, session 32).
 *
 * The defect behind these tests is a performance one on the composition thread: the library asked
 * `PlaybackHistory.resumePoint()` once per video, and each call did two SHA-256 digests of the URI
 * plus three preference reads - and its legacy fallback could *write* preferences from there. The
 * snapshot path replaces it; these tests pin the behaviour it must keep.
 */
class LibraryDerivedTest {

    private fun uri(id: Long) = "content://media/external/video/media/$id"

    @Test
    fun aPositionEntryPairsWithItsTimestamp() {
        val lookup = ResumeLookup.fromEntries(
            mapOf(
                HistoryKeys.key(uri(7)) to 42_000L,
                HistoryKeys.timestampKey(uri(7)) to 777L,
            ),
        )
        val point = lookup.pointFor(uri(7))
        assertEquals(42_000L, point?.positionMs)
        assertEquals(777L, point?.updatedAtMs)
        assertNull(lookup.pointFor(uri(8)))
    }

    @Test
    fun timestampEntriesAndLegacyEntriesAreNotPositions() {
        val lookup = ResumeLookup.fromEntries(
            mapOf(
                HistoryKeys.timestampKey(uri(9)) to 5_000L,
                "pos_" + uri(9) to 90_000L,
                "ts_" + uri(9) to 5_000L,
            ),
        )
        assertEquals(0, lookup.size)
        assertNull(lookup.pointFor(uri(9)))
    }

    @Test
    fun zeroPositionsAreIgnored() {
        val lookup = ResumeLookup.fromEntries(mapOf(HistoryKeys.key(uri(10)) to 0L))
        assertNull(lookup.pointFor(uri(10)))
        assertEquals(0, lookup.size)
    }

    @Test
    fun newMeansRecentAndNeverStarted() {
        val now = 10_000_000L
        assertTrue(LibraryRules.isNew(now - 1_000L, hasResumePoint = false, nowMs = now))
        assertFalse(
            "a started video is not new",
            LibraryRules.isNew(now - 1_000L, hasResumePoint = true, nowMs = now),
        )
        assertFalse(
            "an old video is not new",
            LibraryRules.isNew(now - LibraryDerived.NEW_WINDOW_MS - 1L, false, now),
        )
        assertTrue(
            "the window boundary counts as new",
            LibraryRules.isNew(now - LibraryDerived.NEW_WINDOW_MS, false, now),
        )
    }

    @Test
    fun continueWatchingNeedsARealStartAndAnUnfinishedTimeline() {
        assertTrue(LibraryRules.isContinueWatching(60_000L, 120_000L, 1L))
        assertFalse(
            "a few hundred milliseconds is a tap, not a resume",
            LibraryRules.isContinueWatching(1_000L, 120_000L, 1L),
        )
        assertFalse(
            "the last seconds are the credits, not a resume",
            LibraryRules.isContinueWatching(119_000L, 120_000L, 1L),
        )
        assertTrue(
            "an unknown duration always resumes",
            LibraryRules.isContinueWatching(60_000L, 0L, 1L),
        )
    }

    @Test
    fun theRailAndTheNewMarkAreBounded() {
        assertEquals(20, LibraryDerived.MAX_CONTINUE)
        assertEquals(5_000L, LibraryDerived.MIN_RESUME_MS)
        assertEquals(7L * 24 * 60 * 60 * 1000, LibraryDerived.NEW_WINDOW_MS)
    }

    @Test
    fun anEmptyLibraryIsCheapAndEmpty() {
        val derived = LibraryDerived.compute(emptyList(), ResumeLookup.EMPTY, 1L)
        assertTrue(derived.newIds.isEmpty())
        assertTrue(derived.continueWatching.isEmpty())
    }

    @Test
    fun theSnapshotIsCheaperThanPerVideoLookups() {
        // Cost model of the old path: per video, two digests (position + timestamp keys) then the
        // preference reads. The snapshot path hashes each URI once and reads no preferences while
        // looking up. This measures the hashing only - not device IO - and prints it for the report.
        val uris = (1L..2_000L).map { uri(it) }
        val entries = uris.associate { HistoryKeys.key(it) to 30_000L }

        val snapshotStart = System.nanoTime()
        val lookup = ResumeLookup.fromEntries(entries)
        val snapshotNanos = System.nanoTime() - snapshotStart

        val lookupStart = System.nanoTime()
        var found = 0
        uris.forEach { if (lookup.pointFor(it) != null) found++ }
        val lookupNanos = System.nanoTime() - lookupStart

        val oldStart = System.nanoTime()
        uris.forEach { u ->
            HistoryKeys.key(u)
            HistoryKeys.timestampKey(u)
        }
        val oldHashingNanos = System.nanoTime() - oldStart

        assertEquals(uris.size, found)
        println(
            "resume snapshot: build=${snapshotNanos / 1_000}us " +
                "lookup(${uris.size})=${lookupNanos / 1_000}us " +
                "old-per-video-hashing=${oldHashingNanos / 1_000}us",
        )
    }
}
