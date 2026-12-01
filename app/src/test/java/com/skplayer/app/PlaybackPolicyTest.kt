package com.skplayer.app

import com.skplayer.app.ui.playbackStatusText
import com.skplayer.app.ui.shouldAutoEnterPip
import com.skplayer.app.ui.sleepMenuLabel
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.shouldAutoHide
import com.skplayer.app.ui.showsCentrePlay
import com.skplayer.app.ui.nextRepeatIndex
import com.skplayer.app.ui.pipRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackPolicyTest {

    @Test
    fun repeatQueueWrapsAtTheEndAndDoesNotAdvanceSingleItemQueue() {
        assertEquals(0, nextRepeatIndex(2, 3))
        assertEquals(2, nextRepeatIndex(1, 3))
        assertNull(nextRepeatIndex(0, 1))
        assertNull(nextRepeatIndex(-1, 3))
    }

    @Test
    fun pipRatioIsClampedToSupportedBounds() {
        assertEquals(239 to 100, pipRatio(3000, 1000))
        assertEquals(100 to 239, pipRatio(1000, 3000))
        assertEquals(1920 to 1080, pipRatio(1920, 1080))
        assertNull(pipRatio(0, 1080))
    }

    @Test
    fun localReadyShowsNothingEvenIfHintWasRaised() {
        assertNull(
            playbackStatusText(
                isNetwork = false,
                playbackStarted = true,
                showInitHint = true,
                buffering = true,
                hasError = false,
            )
        )
    }

    @Test
    fun localStartShowsNothingBeforeTheHintThreshold() {
        assertNull(
            playbackStatusText(false, playbackStarted = false, showInitHint = false, buffering = true, hasError = false)
        )
    }

    @Test
    fun localSlowStartShowsPreparing() {
        assertEquals(
            "Preparing video…",
            playbackStatusText(false, playbackStarted = false, showInitHint = true, buffering = true, hasError = false),
        )
    }

    @Test
    fun networkNotStartedShowsConnecting() {
        assertEquals(
            "Connecting…",
            playbackStatusText(true, playbackStarted = false, showInitHint = true, buffering = false, hasError = false),
        )
    }

    @Test
    fun networkBufferingShowsBuffering() {
        assertEquals(
            "Buffering…",
            playbackStatusText(true, playbackStarted = true, showInitHint = true, buffering = true, hasError = false),
        )
    }

    @Test
    fun networkReadyShowsNothing() {
        assertNull(
            playbackStatusText(true, playbackStarted = true, showInitHint = false, buffering = false, hasError = false)
        )
    }

    @Test
    fun errorHidesEveryStatus() {
        assertNull(
            playbackStatusText(true, playbackStarted = true, showInitHint = true, buffering = true, hasError = true)
        )
    }

    @Test
    fun autoPipOnlyWhenActivelyPlaying() {
        assertTrue(shouldAutoEnterPip(true, true, false, false))
        assertFalse(shouldAutoEnterPip(false, true, false, false))
        assertFalse(shouldAutoEnterPip(true, false, false, false))
        assertFalse(shouldAutoEnterPip(true, true, true, false))
        assertFalse(shouldAutoEnterPip(true, true, false, true))
    }

    @Test
    fun sleepLabelShowsTheLiveCountdown() {
        assertEquals("Sleep timer", sleepMenuLabel(0, 0))
        assertEquals("Sleep · 15 min", sleepMenuLabel(15, 0))
        assertEquals("Sleep · 12:05 left", sleepMenuLabel(15, 725))
        assertEquals("Sleep · 0:07 left", sleepMenuLabel(1, 7))
    }

    @Test
    fun librarySortCyclesThroughEveryOrder() {
        var sort = LibrarySort.NEWEST
        val seen = mutableListOf(sort)
        repeat(LibrarySort.entries.size - 1) {
            sort = sort.next()
            seen += sort
        }
        assertEquals(LibrarySort.entries.toList(), seen)
        assertEquals(LibrarySort.NEWEST, sort.next())
    }

    // BUG06: no auto-hide while any gesture, panel, lock or PiP owns the screen.
    @Test
    fun autoHideWaitsForGesturesToFinish() {
        assertTrue(shouldAutoHide(true, true, false, false, false, false, false))
        assertFalse(shouldAutoHide(true, true, gestureActive = true, false, false, false, false))
        assertFalse(shouldAutoHide(true, true, false, longPress = true, false, false, false))
        assertFalse(shouldAutoHide(true, true, false, false, panelOpen = true, false, false))
        assertFalse(shouldAutoHide(true, true, false, false, false, locked = true, false))
        assertFalse(shouldAutoHide(true, true, false, false, false, false, inPip = true))
        assertFalse(shouldAutoHide(playing = false, true, false, false, false, false, false))
        assertFalse(shouldAutoHide(true, controlsVisible = false, false, false, false, false, false))
    }

    // BUG01: never two Play/Pause controls at once.
    @Test
    fun centrePlayNeverCoexistsWithTheTransportDeck() {
        assertFalse(showsCentrePlay(true, false, false, false, true, false, false))
        assertFalse(showsCentrePlay(true, true, false, false, true, false, false))
        assertTrue(showsCentrePlay(false, false, false, false, true, false, false))
        assertFalse(showsCentrePlay(false, true, false, false, true, false, false))
        assertFalse(showsCentrePlay(false, false, true, false, true, false, false))
        assertFalse(showsCentrePlay(false, false, false, false, false, false, false))
        assertFalse(showsCentrePlay(false, false, false, false, true, true, false))
        assertFalse(showsCentrePlay(false, false, false, false, true, false, true))
    }
}
