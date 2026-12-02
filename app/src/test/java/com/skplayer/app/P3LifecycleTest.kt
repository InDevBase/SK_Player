package com.skplayer.app

import com.skplayer.app.playback.EngineOwner
import com.skplayer.app.playback.MediaItems
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaylistQueuePolicy
import com.skplayer.app.playback.QueueItem
import com.skplayer.app.playback.QueueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P3 lifecycle hardening and the persistent queue. These exercise the production
 * policy objects the player, the library and the service all call.
 */
class P3LifecycleTest {

    // ---- P3-02: ownership transitions ------------------------------------

    @Test
    fun theOwnerFollowsTheBackgroundAudioSwitch() {
        assertEquals(EngineOwner.BACKGROUND, PlaybackOwnershipPolicy.desiredOwner(true))
        assertEquals(EngineOwner.LOCAL, PlaybackOwnershipPolicy.desiredOwner(false))
    }

    @Test
    fun switchingOwnerAlwaysReleasesThePreviousEngine() {
        val toBackground = PlaybackOwnershipPolicy.next(EngineOwner.LOCAL, EngineOwner.BACKGROUND)
        assertTrue("local engine must stop first", toBackground.releasePrevious)
        assertTrue(toBackground.startService)
        assertFalse(toBackground.stopService)

        val toLocal = PlaybackOwnershipPolicy.next(EngineOwner.BACKGROUND, EngineOwner.LOCAL)
        assertTrue(toLocal.releasePrevious)
        assertTrue("the service must stop", toLocal.stopService)
        assertFalse(toLocal.startService)
    }

    @Test
    fun enteringTheSameOwnerDoesNotReleaseAnything() {
        val same = PlaybackOwnershipPolicy.next(EngineOwner.BACKGROUND, EngineOwner.BACKGROUND)
        assertFalse(same.releasePrevious)
        assertFalse(same.startService)
        assertFalse(same.stopService)
        // From NONE there is nothing to release either.
        val first = PlaybackOwnershipPolicy.next(EngineOwner.NONE, EngineOwner.BACKGROUND)
        assertFalse(first.releasePrevious)
        assertTrue(first.startService)
    }

    @Test
    fun leavingThePlayerEndsALocalEngineButNotBackgroundPlayback() {
        assertEquals(EngineOwner.NONE, PlaybackOwnershipPolicy.ownerOnScreenExit(EngineOwner.LOCAL))
        assertEquals(
            EngineOwner.BACKGROUND,
            PlaybackOwnershipPolicy.ownerOnScreenExit(EngineOwner.BACKGROUND),
        )
    }

    // ---- P3-05: safe display names ---------------------------------------

    @Test
    fun displayTitlesNeverExposeAPathOrAToken() {
        val network = MediaItems.displayTitle("https://cdn.example.com/v/movie.mp4?token=SECRET123")
        assertFalse(network.contains("SECRET123"))
        assertFalse(network.contains("token="))
        val local = MediaItems.displayTitle("content://media/external/video/media/42")
        assertFalse(local.isBlank())
        assertFalse("a raw content id is not a name", local.contains("content://"))
        // A caller-supplied title wins.
        assertEquals("Holiday", MediaItems.displayTitle("https://x/y", "Holiday"))
    }

    // ---- persistent queue -------------------------------------------------

    private fun items(vararg names: String) = names.map { QueueItem(uri = "uri:$it", title = it) }

    private fun state(vararg names: String, index: Int = 0, shuffle: Boolean = false, repeat: Int = 0) =
        QueueState(items = items(*names), index = index, shuffle = shuffle, repeat = repeat)

    @Test
    fun addingAppendsAndRejectsDuplicates() {
        val added = PlaylistQueuePolicy.add(QueueState(), QueueItem("uri:a", "A"))
        assertEquals(1, added.size)
        assertEquals("A", added.current?.title)
        val again = PlaylistQueuePolicy.add(added, QueueItem("uri:a", "A"))
        assertEquals("the same uri must not be queued twice", 1, again.size)
    }

    @Test
    fun playNextInsertsAfterTheCurrentItem() {
        val state = state("A", "B", "C", index = 1)
        val next = PlaylistQueuePolicy.add(state, QueueItem("uri:X", "X"), playNext = true)
        assertEquals(listOf("A", "B", "X", "C"), next.items.map { it.title })
        assertEquals("the current item stays current", "B", next.current?.title)
    }

    @Test
    fun removingBeforeCurrentShiftsTheIndex() {
        val state = state("A", "B", "C", index = 2)
        val removed = PlaylistQueuePolicy.remove(state, 0)
        assertEquals("C", removed.current?.title)
        assertEquals(1, removed.index)
    }

    @Test
    fun removingTheCurrentItemSelectsTheNextOne() {
        val state = state("A", "B", "C", index = 1)
        val removed = PlaylistQueuePolicy.remove(state, 1)
        assertEquals("C", removed.current?.title)
        // Removing the last item falls back to the new last one.
        val atEnd = PlaylistQueuePolicy.remove(state("A", "B", index = 1), 1)
        assertEquals("A", atEnd.current?.title)
        // Emptying the queue is safe.
        val empty = PlaylistQueuePolicy.remove(QueueState(items = items("A"), index = 0), 0)
        assertTrue(empty.items.isEmpty())
        assertNull(empty.current)
    }

    @Test
    fun reorderKeepsPointingAtTheSameTrack() {
        // Move the current item (B) to the front: it must still be current.
        val moved = PlaylistQueuePolicy.move(state("A", "B", "C", index = 1), from = 1, to = 0)
        assertEquals(listOf("B", "A", "C"), moved.items.map { it.title })
        assertEquals("B", moved.current?.title)

        // Moving an earlier item past the current one keeps the current track.
        val shifted = PlaylistQueuePolicy.move(state("A", "B", "C", index = 1), from = 0, to = 2)
        assertEquals(listOf("B", "C", "A"), shifted.items.map { it.title })
        assertEquals("B", shifted.current?.title)
        // Out-of-range moves are no-ops.
        assertEquals(shifted, PlaylistQueuePolicy.move(shifted, 5, 0))
    }

    @Test
    fun nextAndPreviousHonourRepeatModes() {
        val off = state("A", "B", index = 1)
        assertEquals("B", PlaylistQueuePolicy.next(off).current?.title)
        assertEquals("A", PlaylistQueuePolicy.previous(off).current?.title)

        // Media3 numbering: REPEAT_MODE_ALL == 2 (previously mis-mapped to 1)
        val all = state("A", "B", index = 1, repeat = 2)
        assertEquals("A", PlaylistQueuePolicy.next(all).current?.title)
        val wrapBack = PlaylistQueuePolicy.previous(state("A", "B", index = 0, repeat = 2))
        assertEquals("B", wrapBack.current?.title)

        // Repeat-one does not move the index at all.
        val one = state("A", "B", index = 0, repeat = 1)
        assertEquals(0, PlaylistQueuePolicy.next(one).index)
        assertEquals(0, PlaylistQueuePolicy.previous(one).index)
    }

    @Test
    fun hasNextAndHasPreviousMatchTheRepeatMode() {
        val end = state("A", "B", index = 1)
        assertFalse(end.hasNext)
        assertTrue(PlaylistQueuePolicy.setRepeat(end, 2).hasNext)
        assertTrue(QueueState().let { !it.hasNext && !it.hasPrevious })
    }

    @Test
    fun theQueueSurvivesSerialisationIncludingUnicodeAndSpecialCharacters() {
        val original = QueueState(
            items = listOf(
                QueueItem("content://x/1", "Amélie · 2001", "content://subs/1"),
                QueueItem("https://h/v?a=1&b=2", "A|B\u001Fname", null),
            ),
            index = 1,
            shuffle = true,
            repeat = 2,
        )
        val restored = PlaylistQueuePolicy.decode(PlaylistQueuePolicy.encode(original))
        assertEquals(original.items, restored.items)
        assertEquals(1, restored.index)
        assertTrue(restored.shuffle)
        assertEquals(2, restored.repeat)
    }

    @Test
    fun malformedPersistedQueuesDecodeToEmptyInsteadOfCrashing() {
        listOf(null, "", "junk", "q1\u001Fbad", "q2\u001F0\u001Ffalse\u001F0\u001F", "\u001F\u001F\u001F\u001F")
            .forEach { raw ->
                val decoded = PlaylistQueuePolicy.decode(raw)
                assertTrue("raw=$raw", decoded.items.isEmpty())
                assertEquals(0, decoded.index)
            }
    }

    @Test
    fun setAllClampsTheIndexAndDropsDuplicates() {
        val state = PlaylistQueuePolicy.setAll(
            items = listOf(
                QueueItem("uri:a", "A"),
                QueueItem("uri:a", "A again"),
                QueueItem("uri:b", "B"),
            ),
            index = 99,
        )
        assertEquals(2, state.items.size)
        assertEquals("the last item is selected when the index is out of range", 1, state.index)
        assertEquals("B", state.current?.title)
    }

    // ---- L05/L06: ownership side-effect ordering -------------------------

    @Test
    fun theServiceStopsBeforeTheEngineIsReleased() {
        val toLocal = PlaybackOwnershipPolicy.next(EngineOwner.BACKGROUND, EngineOwner.LOCAL)
        val steps = PlaybackOwnershipPolicy.steps(toLocal)
        assertEquals(
            listOf(
                PlaybackOwnershipPolicy.Step.STOP_SERVICE,
                PlaybackOwnershipPolicy.Step.RELEASE_ENGINE,
            ),
            steps,
        )
        // The invariant that matters: release never precedes the service stop.
        assertTrue(
            steps.indexOf(PlaybackOwnershipPolicy.Step.STOP_SERVICE) <
                steps.indexOf(PlaybackOwnershipPolicy.Step.RELEASE_ENGINE),
        )
    }

    @Test
    fun enteringBackgroundAudioReleasesTheLocalEngineThenStartsTheService() {
        val steps = PlaybackOwnershipPolicy.steps(
            PlaybackOwnershipPolicy.next(EngineOwner.LOCAL, EngineOwner.BACKGROUND),
        )
        assertEquals(
            listOf(
                PlaybackOwnershipPolicy.Step.RELEASE_ENGINE,
                PlaybackOwnershipPolicy.Step.START_SERVICE,
            ),
            steps,
        )
    }

    @Test
    fun aSameOwnerEntryPerformsNoSideEffectsAtAll() {
        assertTrue(
            PlaybackOwnershipPolicy.steps(
                PlaybackOwnershipPolicy.next(EngineOwner.BACKGROUND, EngineOwner.BACKGROUND),
            ).isEmpty(),
        )
        assertTrue(
            PlaybackOwnershipPolicy.steps(
                PlaybackOwnershipPolicy.next(EngineOwner.NONE, EngineOwner.LOCAL),
            ).isEmpty(),
        )
    }
}
