package com.skplayer.app

import androidx.media3.common.Player
import com.skplayer.app.playback.PlaybackNavigation
import com.skplayer.app.playback.PlaylistQueuePolicy
import com.skplayer.app.playback.QueueItem
import com.skplayer.app.playback.QueueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Round-2 integration audit: navigation, repeat semantics and queue/timeline
 * consistency. These exercise the production policy objects the player uses.
 */
class P3AuditRoundTwoTest {

    // ---- competing next/previous (single routing rule) --------------------

    @Test
    fun theQueueWinsWheneverTheEngineTimelineHoldsTheQueue() {
        assertEquals(
            PlaybackNavigation.Target.QUEUE,
            PlaybackNavigation.decide(queueSize = 5, engineSize = 5, hasCallback = true),
        )
        // A one-item engine with no library callback can still use the queue.
        assertEquals(
            PlaybackNavigation.Target.QUEUE,
            PlaybackNavigation.decide(queueSize = 3, engineSize = 1, hasCallback = false),
        )
    }

    @Test
    fun aSingleItemPlaybackStillUsesTheLibraryCallback() {
        assertEquals(
            PlaybackNavigation.Target.LIBRARY,
            PlaybackNavigation.decide(queueSize = 1, engineSize = 1, hasCallback = true),
        )
        assertEquals(
            "nothing to navigate to",
            PlaybackNavigation.Target.NONE,
            PlaybackNavigation.decide(queueSize = 0, engineSize = 1, hasCallback = false),
        )
    }

    // ---- repeat: labels and cycling from the real Media3 constants --------

    @Test
    fun repeatLabelsComeFromTheActualMedia3Constants() {
        assertEquals("Off", PlaybackNavigation.repeatLabel(Player.REPEAT_MODE_OFF))
        assertEquals("One", PlaybackNavigation.repeatLabel(Player.REPEAT_MODE_ONE))
        assertEquals("All", PlaybackNavigation.repeatLabel(Player.REPEAT_MODE_ALL))
        // An unknown value must not claim a mode.
        assertEquals("Off", PlaybackNavigation.repeatLabel(99))
        assertEquals(
            listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL),
            PlaybackNavigation.repeatModes,
        )
    }

    @Test
    fun repeatCyclingIsAClosedLoopOverTheThreeModes() {
        var mode = Player.REPEAT_MODE_OFF
        val seen = mutableListOf<Int>()
        repeat(3) {
            seen += mode
            mode = PlaybackNavigation.nextRepeatMode(mode)
        }
        assertEquals(
            listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL),
            seen,
        )
        assertEquals("the cycle returns to Off", Player.REPEAT_MODE_OFF, mode)
        // An unknown value restarts the cycle instead of looping on nonsense.
        assertEquals(Player.REPEAT_MODE_OFF, PlaybackNavigation.nextRepeatMode(42))
    }

    // ---- queue/timeline consistency --------------------------------------

    @Test
    fun selectingAQueueIndexKeepsTheQueueAndIndexInStep() {
        val state = PlaylistQueuePolicy.setAll(
            items = listOf(
                QueueItem("uri:a", "A"),
                QueueItem("uri:b", "B"),
                QueueItem("uri:c", "C"),
            ),
            index = 0,
        )
        val second = PlaylistQueuePolicy.select(state, 1)
        assertEquals("B", second.current?.title)
        // Out-of-range selections are ignored rather than clamping to a wrong item.
        assertEquals(second, PlaylistQueuePolicy.select(second, 9))
        assertEquals(second, PlaylistQueuePolicy.select(second, -1))
    }

    @Test
    fun anEmptyQueueCannotBecomeCurrentByAccident() {
        val empty = QueueState()
        assertFalse(empty.hasNext)
        assertFalse(empty.hasPrevious)
        assertEquals(empty, PlaylistQueuePolicy.next(empty))
        assertEquals(empty, PlaylistQueuePolicy.previous(empty))
        assertEquals(empty, PlaylistQueuePolicy.select(empty, 0))
    }

    @Test
    fun advancingPastTheEndWithRepeatAllWrapsToTheFirstItem() {
        val state = PlaylistQueuePolicy.setAll(
            items = listOf(QueueItem("uri:a", "A"), QueueItem("uri:b", "B")),
            index = 1,
            repeat = Player.REPEAT_MODE_ALL,
        )
        assertEquals("A", PlaylistQueuePolicy.next(state).current?.title)
        assertTrue(state.hasNext)
    }

    @Test
    fun repeatOneKeepsTheIndexButThePlayerLoopsTheItem() {
        val state = PlaylistQueuePolicy.setAll(
            items = listOf(QueueItem("uri:a", "A"), QueueItem("uri:b", "B")),
            index = 0,
            repeat = Player.REPEAT_MODE_ONE,
        )
        assertEquals(0, PlaylistQueuePolicy.next(state).index)
        assertEquals(0, PlaylistQueuePolicy.previous(state).index)
        // The engine still reports "next" exists because the item repeats.
        assertTrue(state.hasNext)
    }
}
