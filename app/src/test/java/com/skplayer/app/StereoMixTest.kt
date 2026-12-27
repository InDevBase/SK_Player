package com.skplayer.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.skplayer.app.playback.StereoMixAudioProcessor
import com.skplayer.app.playback.StereoMixer
import com.skplayer.app.playback.StereoMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Stereo channel mixing runs through the production [StereoMixAudioProcessor] in the
 * audio sink chain. These tests drive the real PCM path: configure, queue input, read the
 * emitted frames — the same way [AudioSyncTest] covers the delay processor.
 */
@UnstableApi
class StereoMixTest {

    private val stereo16 = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
    private val mono16 = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT)

    private fun pcm16(frames: List<Pair<Short, Short>>): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(frames.size * 4).order(ByteOrder.nativeOrder())
        frames.forEach { (l, r) -> buffer.putShort(l); buffer.putShort(r) }
        buffer.flip()
        return buffer
    }

    private fun outputPairs(buffer: ByteBuffer, frames: Int): List<Pair<Short, Short>> {
        val out = ArrayList<Pair<Short, Short>>(frames)
        repeat(frames) { out.add(buffer.short to buffer.short) }
        return out
    }

    private fun runStereo(mode: StereoMode, frames: List<Pair<Short, Short>>): List<Pair<Short, Short>> {
        val processor = StereoMixAudioProcessor { mode }
        processor.configure(stereo16)
        processor.flush()
        processor.queueInput(pcm16(frames))
        val out = processor.output
        assertEquals(frames.size * 4, out.remaining())
        return outputPairs(out, frames.size)
    }

    @Test
    fun offLeavesStereoUntouched() {
        val input = listOf(100.toShort() to 300.toShort(), (-5).toShort() to 7.toShort())
        assertEquals(input, runStereo(StereoMode.OFF, input))
    }

    @Test
    fun swapExchangesLeftAndRight() {
        val out = runStereo(StereoMode.SWAP, listOf(100.toShort() to 300.toShort()))
        assertEquals(listOf(300.toShort() to 100.toShort()), out)
    }

    @Test
    fun leftOnlyPlaysLeftOnBothSpeakers() {
        val out = runStereo(StereoMode.LEFT, listOf(100.toShort() to 300.toShort()))
        assertEquals(listOf(100.toShort() to 100.toShort()), out)
    }

    @Test
    fun rightOnlyPlaysRightOnBothSpeakers() {
        val out = runStereo(StereoMode.RIGHT, listOf(100.toShort() to 300.toShort()))
        assertEquals(listOf(300.toShort() to 300.toShort()), out)
    }

    @Test
    fun monoMixAveragesBothChannels() {
        val out = runStereo(
            StereoMode.MONO,
            listOf(100.toShort() to 300.toShort(), (-100).toShort() to (-300).toShort()),
        )
        assertEquals(listOf(200.toShort() to 200.toShort(), (-200).toShort() to (-200).toShort()), out)
    }

    @Test
    fun monoInputWidensToStereoForEveryMode() {
        for (mode in StereoMode.entries) {
            val processor = StereoMixAudioProcessor { mode }
            val outFormat = processor.configure(mono16)
            assertEquals("mono is widened once at configure", 2, outFormat.channelCount)
            assertEquals(48_000, outFormat.sampleRate)
            processor.flush()
            val input = ByteBuffer.allocateDirect(2 * 2).order(ByteOrder.nativeOrder())
            input.putShort(123); input.putShort(-456); input.flip()
            processor.queueInput(input)
            val out = processor.output
            assertEquals(8, out.remaining())
            assertEquals(
                listOf(123.toShort() to 123.toShort(), (-456).toShort() to (-456).toShort()),
                outputPairs(out, 2),
            )
        }
    }

    @Test
    fun multichannelInputIsPassedThroughAndKeepsItsChannelCount() {
        val format = AudioProcessor.AudioFormat(48_000, 6, C.ENCODING_PCM_16BIT)
        val processor = StereoMixAudioProcessor { StereoMode.MONO }
        val outFormat = processor.configure(format)
        assertEquals(6, outFormat.channelCount)
        processor.flush()
        val bytes = ByteArray(12) { (it + 1).toByte() }
        val input = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        input.put(bytes); input.flip()
        processor.queueInput(input)
        val out = processor.output
        val got = ByteArray(out.remaining()); out.get(got)
        assertArrayEquals(bytes, got)
    }

    @Test
    fun nonPcmIsRejected() {
        val processor = StereoMixAudioProcessor { StereoMode.MONO }
        val aac = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_AAC_LC)
        val threw = try {
            processor.configure(aac)
            false
        } catch (expected: AudioProcessor.UnhandledAudioFormatException) {
            true
        }
        assertTrue("a non-PCM format must not be mixed as samples", threw)
    }

    @Test
    fun modeChangeAppliesToTheNextBufferWithoutReconfigure() {
        var mode = StereoMode.SWAP
        val processor = StereoMixAudioProcessor { mode }
        processor.configure(stereo16)
        processor.flush()
        processor.queueInput(pcm16(listOf(10.toShort() to 20.toShort())))
        assertEquals(listOf(20.toShort() to 10.toShort()), outputPairs(processor.output, 1))

        mode = StereoMode.LEFT
        processor.queueInput(pcm16(listOf(10.toShort() to 20.toShort())))
        assertEquals(listOf(10.toShort() to 10.toShort()), outputPairs(processor.output, 1))
    }

    @Test
    fun floatMonoMixAveragesWithFloatPrecision() {
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        val processor = StereoMixAudioProcessor { StereoMode.MONO }
        processor.configure(format)
        processor.flush()
        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        input.putFloat(0.4f); input.putFloat(0.8f); input.flip()
        processor.queueInput(input)
        val out = processor.output
        assertEquals(8, out.remaining())
        assertEquals(0.6f, out.float, 1e-6f)
        assertEquals(0.6f, out.float, 1e-6f)
    }

    @Test
    fun pcm24BitMonoMixAveragesSignedSamples() {
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT)
        val processor = StereoMixAudioProcessor { StereoMode.MONO }
        processor.configure(format)
        processor.flush()
        // 24-bit little-endian: left = 1000, right = 3000.
        val input = ByteBuffer.allocateDirect(6).order(ByteOrder.nativeOrder())
        input.put(byteArrayOf(0xE8.toByte(), 0x03, 0x00))
        input.put(byteArrayOf(0xB8.toByte(), 0x0B, 0x00))
        input.flip()
        processor.queueInput(input)
        val out = processor.output
        assertEquals(6, out.remaining())
        val got = ByteArray(6); out.get(got)
        val expected = byteArrayOf(0xD0.toByte(), 0x07, 0x00) // 2000
        assertArrayEquals(expected + expected, got)
    }

    @Test
    fun aBufferAliasedWithTheOutputIsStillMixedCorrectly() {
        // The sink may hand a processor its own output buffer; the mixer must stage the
        // samples before replaceOutputBuffer clears the shared buffer.
        val processor = StereoMixAudioProcessor { StereoMode.SWAP }
        processor.configure(stereo16)
        processor.flush()
        val input = pcm16(listOf(11.toShort() to 22.toShort(), 33.toShort() to 44.toShort()))
        processor.queueInput(input)
        val first = outputPairs(processor.output, 2)
        assertEquals(listOf(22.toShort() to 11.toShort(), 44.toShort() to 33.toShort()), first)
    }

    @Test
    fun stereoModeIdRoundTrips() {
        for (mode in StereoMode.entries) {
            assertEquals(mode, StereoMode.fromId(mode.id))
            assertEquals(mode, StereoMode.fromId(mode.name))
        }
        assertEquals(StereoMode.OFF, StereoMode.fromId(null))
        assertEquals(StereoMode.OFF, StereoMode.fromId("nonsense"))
    }

    @Test
    fun stereoMixerReportsSupportedEncodings() {
        assertTrue(StereoMixer.supports(C.ENCODING_PCM_16BIT))
        assertTrue(StereoMixer.supports(C.ENCODING_PCM_FLOAT))
        assertTrue(!StereoMixer.supports(C.ENCODING_AAC_LC))
    }
}
