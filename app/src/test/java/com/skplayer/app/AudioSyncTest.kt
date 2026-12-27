package com.skplayer.app

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.skplayer.app.playback.AudioBufferCopy
import com.skplayer.app.playback.AudioDelayClock
import com.skplayer.app.playback.DelayAudioProcessor
import com.skplayer.app.playback.StereoMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Test

/**
 * Audio sync runs through the production [DelayAudioProcessor] — a real
 * `BaseAudioProcessor` in the sink chain, not a policy stub. These tests drive the
 * actual PCM path: configure, flush, queue input, read the emitted frames.
 */
@UnstableApi
class AudioSyncTest {

    private val format = AudioProcessor.AudioFormat(48_000, 2, 2) // 16-bit stereo

    private fun processor(delayMs: Long) = DelayAudioProcessor { delayMs }

    @Test
    fun stereoMixChangesOnNextBufferWithoutReinsertingDelay() {
        var mode = StereoMode.SWAP
        val processor = DelayAudioProcessor({ mode }) { 1L }
        processor.configure(format)
        processor.flush()
        processor.queueInput(pcm(1))
        val first = processor.output
        assertEquals(196, first.remaining())
        repeat(48) { assertEquals(0, first.int) }
        assertEquals(2, first.short.toInt())
        assertEquals(1, first.short.toInt())
        mode = StereoMode.LEFT
        processor.queueInput(pcm(1))
        val next = processor.output
        assertEquals(4, next.remaining())
        assertEquals(1, next.short.toInt())
        assertEquals(1, next.short.toInt())
    }

    private fun pcm(frames: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        repeat(frames * 2) { index -> buffer.putShort((index + 1).toShort()) }
        buffer.flip()
        return buffer
    }

    @Test
    fun aConfiguredDelayEmitsSilenceBeforeTheFirstSamples() {
        val processor = processor(100L)
        processor.configure(format)
        processor.flush()

        val input = pcm(480) // 10 ms of audio
        processor.queueInput(input)
        val output = processor.output
        assertTrue("output must be produced", output.remaining() > 0)
        // 100 ms of silence (4 800 frames = 19 200 bytes) plus the 10 ms of input.
        assertEquals(19_200 + 1_920, output.remaining())
        // The silence prefix really is zero.
        repeat(16) { assertEquals(0, output.get().toInt()) }
    }

    @Test
    fun aZeroDelayIsAPassThrough() {
        val processor = processor(0L)
        processor.configure(format)
        processor.flush()
        val input = pcm(100)
        processor.queueInput(input)
        val output = processor.output
        assertEquals(400, output.remaining())
        assertEquals(1, output.short.toInt())
    }

    @Test
    fun aNegativeAudioOffsetClampsToZeroInsteadOfBeingFaked() {
        val processor = processor(-250L)
        processor.configure(format)
        processor.flush()
        assertEquals(0L, processor.appliedDelayMs)
        val input = pcm(100)
        processor.queueInput(input)
        assertEquals(400, processor.output.remaining())
    }

    @Test
    fun theAppliedDelayIsSnapshottedAtFlushForClockConsistency() {
        var delayMs = 100L
        val processor = DelayAudioProcessor { delayMs }
        processor.configure(format)
        processor.flush()
        assertEquals(100L, processor.appliedDelayMs)
        // A mid-stream nudge does not change the inserted/clocked value until the next flush.
        delayMs = 250L
        assertEquals(100L, processor.appliedDelayMs)
        processor.flush()
        assertEquals(250L, processor.appliedDelayMs)
    }

    @Test
    fun theDelayIsReappliedAfterAFlushSoASeekKeepsSync() {
        val processor = processor(50L)
        processor.configure(format)
        processor.flush()
        processor.queueInput(pcm(10))
        val first = processor.output.remaining()
        // Simulate a seek: Media3 flushes the chain, and the offset must return.
        processor.flush()
        processor.queueInput(pcm(10))
        assertEquals(first, processor.output.remaining())
    }

    @Test
    fun floatPcmIsSupportedWithCorrectFrameSize() {
        val processor = processor(10L)
        val floats = AudioProcessor.AudioFormat(
            48_000, 2, androidx.media3.common.C.ENCODING_PCM_FLOAT,
        )
        processor.configure(floats)
        processor.flush()
        val input = ByteBuffer.allocateDirect(2 * 8).order(ByteOrder.nativeOrder())
        input.putFloat(1f); input.putFloat(2f); input.putFloat(3f); input.putFloat(4f)
        input.flip()
        processor.queueInput(input)
        val output = processor.output
        // 10 ms at 48 kHz = 480 frames * 8 bytes (stereo float) + 2 input frames.
        assertEquals(480 * 8 + 16, output.remaining())
        repeat(8) { assertEquals(0, output.get().toInt()) }
    }

    @Test
    fun aNonPcmFormatIsRejected() {
        val processor = processor(50L)
        val aac = AudioProcessor.AudioFormat(48_000, 2, androidx.media3.common.C.ENCODING_AAC_LC)
        val threw = try {
            processor.configure(aac)
            false
        } catch (expected: AudioProcessor.UnhandledAudioFormatException) {
            true
        }
        assertTrue("a non-PCM format must not be silence-padded", threw)
    }

    @Test
    fun resetAppliedDelayClearsStalePassthroughCompensation() {
        val processor = processor(100L)
        processor.configure(format)
        processor.flush()
        assertEquals(100L, processor.appliedDelayMs)
        processor.resetAppliedDelay()
        assertEquals(0L, processor.appliedDelayMs)
    }

    // ---- audit fix: the audio clock, not just the silence ------------------

    @Test
    fun theOutputDurationGrowsByExactlyTheDelay() {
        // 200 ms of inserted silence makes the output 200 ms longer.
        assertEquals(1_200_000L, AudioDelayClock.outputDurationUs(1_000_000L, 200L))
        assertEquals(1_000_000L, AudioDelayClock.outputDurationUs(1_000_000L, 0L))
        assertEquals(1_000_000L, AudioDelayClock.outputDurationUs(1_000_000L, -500L))
    }

    @Test
    fun mediaDurationIsTheExactInverseSoTheClockCannotDrift() {
        val media = 5_000_000L
        val output = AudioDelayClock.outputDurationUs(media, 250L)
        assertEquals(media, AudioDelayClock.mediaDurationUs(output, 250L))
        // Never negative, even if the sink reports a position inside the prefix.
        assertEquals(0L, AudioDelayClock.mediaDurationUs(100_000L, 500L))
        assertEquals(42L, AudioDelayClock.mediaDurationUs(42L, 0L))
    }

    @Test
    fun theProcessorDeclaresTheSameDurationTheChainSubtracts() {
        // This is the invariant that keeps A/V aligned: what the processor adds, the
        // chain removes again.
        val delayMs = 120L
        val mediaUs = 2_000_000L
        val processor = processor(delayMs)
        processor.configure(format)
        processor.flush()
        val declared = processor.getDurationAfterProcessorApplied(mediaUs)
        assertEquals(AudioDelayClock.outputDurationUs(mediaUs, delayMs), declared)
        assertEquals(mediaUs, AudioDelayClock.mediaDurationUs(declared, delayMs))
    }

    @Test
    fun silenceFramesMatchTheSampleRate() {
        assertEquals(4_800, AudioDelayClock.silenceFrames(100L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(0L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(-100L, 48_000, 2))
        assertEquals(0, AudioDelayClock.silenceFrames(100L, 0, 2))
        // 5 s is the maximum the UI can ask for.
        assertEquals(240_000, AudioDelayClock.silenceFrames(5_000L, 48_000, 2))
    }

    /**
     * V07 regression: the sink may hand the processor a buffer that *is* its own output buffer.
     * `ByteBuffer.put` on itself throws `IllegalArgumentException: The source buffer is this
     * buffer`, and ExoPlayer surfaced that as \"Cannot play this video\" - playback failed outright
     * whenever the delay processor was in the chain, even at offset 0.
     */
    @Test
    fun copyingAPassThroughBufferOntoItselfDoesNotThrow() {
        val shared = ByteBuffer.allocateDirect(400).order(ByteOrder.nativeOrder())
        repeat(200) { index -> shared.putShort((index + 1).toShort()) }
        shared.flip()
        val readable = shared.remaining()

        // This is the call that used to throw.
        AudioBufferCopy.passThrough(shared, shared)

        assertEquals("an aliased pass-through must not consume the samples", readable, shared.remaining())
        assertEquals(1, shared.short.toInt())
    }

    @Test
    fun aDistinctPassThroughBufferStillReceivesTheSamples() {
        val input = pcm(100)
        val output = ByteBuffer.allocateDirect(400).order(ByteOrder.nativeOrder())
        AudioBufferCopy.passThrough(output, input)
        output.flip()
        assertEquals(400, output.remaining())
        assertEquals(1, output.short.toInt())
    }

    @Test
    fun anAliasedSilencePrefixKeepsTheSamplesIntact() {
        // Two frames of real audio, then the same buffer is grown for a two-frame prefix - which is
        // the shape the sink hands an in-place processor.
        val shared = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
        repeat(2) { index -> shared.putShort((index + 7).toShort()) }
        shared.flip()
        val silenceBytes = 8
        shared.limit(shared.position() + silenceBytes + shared.remaining())

        AudioBufferCopy.withSilencePrefix(shared, shared, silenceBytes, sampleBytes = 4)

        shared.flip()
        assertEquals(12, shared.remaining())
        repeat(4) { assertEquals("silence frame $it", 0, shared.short.toInt()) }
        assertEquals(7, shared.short.toInt())
        assertEquals(8, shared.short.toInt())
    }

    @Test
    fun aDistinctSilencePrefixIsSilenceThenTheSamples() {
        val input = pcm(2)
        val output = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
        AudioBufferCopy.withSilencePrefix(output, input, 8, sampleBytes = 8)
        output.flip()
        assertEquals(16, output.remaining())
        repeat(4) { assertEquals(0, output.short.toInt()) }
        assertEquals(1, output.short.toInt())
        assertEquals(2, output.short.toInt())
        // G24-01: the copied samples must be consumed from the real input buffer too.
        assertEquals("all sample bytes consumed", 0, input.remaining())
    }
}
