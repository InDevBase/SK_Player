package com.skplayer.app.ui.player4

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Targeted regression suite for P1-TIMELINE-01 and P1-PIP-01:
 * - Visible timeline poll cadence stays well under the 250 ms sync SLA (160 ms).
 * - Hidden chrome uses low-CPU 1000 ms cadence unless A-B loop / HUD is active.
 * - Live engine clock is accepted immediately on reveal/PiP-exit/resume/discontinuity while
 *   never overwriting an active scrub or snapping backward during an unsettled async seek.
 * - Single-active-playback-session coordinator guarantees at most 1 live Player4Activity/session
 *   and handles identity-safe release when a superseded activity destroys late.
 * - PiP lifecycle policy cleanly distinguishes PiP expansion vs user PiP dismissal.
 */
class TimelineAndPipLifecycleTest {

    @Before
    fun setUp() {
        ActivePlaybackSession.resetForTest()
    }

    @After
    fun tearDown() {
        ActivePlaybackSession.resetForTest()
    }

    // ---- P1-TIMELINE-01 --------------------------------------------------------------

    @Test
    fun visibleChromeUsesSub250msSyncCadenceAndHiddenChromeSavesCpu() {
        val visibleMs = TimelineSyncPolicy.pollIntervalMs(
            chromeVisible = true,
            seekPreviewActive = false,
            holdSpeed = false,
            doubleTapFlashActive = false,
            abLoopArmed = false,
        )
        assertTrue("Visible timeline cadence ($visibleMs ms) must be <= 250 ms", visibleMs <= 250L)
        assertEquals(TimelineSyncPolicy.VISIBLE_POLL_INTERVAL_MS, visibleMs)

        val hiddenIdleMs = TimelineSyncPolicy.pollIntervalMs(
            chromeVisible = false,
            seekPreviewActive = false,
            holdSpeed = false,
            doubleTapFlashActive = false,
            abLoopArmed = false,
        )
        assertEquals(TimelineSyncPolicy.HIDDEN_POLL_INTERVAL_MS, hiddenIdleMs)

        // Armed A-B loop, active scrub, hold-speed, or double-tap flash stay on fast cadence even when chrome hidden
        assertEquals(
            TimelineSyncPolicy.VISIBLE_POLL_INTERVAL_MS,
            TimelineSyncPolicy.pollIntervalMs(false, false, false, false, abLoopArmed = true),
        )
        assertEquals(
            TimelineSyncPolicy.VISIBLE_POLL_INTERVAL_MS,
            TimelineSyncPolicy.pollIntervalMs(false, seekPreviewActive = true, false, false, false),
        )
        assertEquals(
            TimelineSyncPolicy.VISIBLE_POLL_INTERVAL_MS,
            TimelineSyncPolicy.pollIntervalMs(false, false, holdSpeed = true, false, false),
        )
        assertEquals(
            TimelineSyncPolicy.VISIBLE_POLL_INTERVAL_MS,
            TimelineSyncPolicy.pollIntervalMs(false, false, false, doubleTapFlashActive = true, false),
        )
    }

    @Test
    fun engineClockAcceptedImmediatelyOnRevealAndNeverOverwritesActiveScrub() {
        // Normal playback reveal (after controls were hidden for 25 s): live clock accepted immediately
        assertTrue(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = 28_420L,
                seekPreviewActive = false,
                nowElapsedMs = 50_000L,
                seekHoldUntilMs = 0L,
                pendingSeekTargetMs = -1L,
                force = true,
            ),
        )

        // Active finger scrub: never overwrite user's thumb position
        assertFalse(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = 28_420L,
                seekPreviewActive = true,
                nowElapsedMs = 50_000L,
                seekHoldUntilMs = 0L,
                pendingSeekTargetMs = -1L,
                force = true,
            ),
        )

        // Negative invalid position rejected
        assertFalse(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = -1L,
                seekPreviewActive = false,
                nowElapsedMs = 50_000L,
                seekHoldUntilMs = 0L,
                pendingSeekTargetMs = -1L,
                force = true,
            ),
        )
    }

    @Test
    fun seekHoldPreventsBackwardSnapUntilSettledOrExpired() {
        // User just sought to 60_000 ms; engine still reports stale 10_000 ms during hold window
        assertFalse(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = 10_000L,
                seekPreviewActive = false,
                nowElapsedMs = 1_100L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
                force = false,
            ),
        )
        assertFalse(
            TimelineSyncPolicy.shouldClearSeekHold(
                livePositionMs = 10_000L,
                nowElapsedMs = 1_100L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
            ),
        )

        // Engine converges within 1500 ms of 60_000 ms -> immediately accepted & hold cleared
        assertTrue(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = 59_850L,
                seekPreviewActive = false,
                nowElapsedMs = 1_200L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
                force = false,
            ),
        )
        assertTrue(
            TimelineSyncPolicy.shouldClearSeekHold(
                livePositionMs = 59_850L,
                nowElapsedMs = 1_200L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
            ),
        )

        // Hold expires -> engine clock accepted unconditionally
        assertTrue(
            TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = 10_000L,
                seekPreviewActive = false,
                nowElapsedMs = 1_700L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
                force = false,
            ),
        )
        assertTrue(
            TimelineSyncPolicy.shouldClearSeekHold(
                livePositionMs = 10_000L,
                nowElapsedMs = 1_700L,
                seekHoldUntilMs = 1_650L,
                pendingSeekTargetMs = 60_000L,
            ),
        )
    }

    // ---- P1-PIP-01 -------------------------------------------------------------------

    @Test
    fun pipLifecycleDistinguishesExpansionFromUserDismissal() {
        assertEquals(
            PipExitAction.EXPANDED_TO_FULLSCREEN,
            PipLifecyclePolicy.classifyTransition(
                wasInPip = true,
                isInPip = false,
                lifecycleAtLeastStarted = true,
            ),
        )
        assertEquals(
            PipExitAction.DISMISSED_BY_USER,
            PipLifecyclePolicy.classifyTransition(
                wasInPip = true,
                isInPip = false,
                lifecycleAtLeastStarted = false,
            ),
        )
        assertEquals(
            PipExitAction.NO_CHANGE,
            PipLifecyclePolicy.classifyTransition(
                wasInPip = false,
                isInPip = true,
                lifecycleAtLeastStarted = true,
            ),
        )
        assertEquals(
            PipExitAction.NO_CHANGE,
            PipLifecyclePolicy.classifyTransition(
                wasInPip = false,
                isInPip = false,
                lifecycleAtLeastStarted = true,
            ),
        )
    }

    @Test
    fun activePlaybackSessionEnforcesSingleActiveSessionAndIdentitySafeRelease() {
        var yieldedA = 0
        var yieldedB = 0
        val sessionA = object : PlaybackSessionHandle {
            override val sessionId = ActivePlaybackSession.nextSessionId()
            override fun yieldToNewSession() { yieldedA++ }
        }
        val sessionB = object : PlaybackSessionHandle {
            override val sessionId = ActivePlaybackSession.nextSessionId()
            override fun yieldToNewSession() { yieldedB++ }
        }

        assertEquals(0, ActivePlaybackSession.activeCount())

        // First player claims session cleanly
        assertNull(ActivePlaybackSession.claim(sessionA))
        assertEquals(1, ActivePlaybackSession.activeCount())
        assertTrue(ActivePlaybackSession.isCurrent(sessionA))

        // Re-claiming same session (e.g. onNewIntent on singleTask) does NOT yield itself
        assertNull(ActivePlaybackSession.claim(sessionA))
        assertEquals(0, yieldedA)
        assertEquals(1, ActivePlaybackSession.activeCount())

        // Second player claims while first is still alive (e.g. PiP + OEM quirk) -> first yields immediately
        val superseded = ActivePlaybackSession.claim(sessionB)
        assertSame(sessionA, superseded)
        assertEquals(1, yieldedA)
        assertEquals(0, yieldedB)
        assertEquals(1, ActivePlaybackSession.activeCount())
        assertTrue(ActivePlaybackSession.isCurrent(sessionB))
        assertFalse(ActivePlaybackSession.isCurrent(sessionA))

        // Late onDestroy() from superseded sessionA MUST NOT release sessionB
        assertFalse(ActivePlaybackSession.release(sessionA))
        assertEquals(1, ActivePlaybackSession.activeCount())
        assertTrue(ActivePlaybackSession.isCurrent(sessionB))

        // Releasing sessionB clears active session cleanly
        assertTrue(ActivePlaybackSession.release(sessionB))
        assertEquals(0, ActivePlaybackSession.activeCount())
        assertNull(ActivePlaybackSession.currentSessionId())
    }
}
