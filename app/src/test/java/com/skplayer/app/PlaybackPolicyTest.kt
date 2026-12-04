package com.skplayer.app

import com.skplayer.app.ui.playbackStatusText
import com.skplayer.app.ui.shouldAutoEnterPip
import com.skplayer.app.ui.sleepMenuLabel
import com.skplayer.app.ui.LibrarySort
import com.skplayer.app.ui.shouldAutoHide
import com.skplayer.app.ui.showsCentrePlay
import com.skplayer.app.ui.TimeLabelMode
import com.skplayer.app.ui.codecShortName
import com.skplayer.app.ui.formatTimeLabel
import com.skplayer.app.ui.timeLabelDescription
import com.skplayer.app.ui.nextRepeatIndex
import com.skplayer.app.ui.pipRatio
import com.skplayer.app.ui.playWhenReadyFor
import com.skplayer.app.ui.startPositionFor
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

    // ---- issue #2: an explicit restore is authoritative -------------------

    @Test
    fun aRestoredZeroPositionIsNeverReplacedByStaleHistory() {
        val start = startPositionFor(
            sameVideo = false,
            currentPositionMs = 0L,
            startFromBeginning = false,
            restorePending = true,
            restorePositionMs = 0L,
            savedPositionMs = 91_000L,
        )
        assertEquals("history must not win over an explicit 0", 0L, start)
    }

    @Test
    fun aRestoredPositionBeatsHistory() {
        assertEquals(
            12_345L,
            startPositionFor(false, 0L, false, true, 12_345L, 91_000L),
        )
        // A missing restore value inside a pending restore still means "start".
        assertEquals(0L, startPositionFor(false, 0L, false, true, null, 91_000L))
    }

    @Test
    fun withoutARestoreTheHistoryPositionIsStillUsed() {
        assertEquals(91_000L, startPositionFor(false, 0L, false, false, null, 91_000L))
    }

    @Test
    fun startFromBeginningBeatsHistoryAndRestore() {
        // sameVideo wins first: a re-composition of the video on screen never
        // jumps back to 0.
        assertEquals(45_000L, startPositionFor(true, 45_000L, true, true, 12_345L, 91_000L))
        // A newly opened video with the "play from start" flag always starts at 0.
        assertEquals(0L, startPositionFor(false, 0L, true, false, null, 91_000L))
        assertEquals(0L, startPositionFor(false, 0L, true, true, 12_345L, 91_000L))
    }

    @Test
    fun theSameVideoKeepsItsLivePosition() {
        assertEquals(45_000L, startPositionFor(true, 45_000L, false, true, 12_345L, 91_000L))
    }

    @Test
    fun aRestoredPausedStateStaysPaused() {
        assertFalse(playWhenReadyFor(false, wasPlaying = true, restorePending = true, restorePlaying = false))
        assertTrue(playWhenReadyFor(false, wasPlaying = false, restorePending = true, restorePlaying = true))
        // No restore pending: the queue default applies.
        assertTrue(playWhenReadyFor(false, wasPlaying = true, restorePending = false, restorePlaying = null))
        // Same video: never overridden by a restore value.
        assertTrue(playWhenReadyFor(true, wasPlaying = true, restorePending = true, restorePlaying = false))
    }

    // ---- P2: decoder indicator -------------------------------------------

    @Test
    fun codecShortNameCoversTheCommonVideoTypes() {
        assertEquals("H.264", codecShortName("video/avc"))
        assertEquals("HEVC", codecShortName("video/hevc"))
        assertEquals("VP9", codecShortName("video/x-vnd.on2.vp9"))
        assertEquals("VP8", codecShortName("video/x-vnd.on2.vp8"))
        assertEquals("AV1", codecShortName("video/av01"))
        assertEquals("MPEG-4", codecShortName("video/mp4v-es"))
        assertEquals("MPEG-2", codecShortName("video/mpeg2"))
        assertEquals("H.263", codecShortName("video/3gpp"))
    }

    @Test
    fun codecShortNameIsCaseInsensitiveAndBlankForUnknownTypes() {
        assertEquals("HEVC", codecShortName(" VIDEO/HEVC "))
        assertNull(codecShortName(null))
        assertNull(codecShortName(""))
        assertNull(codecShortName("   "))
        assertNull(codecShortName("audio/mp4a-latm"))
        assertNull(codecShortName("application/octet-stream"))
    }

    // ---- P2: MX-documented elapsed/remaining toggle ----------------------

    @Test
    fun theTimeLabelTogglesBetweenElapsedAndRemaining() {
        assertEquals("05:00", formatTimeLabel(TimeLabelMode.ELAPSED, 300_000L, 600_000L))
        assertEquals("-05:00", formatTimeLabel(TimeLabelMode.REMAINING, 300_000L, 600_000L))
        assertEquals("-10:00", formatTimeLabel(TimeLabelMode.REMAINING, 0L, 600_000L))
        assertEquals("-00:00", formatTimeLabel(TimeLabelMode.REMAINING, 600_000L, 600_000L))
    }

    @Test
    fun theTimeLabelNeverShowsNegativeOrBrokenValues() {
        // Past the end (a stale poll) clamps to zero remaining.
        assertEquals("-00:00", formatTimeLabel(TimeLabelMode.REMAINING, 900_000L, 600_000L))
        // Unknown duration (live) always falls back to elapsed.
        assertEquals("00:42", formatTimeLabel(TimeLabelMode.REMAINING, 42_000L, 0L))
        // Negative or garbage positions are clamped.
        assertEquals("00:00", formatTimeLabel(TimeLabelMode.ELAPSED, -5_000L, 600_000L))
    }

    // ---- release candidate: the label describes itself to a screen reader ----

    @Test
    fun theTimeLabelDescribesItsModeAndWhatActivatingItDoes() {
        assertEquals(
            "Elapsed 05:00 of 10:00. Activate to show remaining",
            timeLabelDescription(TimeLabelMode.ELAPSED, 300_000L, 600_000L),
        )
        assertEquals(
            "Remaining 05:00 of 10:00. Activate to show elapsed",
            timeLabelDescription(TimeLabelMode.REMAINING, 300_000L, 600_000L),
        )
    }

    @Test
    fun theDescriptionStaysHonestWhenTheLengthIsUnknown() {
        assertEquals(
            "Elapsed 00:42. Playback length unknown",
            timeLabelDescription(TimeLabelMode.REMAINING, 42_000L, 0L),
        )
        assertEquals(
            "Remaining 00:00 of 10:00. Activate to show elapsed",
            timeLabelDescription(TimeLabelMode.REMAINING, 700_000L, 600_000L),
        )
    }
}
