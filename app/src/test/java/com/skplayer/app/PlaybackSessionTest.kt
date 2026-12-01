package com.skplayer.app

import com.skplayer.app.data.ItemAvailability
import com.skplayer.app.data.PlaybackSession
import com.skplayer.app.data.RestoreStatus
import com.skplayer.app.data.SessionItem
import com.skplayer.app.data.SessionRestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Durable playback session: serialisation and restore policy.
 *
 * These cases are written adversarially: hostile payloads, hostile names,
 * out-of-range indexes, deleted files, revoked permissions and unavailable
 * storage. They exercise the production objects, not copies of the logic.
 */
class PlaybackSessionTest {

    private fun items(vararg names: String): List<SessionItem> =
        names.mapIndexed { index, name ->
            SessionItem(
                id = index + 1L,
                name = name,
                uri = "content://media/external/video/media/${index + 1}",
            )
        }

    @Test
    fun fullSessionRoundTripsIncludingQueuePositionStateSpeedAndSettings() {
        val session = PlaybackSession(
            items = items("Holiday 2026.mp4", "Concert.mkv", "Lecture.webm"),
            index = 1,
            positionMs = 723_456L,
            playing = false,
            speed = 1.25f,
            subtitleUri = "content://media/external/subtitles/9",
            aspectMode = "FILL",
        )
        val decoded = PlaybackSession.decode(session.encode())
        assertEquals(session, decoded)
    }

    @Test
    fun queueOrderAndIndexSurviveEncoding() {
        val session = PlaybackSession(items("a", "b", "c"), index = 2, 0L, true, 1f)
        val decoded = PlaybackSession.decode(session.encode())!!
        assertEquals(listOf("a", "b", "c"), decoded.items.map { it.name })
        assertEquals(2, decoded.index)
        assertEquals("c", decoded.current?.name)
    }

    @Test
    fun namesWithSeparatorsNewlinesTabsAndUnicodeCannotBreakParsing() {
        val hostile = "weird\u001Fname\nsecond\tline|pipe#hash?query💥"
        val session = PlaybackSession(items(hostile), index = 0, 10L, true, 1f)
        val decoded = PlaybackSession.decode(session.encode())
        assertEquals(hostile, decoded?.items?.get(0)?.name)
        assertEquals(1, decoded?.items?.size)
    }

    @Test
    fun blankNameFallsBackToAVideoLabel() {
        val raw = sessionRaw(
            listOf(SessionItem(3L, "", "content://media/external/video/media/3")),
        )
        assertEquals("Video", PlaybackSession.decode(raw)?.items?.get(0)?.name)
    }

    @Test
    fun hostileRecordsAreRejectedWithoutThrowing() {
        val bad = listOf(
            null,
            "",
            "   ",
            "not-a-session",
            "SKPS2",
            "SKPS2\n0",
            "SKPS2\n0\n0\n1\n1\n-\n-\n1",
            "SKPS1\n0\n0\n1\n1\n-\n0\n-\n-",
            "SKPS2\nabc\n0\n1\n1\n-\n0\n-\n-",
            "SKPS2\n0\n0\n1\n1\n-\n0\n999999\n1\t-\tL2NvbnRlbnQ6Ly9h",
            "SKPS2\n0\n0\n1\n1\n-\n0\n1\n1\t-\t---",
        )
        bad.forEach { raw ->
            assertNull("payload should be rejected: $raw", PlaybackSession.decode(raw))
        }
    }

    @Test
    fun outOfRangeIndexIsClampedToTheQueue() {
        val session = PlaybackSession(items("a", "b"), index = 7, 0L, true, 1f)
        val decoded = PlaybackSession.decode(session.encode())!!
        assertEquals(1, decoded.index)
        assertNotNull(decoded.current)
        assertEquals("b", decoded.current?.name)
    }

    @Test
    fun negativePositionAndSpeedAreNormalised() {
        val raw = sessionRaw(items("a"), index = 0, position = -5_000L, speed = 9.5f)
        val decoded = PlaybackSession.decode(raw)!!
        assertEquals(0L, decoded.positionMs)
        assertEquals("speed must clamp to the supported maximum", 2f, decoded.speed, 0f)
    }

    @Test
    fun nonFiniteAndZeroSpeedFallBackToNormal() {
        assertEquals(1f, PlaybackSession.normaliseSpeed(Float.NaN), 0f)
        assertEquals(1f, PlaybackSession.normaliseSpeed(Float.POSITIVE_INFINITY), 0f)
        assertEquals(0.25f, PlaybackSession.normaliseSpeed(0f), 0f)
        assertEquals(1.5f, PlaybackSession.normaliseSpeed(1.5f), 0f)
    }

    @Test
    fun oneCorruptQueueLineDoesNotLoseTheRestOfTheQueue() {
        val raw = "SKPS2\n1\n0\n1\n1\nMTA4MA\n-\n3\n" +
            "1\tQQ\tY29udGVudDovL2EvMQ\n" +
            "broken-line-without-tabs\n" +
            "3\tQw\tY29udGVudDovL2EvMw\n"
        val decoded = PlaybackSession.decode(raw)!!
        assertEquals(2, decoded.items.size)
        assertEquals("A", decoded.items[0].name)
        assertEquals("C", decoded.items[1].name)
        // Two items survived, so an index of 1 is valid and points at C.
        assertEquals("C", decoded.current?.name)
    }

    // ---- restore policy -------------------------------------------------

    private fun session(
        names: List<String> = listOf("a", "b", "c"),
        index: Int = 1,
        positionMs: Long = 42_000L,
        playing: Boolean = true,
        speed: Float = 1.5f,
    ) = PlaybackSession(items(*names.toTypedArray()), index, positionMs, playing, speed)

    @Test
    fun availableSessionRestoresPositionPlayingStateAndSpeed() {
        val plan = SessionRestore.plan(session()) { ItemAvailability.AVAILABLE }
        assertEquals(RestoreStatus.RESTORED, plan.status)
        assertEquals(42_000L, plan.session?.positionMs)
        assertTrue(plan.session?.playing ?: false)
        assertEquals(1.5f, plan.session?.speed ?: 0f, 0f)
        assertEquals(1, plan.session?.index)
        assertNull(plan.message())
    }

    @Test
    fun deletedCurrentVideoOpensTheNearestSurvivorPausedAtTheStart() {
        val plan = SessionRestore.plan(session()) { uri ->
            if (uri.endsWith("/2")) ItemAvailability.MISSING else ItemAvailability.AVAILABLE
        }
        assertEquals(RestoreStatus.CURRENT_UNAVAILABLE, plan.status)
        val restored = plan.session!!
        assertEquals(0L, restored.positionMs)
        assertFalse("a replacement video must not autoplay", restored.playing)
        // The queue was a,b,c and b was the current video: the next survivor
        // (c) is opened at its start rather than the previous one.
        assertEquals("c", restored.current?.name)
        assertEquals(1, restored.index)
        assertEquals(2, restored.items.size)
        assertTrue(plan.message()!!.contains("next one"))
        assertFalse(plan.message()!!.contains("content://"))
    }

    @Test
    fun whenTheLastItemIsDeletedThePreviousSurvivorIsUsed() {
        val plan = SessionRestore.plan(session(names = listOf("a", "b", "c"), index = 2)) { uri ->
            if (uri.endsWith("/3")) ItemAvailability.MISSING else ItemAvailability.AVAILABLE
        }
        assertEquals(RestoreStatus.CURRENT_UNAVAILABLE, plan.status)
        assertEquals("b", plan.session?.current?.name)
        assertEquals(1, plan.session?.index)
    }

    @Test
    fun revokedPermissionIsReportedWithoutLeakingTheUri() {
        val plan = SessionRestore.plan(session()) { ItemAvailability.PERMISSION_DENIED }
        assertEquals(RestoreStatus.NOTHING_AVAILABLE, plan.status)
        assertNull(plan.session)
        assertTrue(plan.message()!!.contains("Storage access"))
        assertFalse(plan.message()!!.contains("content://"))
        assertFalse(plan.message()!!.contains("media/external"))
    }

    @Test
    fun unavailableStorageHasItsOwnMessage() {
        val plan = SessionRestore.plan(session()) { ItemAvailability.STORAGE_UNAVAILABLE }
        assertEquals(RestoreStatus.NOTHING_AVAILABLE, plan.status)
        assertTrue(plan.message()!!.contains("storage is unavailable"))
    }

    @Test
    fun partialQueueLossRemapsTheIndexToTheSameVideo() {
        val plan = SessionRestore.plan(session(names = listOf("a", "b", "c"), index = 2)) { uri ->
            // The first queue item was deleted; the current one still exists.
            if (uri.endsWith("/1")) ItemAvailability.MISSING else ItemAvailability.AVAILABLE
        }
        assertEquals(RestoreStatus.RESTORED, plan.status)
        assertEquals(1, plan.droppedCount)
        assertEquals(2, plan.session?.items?.size)
        assertEquals("c", plan.session?.current?.name)
        assertEquals(42_000L, plan.session?.positionMs)
        assertTrue(plan.message()!!.contains("Some videos"))
    }

    @Test
    fun nothingAvailableClearsTheSessionInsteadOfShowingABrokenPlayer() {
        val plan = SessionRestore.plan(session()) { ItemAvailability.MISSING }
        assertEquals(RestoreStatus.NOTHING_AVAILABLE, plan.status)
        assertNull(plan.session)
        assertEquals(3, plan.droppedCount)
    }

    @Test
    fun nullOrEmptySessionIsHandled() {
        assertNull(SessionRestore.plan(null) { ItemAvailability.AVAILABLE }.session)
        val empty = PlaybackSession(emptyList(), 0, 0L, true, 1f)
        assertEquals(RestoreStatus.NOTHING_AVAILABLE, SessionRestore.plan(empty) {
            ItemAvailability.AVAILABLE
        }.status)
    }

    @Test
    fun aProbeThatThrowsIsTreatedAsMissingNotAsACrash() {
        val plan = SessionRestore.plan(session()) { throw IllegalStateException("provider died") }
        assertEquals(RestoreStatus.NOTHING_AVAILABLE, plan.status)
        assertNull(plan.session)
    }

    @Test
    fun duplicateUrisKeepTheCorrectCurrentItem() {
        val duplicate = listOf(
            SessionItem(1L, "same", "content://media/external/video/media/1"),
            SessionItem(1L, "same", "content://media/external/video/media/1"),
            SessionItem(2L, "other", "content://media/external/video/media/2"),
        )
        val plan = SessionRestore.plan(
            PlaybackSession(duplicate, 2, 5_000L, true, 1f),
        ) { ItemAvailability.AVAILABLE }
        assertEquals("other", plan.session?.current?.name)
        assertEquals(2, plan.session?.index)
    }

    /** Builds an encoded record with full control over the numeric fields. */
    private fun sessionRaw(
        items: List<SessionItem>,
        index: Int = 0,
        position: Long = 0L,
        speed: Float = 1f,
    ): String {
        val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        fun enc(value: String) = encoder.encodeToString(value.toByteArray())
        return buildString {
            append("SKPS2\n").append(index).append('\n')
            append(position).append('\n').append(1).append('\n')
            append(speed).append('\n').append("-\n-\n")
            append(items.size).append('\n')
            items.forEach {
                append(it.id).append('\t').append(enc(it.name)).append('\t')
                    .append(enc(it.uri)).append('\n')
            }
        }
    }

    // ---- release gate: compact Bundle payload + merge --------------------

    @Test
    fun bundleSummaryIsSmallEvenForAFullQueue() {
        val big = PlaybackSession(
            items = (1..PlaybackSession.MAX_ITEMS).map { index ->
                SessionItem(
                    id = index.toLong(),
                    name = "A long film title number $index 1080p.mkv",
                    uri = "content://media/external/video/media/$index",
                )
            },
            index = 250,
            positionMs = 5_400_000L,
            playing = true,
            speed = 1.25f,
            aspectMode = "CROP",
            subtitleUri = "content://media/external/subtitles/42",
        )
        val encoded = com.skplayer.app.data.SessionSummary.from(big).encode()
        assertTrue(
            "Bundle payload must stay tiny, was ${encoded.length} bytes",
            encoded.length < 400,
        )
        // The durable record still carries the queue, so nothing is lost.
        assertEquals(500, PlaybackSession.decode(big.encode())?.items?.size)
    }

    @Test
    fun bundleSummaryRoundTripsEveryVolatileField() {
        val summary = com.skplayer.app.data.SessionSummary(
            index = 3,
            positionMs = 91_500L,
            playing = false,
            speed = 1.75f,
            aspectMode = "FILL",
            subtitleUri = "content://media/external/subtitles/7",
        )
        assertEquals(summary, com.skplayer.app.data.SessionSummary.decode(summary.encode()))
        val minimal = com.skplayer.app.data.SessionSummary(0, 0L, true, 1f)
        assertEquals(minimal, com.skplayer.app.data.SessionSummary.decode(minimal.encode()))
    }

    @Test
    fun hostileBundleSummaryIsRejectedWithoutThrowing() {
        val bad = listOf(
            null,
            "",
            "   ",
            "SKS1",
            "SKS1|0|0|1|1",
            "SKPS2\n0\n0\n1\n1\n-\n-\n1",
            "SKS1|abc|0|1|1|-|-",
            "SKS1|0|abc|1|1|-|-",
            "SKS1|0|0|maybe|1|-|-",
            "SKS1|0|0|1|abc|-|-",
            "SKS1|0|0|1|1|-|-|extra",
            "SKS1|0|0|1|1|!!!|!!!",
        )
        bad.forEach { raw ->
            assertNull("payload should be rejected: $raw", com.skplayer.app.data.SessionSummary.decode(raw))
        }
    }

    @Test
    fun mergeKeepsTheDurableQueueAndTakesTheFresherState() {
        val durable = PlaybackSession(
            items = items("a", "b", "c"),
            index = 1,
            positionMs = 1_000L,
            playing = true,
            speed = 1f,
            aspectMode = "FIT",
        )
        val summary = com.skplayer.app.data.SessionSummary(
            index = 2,
            positionMs = 88_000L,
            playing = false,
            speed = 1.5f,
            aspectMode = "FILL",
            subtitleUri = "content://media/external/subtitles/5",
        )
        val merged = com.skplayer.app.data.SessionSummary.merge(summary, durable)!!
        assertEquals(3, merged.items.size)
        assertEquals(2, merged.index)
        assertEquals("c", merged.current?.name)
        assertEquals(88_000L, merged.positionMs)
        assertFalse(merged.playing)
        assertEquals(1.5f, merged.speed, 0f)
        assertEquals("FILL", merged.aspectMode)
        assertEquals("content://media/external/subtitles/5", merged.subtitleUri)
    }

    @Test
    fun mergeClampsAnIndexPastTheSurvivingQueue() {
        val durable = PlaybackSession(items("a", "b"), index = 0, 0L, true, 1f)
        val summary = com.skplayer.app.data.SessionSummary(99, 10L, true, 1f)
        val merged = com.skplayer.app.data.SessionSummary.merge(summary, durable)!!
        assertEquals(1, merged.index)
        assertEquals("b", merged.current?.name)
    }

    @Test
    fun summaryAloneRestoresNothingBecauseTheQueueIsDurable() {
        val summary = com.skplayer.app.data.SessionSummary(0, 500L, true, 1f)
        assertNull(com.skplayer.app.data.SessionSummary.merge(summary, null))
        assertNull(
            com.skplayer.app.data.SessionSummary.merge(
                summary,
                PlaybackSession(emptyList(), 0, 0L, true, 1f),
            ),
        )
    }

    @Test
    fun durableRecordAloneIsEnoughWhenTheBundleWasLost() {
        val durable = PlaybackSession(items("a", "b"), index = 1, 7_000L, false, 1f)
        assertEquals(durable, com.skplayer.app.data.SessionSummary.merge(null, durable))
    }

    @Test
    fun restoredSubtitleAndAspectSurviveTheWholeProductionPath() {
        // encode -> durable store payload, summary -> Bundle payload, then the
        // recreation path merges both exactly as MainActivity does.
        val original = PlaybackSession(
            items = items("a"),
            index = 0,
            positionMs = 12_345L,
            playing = false,
            speed = 0.75f,
            subtitleUri = "content://media/external/subtitles/2",
            aspectMode = "ORIGINAL",
        )
        val durable = PlaybackSession.decode(original.encode())!!
        val bundle = com.skplayer.app.data.SessionSummary.decode(
            com.skplayer.app.data.SessionSummary.from(original).encode(),
        )
        val restored = com.skplayer.app.data.SessionSummary.merge(bundle, durable)!!
        assertEquals(original, restored)
    }

    @Test
    fun deletedFileOnColdStartStillDropsTheQueueAndReportsIt() {
        val stored = PlaybackSession(items("a", "b"), index = 1, 30_000L, true, 1f)
        val plan = SessionRestore.plan(stored) { uri ->
            if (uri.endsWith("/2")) ItemAvailability.MISSING else ItemAvailability.AVAILABLE
        }
        assertEquals(RestoreStatus.CURRENT_UNAVAILABLE, plan.status)
        assertEquals(1, plan.session?.items?.size)
        assertEquals(0L, plan.session?.positionMs)
        assertEquals("a", plan.session?.current?.name)
    }

    // ---- issue #1: queues larger than the serialised window --------------

    @Test
    fun queueLargerThanTheWindowStillRestoresTheCurrentItem() {
        val queue = (1..1_200).map { index ->
            SessionItem(
                id = index.toLong(),
                name = "film-$index.mkv",
                uri = "content://media/external/video/media/$index",
            )
        }
        val session = PlaybackSession(
            items = queue,
            index = 900,
            positionMs = 61_500L,
            playing = false,
            speed = 1.25f,
            aspectMode = "CROP",
        )
        val decoded = PlaybackSession.decode(session.encode())
        assertNotNull("a 1,200-item queue must not lose the whole session", decoded)
        assertEquals(PlaybackSession.MAX_ITEMS, decoded!!.items.size)
        assertEquals("the current item must survive the window", "film-901.mkv", decoded.current?.name)
        assertEquals(61_500L, decoded.positionMs)
        assertFalse(decoded.playing)
        assertEquals(1.25f, decoded.speed, 0f)
        assertEquals("CROP", decoded.aspectMode)
    }

    @Test
    fun windowKeepsTheCurrentItemWhenItSitsAtEitherEnd() {
        val queue = (1..800).map { index ->
            SessionItem(index.toLong(), "v$index", "content://media/external/video/media/$index")
        }
        val first = PlaybackSession.decode(PlaybackSession(queue, 0, 0L, true, 1f).encode())!!
        assertEquals("v1", first.current?.name)
        assertEquals(0, first.index)

        val last = PlaybackSession.decode(PlaybackSession(queue, 799, 0L, true, 1f).encode())!!
        assertEquals("v800", last.current?.name)
        assertEquals(PlaybackSession.MAX_ITEMS - 1, last.index)
    }

    @Test
    fun aSmallQueueIsNotWindowed() {
        val session = PlaybackSession(items("a", "b", "c"), index = 2, 5L, true, 1f)
        val decoded = PlaybackSession.decode(session.encode())!!
        assertEquals(3, decoded.items.size)
        assertEquals(2, decoded.index)
        assertEquals(session, decoded)
    }

    @Test
    fun aRecordDeclaringMoreItemsThanTheWindowStillDecodes() {
        // Written by an older build (or hostile): 600 declared, 600 lines.
        val encoder = java.util.Base64.getUrlEncoder().withoutPadding()
        fun enc(value: String) = encoder.encodeToString(value.toByteArray())
        val raw = buildString {
            append("SKPS2\n0\n7000\n1\n1\n-\n-\n600\n")
            (1..600).forEach { index ->
                append(index).append('\t').append(enc("v$index")).append('\t')
                    .append(enc("content://media/external/video/media/$index")).append('\n')
            }
        }
        val decoded = PlaybackSession.decode(raw)
        assertNotNull(decoded)
        assertEquals(PlaybackSession.MAX_ITEMS, decoded!!.items.size)
        assertEquals(7_000L, decoded.positionMs)
    }

    @Test
    fun aHostileDeclaredCountIsStillRejected() {
        assertNull(PlaybackSession.decode("SKPS2\n0\n0\n1\n1\n-\n-\n100001\n1\tQQ\tYQ"))
        assertNull(PlaybackSession.decode("SKPS2\n0\n0\n1\n1\n-\n-\n0\n1\tQQ\tYQ"))
    }

    // ---- issue #3: only the probed payload may be deleted -----------------

    @Test
    fun onlyTheExactProbedRecordMayBeDeleted() {
        val probed = sessionOf(items("a", "b"), index = 1, positionMs = 30_000L)
        val identical = PlaybackSession.decode(probed.encode())!!
        assertTrue(SessionRestore.mayClearStored(probed, identical))

        // A newer session was written while the probe was running.
        val newer = probed.copy(positionMs = 31_000L)
        assertFalse(SessionRestore.mayClearStored(probed, newer))
        val differentQueue = probed.copy(items = items("a"), index = 0)
        assertFalse(SessionRestore.mayClearStored(probed, differentQueue))

        // Nothing to delete, or nothing was probed.
        assertFalse(SessionRestore.mayClearStored(probed, null))
        assertFalse(SessionRestore.mayClearStored(null, probed))
    }

    private fun sessionOf(
        items: List<SessionItem>,
        index: Int = 1,
        positionMs: Long = 42_000L,
        playing: Boolean = true,
        speed: Float = 1.5f,
    ) = PlaybackSession(items, index, positionMs, playing, speed)

    // ---- round 7: the fixes above must themselves be total ----------------

    @Test
    fun encodingAnEmptySessionDoesNotThrow() {
        val empty = PlaybackSession(emptyList(), 0, 0L, true, 1f)
        val raw = empty.encode()
        assertTrue(raw.startsWith("SKPS2"))
        // Nothing to restore, but the record must never crash the writer.
        assertNull(PlaybackSession.decode(raw))
    }

    @Test
    fun aRecordThatDiffersOutsideTheWindowIsStillTreatedAsDifferent() {
        val queue = (1..600).map { index ->
            SessionItem(index.toLong(), "v$index", "content://media/external/video/media/$index")
        }
        val probed = PlaybackSession(queue, 500, 1_000L, true, 1f)
        // Same serialised window (both are windowed around the same item) but a
        // different queue tail: value equality still separates them.
        val longerTail = probed.copy(items = queue + SessionItem(999L, "extra", "content://media/x/999"))
        assertFalse(SessionRestore.mayClearStored(probed, longerTail))
        assertTrue(SessionRestore.mayClearStored(probed, probed.copy()))
    }
}
