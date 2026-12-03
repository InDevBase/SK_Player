package com.skplayer.app

import com.skplayer.app.playback.EqualizerFailure
import com.skplayer.app.playback.EqualizerModel
import com.skplayer.app.playback.EqualizerState
import com.skplayer.app.playback.SubtitleStyle
import com.skplayer.app.playback.SubtitleStyling
import com.skplayer.app.playback.SyncOffset
import com.skplayer.app.playback.SyncOffsetPolicy
import com.skplayer.app.playback.SyncTarget
import com.skplayer.app.playback.SubtitleMime
import com.skplayer.app.playback.ThumbnailPolicy
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 4.0 feature foundations that can be verified without a device: sync offsets,
 * the equalizer model and the thumbnail policy. Device-dependent behaviour (audio
 * effect creation, frame extraction, cue re-timing through the renderer) is NOT
 * claimed by these tests.
 */
class FeaturePolicyTest {

    // ---- subtitle / audio sync -------------------------------------------

    @Test
    fun offsetsAreClampedAndQuantised() {
        assertEquals(0L, SyncOffset.of(SyncTarget.SUBTITLE, 12L).offsetMs)
        assertEquals(50L, SyncOffset.of(SyncTarget.SUBTITLE, 74L).offsetMs)
        assertEquals(5_000L, SyncOffset.of(SyncTarget.SUBTITLE, 99_999L).offsetMs)
        assertEquals(-5_000L, SyncOffset.of(SyncTarget.AUDIO, -99_999L).offsetMs)
        // A value exactly zero is unambiguous, so reset is testable.
        assertEquals(0L, SyncOffset.of(SyncTarget.AUDIO, -20L).offsetMs)
    }

    @Test
    fun nudgingMovesAMeasurableStepAndCannotEscapeTheRange() {
        val base = SyncOffset.of(SyncTarget.SUBTITLE, 0L)
        assertEquals(250L, base.nudged(5).offsetMs)
        assertEquals(-250L, base.nudged(-5).offsetMs)
        assertEquals(5_000L, base.nudged(10_000).offsetMs)
        assertEquals(0L, base.nudged(3).reset().offsetMs)
    }

    @Test
    fun theLabelIsSignedAndHumanReadable() {
        assertEquals("Off", SyncOffset.of(SyncTarget.SUBTITLE, 0L).label())
        assertEquals("+1.00 s", SyncOffset.of(SyncTarget.SUBTITLE, 1_000L).label())
        assertTrue(SyncOffset.of(SyncTarget.AUDIO, -500L).label().contains("0.50"))
        assertTrue(SyncOffset.of(SyncTarget.AUDIO, -500L).label().contains("−"))
    }

    @Test
    fun cueTimingShiftsAndNeverGoesNegative() {
        val shifted = SyncOffsetPolicy.shiftCue(startUs = 1_000_000L, endUs = 2_000_000L, offsetMs = 500L)
        assertEquals(1_500_000L, shifted.first)
        assertEquals(2_500_000L, shifted.last)
        val early = SyncOffsetPolicy.shiftCue(100_000L, 200_000L, offsetMs = -500L)
        assertEquals(0L, early.first)
        assertEquals(0L, early.last)
        // A cue is visible only inside its shifted window.
        assertTrue(SyncOffsetPolicy.isCueVisible(1_000_000L, 2_000_000L, 1_600_000L, 500L))
        assertFalse(SyncOffsetPolicy.isCueVisible(1_000_000L, 2_000_000L, 1_200_000L, 500L))
    }

    @Test
    fun syncKeysAreHashedPerMediaAndTarget() {
        val url = "https://example.com/v?token=abc"
        val sub = SyncOffsetPolicy.key(url, SyncTarget.SUBTITLE)
        assertFalse(sub.contains("example.com"))
        assertFalse(sub.contains("token"))
        assertTrue(sub.startsWith("sync_subtitle_"))
        assertTrue(sub != SyncOffsetPolicy.key(url, SyncTarget.AUDIO))
        assertEquals(sub, SyncOffsetPolicy.key(url, SyncTarget.SUBTITLE))
    }

    // ---- equalizer -------------------------------------------------------

    @Test
    fun presetsAreBoundedAndNamed() {
        EqualizerModel.PRESETS.forEach { preset ->
            assertEquals(EqualizerModel.CENTER_FREQUENCIES_HZ.size, preset.gainsDb.size)
            preset.gainsDb.forEach { gain ->
                assertTrue(gain in EqualizerModel.MIN_GAIN_DB..EqualizerModel.MAX_GAIN_DB)
            }
        }
        assertTrue(EqualizerModel.PRESETS.any { it.name == EqualizerState.PRESET_FLAT })
    }

    @Test
    fun applyingAPresetSetsItsGainsAndName() {
        val state = EqualizerModel.applyPreset(EqualizerState(), "Bass")
        assertEquals("Bass", state.presetName)
        assertEquals(EqualizerModel.preset("Bass").gainsDb, state.gainsDb)
        // An unknown preset falls back to Flat instead of throwing.
        assertEquals(EqualizerState.PRESET_FLAT, EqualizerModel.applyPreset(state, "Nope").presetName)
    }

    @Test
    fun manualBandChangesAreClampedAndBecomeCustom() {
        val bass = EqualizerModel.applyPreset(EqualizerState(), "Bass")
        val custom = EqualizerModel.setBandGain(bass, 0, 99)
        assertEquals("Custom", custom.presetName)
        assertEquals(EqualizerModel.MAX_GAIN_DB, custom.gainsDb[0])
        // An out-of-range index changes nothing.
        assertEquals(custom, EqualizerModel.setBandGain(custom, 9, 5))
    }

    @Test
    fun deviceBandsTakeTheNearestModelBandWithoutSmearing() {
        val bass = EqualizerModel.applyPreset(EqualizerState(), "Bass")
        // A device that only reports 100 Hz and 10 kHz gets bass and treble values.
        val mapped = EqualizerModel.mapToDeviceBands(bass, listOf(100, 10_000))
        assertEquals(2, mapped.size)
        assertEquals(bass.gainsDb[0], mapped[0])
        assertEquals(bass.gainsDb[4], mapped[1])
        assertTrue(EqualizerModel.mapToDeviceBands(bass, emptyList()).isEmpty())
    }

    @Test
    fun aFlatEqualizerIsRecognisedSoTheEffectCanBeSkipped() {
        assertTrue(EqualizerModel.isFlat(EqualizerState()))
        assertFalse(EqualizerModel.isFlat(EqualizerModel.applyPreset(EqualizerState(), "Rock")))
        assertFalse(EqualizerModel.toggle(EqualizerState(), true).let { !it.enabled })
    }

    // ---- thumbnails ------------------------------------------------------

    @Test
    fun theFrameGridIsStableForTheSamePosition() {
        assertEquals(0, ThumbnailPolicy.frameIndex(0L))
        assertEquals(1, ThumbnailPolicy.frameIndex(10_000L))
        assertEquals(1, ThumbnailPolicy.frameIndex(19_999L))
        assertEquals(10_000L, ThumbnailPolicy.frameTimeMs(1))
    }

    @Test
    fun theFrameCountIsBoundedForALongFilm() {
        // Two hours at 10 s would be 721 frames; the cap keeps it at 120.
        assertEquals(ThumbnailPolicy.MAX_CACHED_FRAMES, ThumbnailPolicy.frameCount(7_200_000L))
        assertEquals(0, ThumbnailPolicy.frameCount(0L))
        assertEquals(0, ThumbnailPolicy.frameCount(-1L))
        // The effective interval coarsens instead of the cache growing.
        assertTrue(ThumbnailPolicy.effectiveInterval(7_200_000L) > ThumbnailPolicy.INTERVAL_MS)
        assertEquals(ThumbnailPolicy.INTERVAL_MS, ThumbnailPolicy.effectiveInterval(60_000L))
    }

    @Test
    fun theCacheCapacityRespectsTheByteBudget() {
        assertEquals(120, ThumbnailPolicy.cacheCapacity(64 * 1024L))
        assertEquals(16 * 1024 * 1024 / (2 * 1024 * 1024), ThumbnailPolicy.cacheCapacity(2 * 1024 * 1024L))
        assertEquals(0, ThumbnailPolicy.cacheCapacity(0L))
    }

    @Test
    fun extractionIsOnlyProposedForAKnownTimeline() {
        assertTrue(ThumbnailPolicy.shouldExtract(5_000L, 600_000L))
        assertFalse(ThumbnailPolicy.shouldExtract(5_000L, 0L))
        assertFalse(ThumbnailPolicy.shouldExtract(700_000L, 600_000L))
    }

    @Test
    fun thumbnailKeysAreHashed() {
        val key = ThumbnailPolicy.cacheKey("content://media/video/42", 7)
        assertFalse(key.contains("media/video"))
        assertTrue(key.startsWith("thumb_"))
        assertTrue(key.endsWith("_7"))
        assertEquals(key, ThumbnailPolicy.cacheKey("content://media/video/42", 7))
    }

    // ---- subtitle MIME mapping (one path for every media replacement) -----

    @Test
    fun subtitleMimeIsDerivedFromTheFileExtensionConsistently() {
        assertEquals(MimeTypes.TEXT_VTT, SubtitleMime.of("content://x/movie.en.vtt"))
        assertEquals(MimeTypes.TEXT_SSA, SubtitleMime.of("/storage/emulated/0/movie.ass"))
        assertEquals(MimeTypes.TEXT_SSA, SubtitleMime.of("/storage/emulated/0/movie.SSA"))
        assertEquals(MimeTypes.APPLICATION_TTML, SubtitleMime.of("https://x/sub.ttml"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of("/storage/x/movie.srt"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of(null))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, SubtitleMime.of("no-extension"))
    }

    // ---- subtitle shift arithmetic (the decoder uses exactly these) --------

    @Test
    fun theSubtitleDecoderPositionIsShiftedAndClamped() {
        // With +500 ms, the cues that belong at 10 s live at 9.5 s in the file.
        assertEquals(9_500_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, 500_000L))
        // A large offset near the start must not produce a negative position.
        assertEquals(0L, SyncOffsetPolicy.decoderPositionUs(100_000L, 500_000L))
        assertEquals(10_000_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, 0L))
        // Negative offsets read further ahead, never backwards.
        assertEquals(10_500_000L, SyncOffsetPolicy.decoderPositionUs(10_000_000L, -500_000L))
    }

    @Test
    fun aParsedChunkIsStampedSoItsCuesLandLater() {
        assertEquals(1_500_000L, SyncOffsetPolicy.inputTimeUs(1_000_000L, 500_000L))
        assertEquals(1_000_000L, SyncOffsetPolicy.inputTimeUs(1_000_000L, 0L))
        // Shifting the position and the chunk stamp are inverses: a cue at T shows
        // at T + offset, and the decoder was asked from P - offset.
        val offsetUs = 750_000L
        val cueAtUs = 3_000_000L
        val stamped = SyncOffsetPolicy.inputTimeUs(cueAtUs, offsetUs)
        val decoderStart = SyncOffsetPolicy.decoderPositionUs(cueAtUs, offsetUs)
        assertEquals(stamped - cueAtUs, cueAtUs - decoderStart)
    }

    // ---- equalizer failure reporting ---------------------------------------

    @Test
    fun platformEffectFailuresGetDistinctHonestMessages() {
        val messages = List(5) { EqualizerFailure.describe(null) }
        assertEquals(1, messages.toSet().size)
        // Different platform codes must not collapse into one vague message.
        val codes = listOf(0, -1, -2, -3, -4, -5, -1234)
        val distinct = codes.map { EqualizerFailure.describe(it) }.toSet()
        assertTrue("expected several distinct reasons, got $distinct", distinct.size >= 4)
        distinct.forEach { assertTrue(it.isNotBlank()) }
    }

    // ---- advanced subtitle styling ---------------------------------------

    @Test
    fun subtitleStyleIsClampedToReadableValues() {
        val tiny = SubtitleStyle(textSizeSp = 2f, bottomFraction = -1f).clamped()
        assertEquals(SubtitleStyle.MIN_SIZE_SP, tiny.textSizeSp, 0f)
        assertEquals(0f, tiny.bottomFraction, 0f)
        val huge = SubtitleStyle(textSizeSp = 200f, bottomFraction = 9f).clamped()
        assertEquals(SubtitleStyle.MAX_SIZE_SP, huge.textSizeSp, 0f)
        assertEquals(0.45f, huge.bottomFraction, 0f)
    }

    @Test
    fun sizeStepsMoveByOneIncrementAndStopAtTheBounds() {
        val base = SubtitleStyle(textSizeSp = 18f)
        assertEquals(20f, SubtitleStyling.nextSize(base, larger = true).textSizeSp, 0f)
        assertEquals(16f, SubtitleStyling.nextSize(base, larger = false).textSizeSp, 0f)
        val max = SubtitleStyle(textSizeSp = SubtitleStyle.MAX_SIZE_SP)
        assertEquals(SubtitleStyle.MAX_SIZE_SP, SubtitleStyling.nextSize(max, larger = true).textSizeSp, 0f)
        val min = SubtitleStyle(textSizeSp = SubtitleStyle.MIN_SIZE_SP)
        assertEquals(SubtitleStyle.MIN_SIZE_SP, SubtitleStyling.nextSize(min, larger = false).textSizeSp, 0f)
    }

    @Test
    fun theColourCycleVisitsEveryColourAndReturnsHome() {
        var style = SubtitleStyle()
        val start = style.textColor
        repeat(4) { style = SubtitleStyling.cyclingColor(style) }
        assertEquals("four colours, so four taps come back", start, style.textColor)
        val seen = mutableSetOf<Int>()
        repeat(4) {
            seen += style.textColor
            style = SubtitleStyling.cyclingColor(style)
        }
        assertEquals(4, seen.size)
    }
}
