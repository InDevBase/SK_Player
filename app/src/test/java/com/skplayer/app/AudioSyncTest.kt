package com.skplayer.app

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.skplayer.app.playback.DelayAudioProcessor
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
    fun aNegativeOffsetIsReportedAsUnsupportedInsteadOfFaked() {
        val processor = processor(-250L)
        processor.configure(format)
        processor.flush()
        assertTrue(processor.unsupportedRequest)
        // No silence is invented for a request the mechanism cannot honour.
        val input = pcm(100)
        processor.queueInput(input)
        assertEquals(400, processor.output.remaining())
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
    fun aNonPcmFormatIsRejectedSoTheChainFallsBackCleanly() {
        val processor = processor(50L)
        val floats = AudioProcessor.AudioFormat(48_000, 2, androidx.media3.common.C.ENCODING_PCM_FLOAT)
        val threw = try {
            processor.configure(floats)
            false
        } catch (expected: AudioProcessor.UnhandledAudioFormatException) {
            true
        }
        assertTrue("a float stream must not be silence-padded", threw)
    }
}
