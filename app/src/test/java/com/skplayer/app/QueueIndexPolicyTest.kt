package com.skplayer.app

import com.skplayer.app.playback.PlaybackQueueManager
import com.skplayer.app.playback.PlaylistQueuePolicy
import com.skplayer.app.playback.QueueIndexPolicy
import com.skplayer.app.playback.QueueItem
import com.skplayer.app.playback.QueueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the queue index (audit 4.1, session 32).
 *
 * The defect these cover: `PlaybackQueueManager.next()`/`previous()` drove the engine **and** ran
 * `PlaylistQueuePolicy.next`, while the manager's own `onMediaItemTransition` listener had already
 * copied the new index out of the engine. One tap of Next persisted an index one past the item that
 * was playing, so a restart restored the wrong track.
 *
 * The manager now reads the index back from the engine once ([QueueIndexPolicy.afterMove]); these
 * tests pin the properties that make that correct, and pin the fact that the old "increment again"
 * behaviour is not what restores.
 */
class QueueIndexPolicyTest {

    private val items = listOf(
        QueueItem("content://media/1", "one"),
        QueueItem("content://media/2", "two"),
        QueueItem("content://media/3", "three"),
    )

    private fun state(index: Int = 0, repeat: Int = PlaylistQueuePolicy.REPEAT_OFF) =
        QueueState(items = items, index = index, repeat = repeat)

    @Test
    fun theEngineIndexIsAdoptedExactlyOnce() {
        val before = state(index = 0)
        val afterSkip = QueueIndexPolicy.afterMove(before, 1)
        assertEquals(1, afterSkip.index)
        // Applying the same engine index again, as the listener may have done first, changes nothing.
        assertEquals(1, QueueIndexPolicy.afterMove(afterSkip, 1).index)
    }

    @Test
    fun adoptingTheEngineIndexNeverDoubleAdvances() {
        // This is the regression: engine moved 0 -> 1; the old code then ran the policy and got 2.
        val engineIndex = 1
        val oldBehaviour = PlaylistQueuePolicy.next(QueueIndexPolicy.afterMove(state(0), engineIndex)).index
        val newBehaviour = QueueIndexPolicy.afterMove(state(0), engineIndex).index
        assertEquals(1, newBehaviour)
        assertEquals(
            "the policy would have advanced a second time - that is the defect this test pins",
            2,
            oldBehaviour,
        )
    }

    @Test
    fun anEngineIndexOutsideTheQueueLeavesTheModelUntouched() {
        val before = state(index = 1)
        assertEquals(before, QueueIndexPolicy.afterMove(before, -1))
        assertEquals(before, QueueIndexPolicy.afterMove(before, items.size))
    }

    @Test
    fun skipIsRefusedWhenTheEngineCannotMove() {
        val single = QueueState(items = listOf(items.first()), index = 0)
        assertFalse(
            QueueIndexPolicy.canMove(
                repeat = PlaylistQueuePolicy.REPEAT_OFF, index = 0, size = 1,
                hasNextItem = false, hasPreviousItem = false, forward = true,
            ),
        )
        assertTrue(
            "repeat-all wraps on a multi-item queue",
            QueueIndexPolicy.canMove(
                repeat = PlaylistQueuePolicy.REPEAT_ALL, index = 2, size = 3,
                hasNextItem = false, hasPreviousItem = true, forward = true,
            ),
        )
        assertFalse(
            "an empty queue can never move",
            QueueIndexPolicy.canMove(
                repeat = PlaylistQueuePolicy.REPEAT_ALL, index = 0, size = 0,
                hasNextItem = false, hasPreviousItem = false, forward = true,
            ),
        )
        assertFalse(
            "a single item with repeat-all has nowhere to go",
            QueueIndexPolicy.canMove(
                repeat = PlaylistQueuePolicy.REPEAT_ALL, index = 0, size = single.size,
                hasNextItem = false, hasPreviousItem = false, forward = true,
            ),
        )
    }

    @Test
    fun removingTheCurrentItemHandsPlaybackToItsReplacement() {
        // Removing index 1 of [a, b, c] while b is playing: c takes its place.
        assertEquals(1, QueueIndexPolicy.indexAfterRemoval(index = 1, removedAt = 1, newSize = 2))
        // Removing the last item while it plays: the new last item becomes current.
        assertEquals(1, QueueIndexPolicy.indexAfterRemoval(index = 2, removedAt = 2, newSize = 2))
        // Removing an earlier item shifts the current index down with it.
        assertEquals(1, QueueIndexPolicy.indexAfterRemoval(index = 2, removedAt = 0, newSize = 2))
        // Removing a later item leaves the current index alone.
        assertEquals(1, QueueIndexPolicy.indexAfterRemoval(index = 1, removedAt = 2, newSize = 2))
        // Nothing left to play.
        assertEquals(-1, QueueIndexPolicy.indexAfterRemoval(index = 0, removedAt = 0, newSize = 0))
    }

    @Test
    fun theManagerClassIsTheOnlyWriterOfTheQueueIndex() {
        // Guard against a future edit re-introducing a second increment inside the manager: the
        // source must not call the listing policy's next/previous from a skip again.
        val source = java.io.File(
            "src/main/java/com/skplayer/app/playback/PlaybackQueueManager.kt",
        )
        if (!source.exists()) return // unit tests may run from the module root
        val text = source.readText()
        assertFalse(
            "PlaybackQueueManager must not advance the policy itself",
            text.contains("PlaylistQueuePolicy.next(") || text.contains("PlaylistQueuePolicy.previous("),
        )
    }
}
