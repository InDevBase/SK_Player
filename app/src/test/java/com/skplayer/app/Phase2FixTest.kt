package com.skplayer.app

import com.skplayer.app.data.HistoryKeys
import com.skplayer.app.data.LibraryDerived
import com.skplayer.app.data.ResumeLookup
import com.skplayer.app.data.ResumeMigration
import com.skplayer.app.ui.FolderSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for the owner-approved Phase 2 functional fixes. */
class Phase2FixTest {

    private val uriA = "content://media/external/video/media/21"
    private val uriB = "content://media/external/video/media/22"

    // ---- F1: unified resume history + non-destructive legacy migration -----------------

    @Test
    fun legacyPlayerPositionsMigrateOnlyWhenUnifiedEntryIsMissing() {
        val legacy = mapOf(
            "pos:$uriA" to 12_000L,
            "pos:$uriB" to 34_000L,
            "dur:$uriA" to 60_000L,
            "resume" to true,
        )
        // uriB already has a newer unified record: it must win, uriA migrates.
        val unified = mapOf(HistoryKeys.key(uriB) to 50_000L)
        val positions = ResumeMigration.pendingPositions(legacy, unified)
        assertEquals(listOf(uriA to 12_000L), positions)
    }

    @Test
    fun legacyDurationsMigrateIndependentlyAndInvalidValuesAreIgnored() {
        val legacy = mapOf(
            "dur:$uriA" to 60_000L,
            "dur:$uriB" to 45_000L,
            "pos:zero" to 0L,
            "pos:" to 9_000L,
            "pos:negative" to -1L,
            "pos:wrongtype" to "not-a-long",
            "resume" to true,
        )
        val unified = mapOf(HistoryKeys.durationKey(uriB) to 90_000L)
        assertEquals(listOf(uriA to 60_000L), ResumeMigration.pendingDurations(legacy, unified))
        assertEquals(
            setOf(
                "dur:$uriA", "dur:$uriB",
                "pos:zero", "pos:", "pos:negative", "pos:wrongtype",
            ),
            ResumeMigration.legacyResumeKeys(legacy).toSet(),
        )
    }

    @Test
    fun legacyMigrationKeysAreExactlyTheRawResumeKeys() {
        val legacy = mapOf(
            "pos:$uriA" to 12_000L,
            "dur:$uriA" to 60_000L,
            HistoryKeys.key(uriA) to 12_000L,
            "history" to uriA,
            "resume" to true,
            "sub_off:abc" to 100L,
        )
        val keys = ResumeMigration.legacyResumeKeys(legacy)
        assertEquals(listOf("pos:$uriA", "dur:$uriA"), keys)
        assertTrue(keys.none { it.startsWith("h_") || it == "resume" || it.startsWith("sub_off:") })
    }

    @Test
    fun hashedStoreNeverStoresRawUrisAndDurationKeysAreNotPositions() {
        val name = HistoryKeys.key(uriA)
        val stamp = HistoryKeys.timestampKey(uriA)
        val duration = HistoryKeys.durationKey(uriA)
        assertTrue(name.startsWith("h_"))
        assertFalse(name.contains(uriA))
        assertTrue(HistoryKeys.isPositionKey(name))
        assertFalse(HistoryKeys.isPositionKey(stamp))
        assertFalse(HistoryKeys.isPositionKey(duration))
        assertTrue(HistoryKeys.isSafeKey(duration))

        val lookup = ResumeLookup.fromEntries(
            mapOf(
                name to 12_000L,
                stamp to 77L,
                duration to 60_000L,
            ),
        )
        assertEquals(1, lookup.size)
        assertEquals(12_000L, lookup.pointFor(uriA)?.positionMs)
        assertEquals(77L, lookup.pointFor(uriA)?.updatedAtMs)
    }

    @Test
    fun legacyEntriesFromBothStoresProduceOneUnifiedRecord() {
        val legacy = mapOf(
            "pos:$uriA" to 12_000L,
            "dur:$uriA" to 60_000L,
        )
        val positions = ResumeMigration.pendingPositions(legacy, emptyMap<String, Any>())
        val durations = ResumeMigration.pendingDurations(legacy, emptyMap<String, Any>())
        val entries = HashMap<String, Any>()
        positions.forEach { (uri, pos) ->
            entries[HistoryKeys.key(uri)] = pos
            entries[HistoryKeys.timestampKey(uri)] = 1_000L
        }
        durations.forEach { (uri, dur) -> entries[HistoryKeys.durationKey(uri)] = dur }
        val lookup = ResumeLookup.fromEntries(entries)
        assertEquals(1, lookup.size)
        assertEquals(12_000L, lookup.pointFor(uriA)?.positionMs)
        assertEquals(60_000L, entries[HistoryKeys.durationKey(uriA)])
    }

    @Test
    fun libraryDerivedPrecomputesResumePointsForTheList() {
        val entries = mapOf(
            HistoryKeys.key(uriA) to 12_000L,
            HistoryKeys.timestampKey(uriA) to 5_000L,
        )
        val lookup = ResumeLookup.fromEntries(entries)
        val resumes = LibraryDerived.resumePointsFor(
            listOf(21L to uriA, 22L to uriB),
            lookup,
        )
        assertEquals(12_000L, resumes[21L]?.positionMs)
        assertNull(resumes[22L])
        assertEquals(1, resumes.size)
        val derived = LibraryDerived.compute(
            videos = emptyList(),
            lookup = lookup,
            nowMs = 10_000L,
        )
        assertTrue(derived.resumes.isEmpty())
    }

    // ---- F4: folder selection mode -----------------------------------------------------

    @Test
    fun longPressSelectsAndTogglesFoldersWithoutHiding() {
        val empty = FolderSelection.clear()
        val one = FolderSelection.toggle(empty, "Movies")
        assertEquals(setOf("Movies"), one)
        val two = FolderSelection.toggle(one, "Downloads")
        assertEquals(setOf("Movies", "Downloads"), two)
        val oneAgain = FolderSelection.toggle(two, "Movies")
        assertEquals(setOf("Downloads"), oneAgain)
        assertTrue(FolderSelection.toggle(oneAgain, "Downloads").isEmpty())
    }

    // ---- F5: version metadata comes from Gradle, not a stale literal ---------------------

    @Test
    fun versionIsThe42BuildVersion() {
        assertTrue(BuildConfig.VERSION_NAME.startsWith("4.2.0"))
        assertTrue(com.skplayer.app.ui.Legal.VERSION == BuildConfig.VERSION_NAME)
        assertFalse(com.skplayer.app.ui.Legal.VERSION.startsWith("4.1"))
    }

    @Test
    fun unknownResumePointIsAbsentFromDerivedMap() {
        val resumes = LibraryDerived.resumePointsFor(
            listOf(9L to uriB),
            ResumeLookup.EMPTY,
        )
        assertTrue(resumes.isEmpty())
    }
}
