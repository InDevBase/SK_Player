package com.skplayer.app.ui.player4

import com.skplayer.app.playback.SeekAccuracyPolicy
import com.skplayer.app.playback.VideoKeyframeAwareMatroskaExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Targeted regression suite for all four Round 2 real-device QA defects (R2-01..R2-04) and
 * Priority 3 symmetric drift-free horizontal seeking:
 * - R2-01: Paused/playing seek accuracy reconciliation (<= 250 ms across MKV subtitle-cue clusters).
 * - R2-02: AC3/EAC3/DTS container track discovery, codec labels, and truthful audio telemetry.
 * - R2-03: Physical SubtitleView safe bottom inset above landscape/portrait chrome.
 * - R2-04: Manual orientation, speed, zoom, pan, and lock preservation across HW/SW rebuilds.
 * - R2-T027: Strictly odd-symmetric horizontal seeking (0.000 s alternating-pair drift).
 */
class Round2DefectRemediationTest {

    // ---- R2-01: Seek Frame Accuracy & MKV Subtitle-Cue Recovery ----------------------

    @Test
    fun seekAccuracyAcceptsExactRenderedFrameWithin250ms() {
        val d = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_INITIAL_EXACT,
            targetMs = 18_500L,
            renderedPtsMs = 18_520L,
            backscanAttempt = 0,
            playWhenReady = false,
        )
        assertEquals(SeekAccuracyPolicy.Decision.Accept(20L), d)
    }

    @Test
    fun seekAccuracyRecoversFromMkvSubtitleCueOvershootViaBoundedBackscan() {
        // Reproduces exact S22 R2-01 bug: paused seek to 18_500 ms lands on 20_000 ms keyframe
        val probe1 = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_INITIAL_EXACT,
            targetMs = 18_500L,
            renderedPtsMs = 20_000L,
            backscanAttempt = 0,
            playWhenReady = false,
        )
        assertEquals(
            SeekAccuracyPolicy.Decision.BackscanProbe(probeMs = 14_000L, nextAttempt = 1),
            probe1,
        )

        // Keyframe preload hits real 10_000 ms video IDR keyframe -> immediately commit exact 18_500 ms forward
        val forward = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_KEYFRAME_PRELOAD,
            targetMs = 18_500L,
            renderedPtsMs = 10_000L,
            backscanAttempt = 1,
            playWhenReady = false,
        )
        assertEquals(SeekAccuracyPolicy.Decision.CommitExactForward(18_500L), forward)

        // Final exact seek decodes 10_000 -> 18_520 ms (error 20 ms <= 250 ms) -> Accept!
        val accepted = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_FINAL_EXACT,
            targetMs = 18_500L,
            renderedPtsMs = 18_520L,
            backscanAttempt = 1,
            playWhenReady = false,
        )
        assertEquals(SeekAccuracyPolicy.Decision.Accept(20L), accepted)
    }

    @Test
    fun seekAccuracyEscalatesSecondBackscanAndReconcilesTruthfullyIfUnrecoverable() {
        // If probe 1 still overshoots (very long GOP), escalates to probe 2 (10.5 s back)
        val probe2 = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_KEYFRAME_PRELOAD,
            targetMs = 18_500L,
            renderedPtsMs = 20_000L,
            backscanAttempt = 1,
            playWhenReady = false,
        )
        assertEquals(
            SeekAccuracyPolicy.Decision.BackscanProbe(probeMs = 8_000L, nextAttempt = 2),
            probe2,
        )

        // If even after max probes a broken paused stream still renders 20_000 ms, reconcile UI truthfully
        val reconciled = SeekAccuracyPolicy.evaluateRenderedFrame(
            phase = SeekAccuracyPolicy.Phase.AWAITING_FINAL_EXACT,
            targetMs = 18_500L,
            renderedPtsMs = 20_000L,
            backscanAttempt = SeekAccuracyPolicy.MAX_BACKSCAN_ATTEMPTS,
            playWhenReady = false,
        )
        assertEquals(SeekAccuracyPolicy.Decision.ReconcileToRendered(20_000L), reconciled)
    }

    // ---- R2-02: AC3 / EAC3 Container Discovery & Truthful Telemetry ------------------

    @Test
    fun unsupportedAc3AndEac3CodecsReportClearNamesAndNeverShowMisleadingAudOff() {
        assertEquals("AC-3 (Dolby Digital)", Player4MediaPolicy.audioCodecDisplayName("audio/ac3"))
        assertEquals("E-AC-3 (Dolby Digital Plus)", Player4MediaPolicy.audioCodecDisplayName("audio/eac3"))
        assertEquals("E-AC-3 Atmos", Player4MediaPolicy.audioCodecDisplayName("audio/eac3-joc"))
        assertEquals("DTS", Player4MediaPolicy.audioCodecDisplayName("audio/vnd.dts"))

        assertEquals("AC3", Player4MediaPolicy.audioCodecShortTag("audio/ac3"))
        assertEquals("EAC3", Player4MediaPolicy.audioCodecShortTag("audio/eac3"))
        assertTrue(Player4MediaPolicy.unsupportedAudioReason("audio/ac3").contains("AC-3"))
        assertTrue(Player4MediaPolicy.unsupportedAudioReason("audio/eac3").contains("E-AC-3"))

        // R2QA-HEVC-AC3.mkv (eng, audio/ac3) -> "EN · AC3!" (NOT "AUD · OFF")
        assertEquals(
            "EN · AC3!",
            Player4MediaPolicy.audioTelemetryBadge(
                selectedLanguage = null,
                selectedChannels = -1,
                hasSelectedTrack = false,
                audioExplicitlyDisabled = false,
                firstUnsupportedLanguage = "eng",
                firstUnsupportedMimeType = "audio/ac3",
            ),
        )
        // R2QA-4K-HEVC-EAC3.mkv (tam, audio/eac3) -> "TA · EAC3!" (NOT "AUD · OFF")
        assertEquals(
            "TA · EAC3!",
            Player4MediaPolicy.audioTelemetryBadge(
                selectedLanguage = null,
                selectedChannels = -1,
                hasSelectedTrack = false,
                audioExplicitlyDisabled = false,
                firstUnsupportedLanguage = "tam",
                firstUnsupportedMimeType = "audio/eac3",
            ),
        )
        // Explicit user mute -> "AUD · OFF"
        assertEquals(
            "AUD · OFF",
            Player4MediaPolicy.audioTelemetryBadge(
                selectedLanguage = null,
                selectedChannels = -1,
                hasSelectedTrack = false,
                audioExplicitlyDisabled = true,
                firstUnsupportedLanguage = "tam",
                firstUnsupportedMimeType = "audio/eac3",
            ),
        )
        // Active Tamil AAC mono track -> "TA · 1.0"
        assertEquals(
            "TA · 1.0",
            Player4MediaPolicy.audioTelemetryBadge(
                selectedLanguage = "tam",
                selectedChannels = 1,
                hasSelectedTrack = true,
                audioExplicitlyDisabled = false,
                firstUnsupportedLanguage = null,
                firstUnsupportedMimeType = null,
            ),
        )
    }

    // ---- R2-03: Physical Subtitle Safe Bottom Inset Above Landscape Chrome -----------

    @Test
    fun subtitleSafeBottomInsetAlwaysClearsMeasuredChromeAndScalesWithRaiseToggle() {
        val screenH = 1080f
        val chromeTop = 770f // 310 px tall landscape chrome dock
        val clearance = 24f
        val nav = 48f

        // Controls visible: SubtitleView bottom MUST end strictly above chromeTop (310 + 24 = 334 px)
        val insetVisible = PlayerMath.subtitleSafeBottomInsetPx(
            chromeShowing = true,
            measuredChromeTopPx = chromeTop,
            fallbackChromeHeightPx = 300f,
            screenHeightPx = screenH,
            navInsetPx = nav,
            clearancePx = clearance,
            raisePx = 0f,
        )
        assertEquals(334f, insetVisible, 0.5f)
        assertTrue(
            "Subtitle bottom edge (${screenH - insetVisible}) must sit strictly above chromeTop ($chromeTop)",
            screenH - insetVisible < chromeTop,
        )

        // With "Lift above controls" enabled, inset rises further upward cleanly
        val insetRaised = PlayerMath.subtitleSafeBottomInsetPx(
            chromeShowing = true,
            measuredChromeTopPx = chromeTop,
            fallbackChromeHeightPx = 300f,
            screenHeightPx = screenH,
            navInsetPx = nav,
            clearancePx = clearance,
            raisePx = 72f,
        )
        assertTrue("Raised inset ($insetRaised) must exceed normal inset ($insetVisible)", insetRaised > insetVisible)

        // Controls hidden: drops back cleanly above system navigation bar
        val insetHidden = PlayerMath.subtitleSafeBottomInsetPx(
            chromeShowing = false,
            measuredChromeTopPx = chromeTop,
            fallbackChromeHeightPx = 300f,
            screenHeightPx = screenH,
            navInsetPx = nav,
            clearancePx = clearance,
            raisePx = 0f,
        )
        assertEquals(nav + clearance, insetHidden, 0.5f)
        assertTrue("Hidden inset ($insetHidden) must drop well below visible chrome inset ($insetVisible)", insetHidden < insetVisible)

        // Pre-layout fallback (measuredChromeTopPx == 0f) still clears fallback chrome height safely
        val insetFallback = PlayerMath.subtitleSafeBottomInsetPx(
            chromeShowing = true,
            measuredChromeTopPx = 0f,
            fallbackChromeHeightPx = 320f,
            screenHeightPx = screenH,
            navInsetPx = nav,
            clearancePx = clearance,
            raisePx = 0f,
        )
        assertEquals(344f, insetFallback, 0.5f)
    }

    // ---- R2-04: Manual Landscape Orientation & Playback State Across Decoder Rebuild -

    @Test
    fun manualLandscapeOrientationAndStateSurviveDecoderSwitchForPortraitVideo() {
        assertEquals(1, Player4MediaPolicy.encodeManualOrientation(true))
        assertEquals(0, Player4MediaPolicy.encodeManualOrientation(false))
        assertEquals(-1, Player4MediaPolicy.encodeManualOrientation(null))
        assertEquals(true, Player4MediaPolicy.decodeManualOrientation(1))
        assertEquals(false, Player4MediaPolicy.decodeManualOrientation(0))
        assertNull(Player4MediaPolicy.decodeManualOrientation(-1))

        val snap = Player4MediaPolicy.EngineRebuildSnapshot(
            entries = MediaEntry.demoEntries(),
            queueIndex = 0,
            positionMs = 23_000L,
            playWhenReady = false,
            subtitlesDisabled = false,
            manualOrientationLandscape = true,
            speed = 1.5f,
            zoomMode = ZoomMode.CROP,
            zoomScale = 1.8f,
            panX = 42f,
            panY = -18f,
            locked = false,
        )
        assertEquals(true, snap.manualOrientationLandscape)
        assertEquals(1.5f, snap.speed, 0.001f)
        assertEquals(ZoomMode.CROP, snap.zoomMode)
        assertEquals(1.8f, snap.zoomScale, 0.001f)

        // Portrait video (360x640) with orientationLock=0 (Auto) MUST stay SENSOR_LANDSCAPE
        // when manualOrientationLandscape == true is preserved across SW <-> HW switch!
        val decision = Player4MediaPolicy.resolveOrientation(
            orientationLock = 0,
            manualOverrideLandscape = snap.manualOrientationLandscape,
            videoWidth = 360,
            videoHeight = 640,
        )
        assertEquals(Player4MediaPolicy.OrientationDecision.SENSOR_LANDSCAPE, decision)

        // Without manual override (e.g. switching to another portrait clip), Auto returns portrait
        val autoPortrait = Player4MediaPolicy.resolveOrientation(
            orientationLock = 0,
            manualOverrideLandscape = null,
            videoWidth = 360,
            videoHeight = 640,
        )
        assertEquals(Player4MediaPolicy.OrientationDecision.SENSOR_PORTRAIT, autoPortrait)
    }

    // ---- Priority 3 (R2-T027): Zero Alternating Horizontal Seek Drift ----------------

    @Test
    fun alternatingEqualHorizontalSwipesHaveZeroCumulativeDrift() {
        var posMs = 17_000L
        val width = 1920f
        val dur = 120_000L
        val dx = 280f
        repeat(10) {
            val fwd = GestureMath.horizontalSeekDeltaSeconds(dx, width, dur, 60, fineScrub = false, velocityFactor = 1f)
            val back = GestureMath.horizontalSeekDeltaSeconds(-dx, width, dur, 60, fineScrub = false, velocityFactor = 1f)
            assertEquals("Forward and backward deltas must be strictly odd-symmetric", 0f, fwd + back, 0.0001f)
            posMs = (posMs + (fwd * 1000f).toLong()).coerceIn(0L, dur)
            posMs = (posMs + (back * 1000f).toLong()).coerceIn(0L, dur)
        }
        assertEquals("10 alternating equal horizontal swipes must have 0 ms drift", 17_000L, posMs)
    }

    // ---- R2-01 (Matroska CueTrack Filter): Subtitle CuePoints Never Pollute SeekMap --

    @Test
    fun matroskaCueFilterDropsSubtitleOnlyCuePointsAndKeepsVideoKeyframes() {
        val rawCues = listOf(
            // Exact structure of demo_multitrack.mkv: video IDR at 0s, 10s, 20s; subtitle cues at 1s..18.1s
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 0L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(1L, 0x100L)),
            ),
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 1_000L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(4L, 0x2000L)),
            ),
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 10_000L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(1L, 0x40000L)),
            ),
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 18_100L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(4L, 0x9F2E5L)),
            ),
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 20_000L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(1L, 0xB0000L)),
            ),
        )
        val filtered = VideoKeyframeAwareMatroskaExtractor.filterVideoCuePoints(
            videoTrackNumbers = setOf(1L),
            rawCues = rawCues,
        )
        assertEquals(
            listOf(
                VideoKeyframeAwareMatroskaExtractor.FilteredCuePoint(0L, 0x100L),
                VideoKeyframeAwareMatroskaExtractor.FilteredCuePoint(10_000L, 0x40000L),
                VideoKeyframeAwareMatroskaExtractor.FilteredCuePoint(20_000L, 0xB0000L),
            ),
            filtered,
        )
    }

    @Test
    fun matroskaCueFilterPicksVideoPositionWhenCuePointHasMultipleTrackPositions() {
        val rawCues = listOf(
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 10_000L,
                positions = listOf(
                    VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(4L, 0x3F000L),
                    VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(1L, 0x40000L),
                ),
            ),
        )
        val filtered = VideoKeyframeAwareMatroskaExtractor.filterVideoCuePoints(setOf(1L), rawCues)
        assertEquals(
            listOf(VideoKeyframeAwareMatroskaExtractor.FilteredCuePoint(10_000L, 0x40000L)),
            filtered,
        )
    }

    @Test
    fun matroskaCueFilterPreservesAllCuesForAudioOnlyMkaContainers() {
        val rawCues = listOf(
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 0L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(2L, 0x100L)),
            ),
            VideoKeyframeAwareMatroskaExtractor.RawCuePoint(
                timecode = 5_000L,
                positions = listOf(VideoKeyframeAwareMatroskaExtractor.CueTrackPosition(2L, 0x5000L)),
            ),
        )
        val filtered = VideoKeyframeAwareMatroskaExtractor.filterVideoCuePoints(emptySet(), rawCues)
        assertEquals(2, filtered.size)
        assertEquals(5_000L, filtered[1].timecode)
    }
}
