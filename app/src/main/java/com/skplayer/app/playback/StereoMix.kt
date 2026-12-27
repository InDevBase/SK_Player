package com.skplayer.app.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.nio.ByteBuffer

/**
 * Stereo channel mode, applied to real decoded PCM in the audio sink chain.
 *
 * Media3 1.4.1 has no channel-mixing control on its stock sink, so SK Player mixes the
 * samples itself in [StereoMixAudioProcessor] (a documented `AudioProcessor` in the
 * `DefaultAudioSink` chain, next to the audio-delay processor). Every mode is computed
 * from the decoded samples on the renderer thread — none of them is a label-only row.
 */
enum class StereoMode(val id: String, val label: String, val detail: String) {
    OFF("off", "Off", "Play the track as it was decoded."),
    MONO("mono", "Mono mix", "Both speakers play the average of left and right."),
    SWAP("swap", "Swap L/R", "Left and right channels are exchanged."),
    LEFT("left", "Left only", "The left channel plays on both speakers."),
    RIGHT("right", "Right only", "The right channel plays on both speakers.");

    companion object {
        fun fromId(id: String?): StereoMode =
            entries.firstOrNull { it.id.equals(id, true) || it.name.equals(id, true) } ?: OFF
    }
}

/** Live, cross-thread holder shared by the UI and the renderer (same role as `SyncOffsets`). */
class StereoMixSignal(initial: StereoMode = StereoMode.OFF) {
    @Volatile
    var mode: StereoMode = initial
}

/**
 * Applies a [StereoMode] to linear PCM.
 *
 * - Stereo (2 ch) input keeps its channel count; the mode changes the sample mapping only.
 * - Mono (1 ch) input is widened to stereo so a later mode change never has to reconfigure
 *   the sink; every mode on a mono source yields the same dual-mono result.
 * - More than 2 channels is passed through untouched: those tracks are mapped by the sink's
 *   own channel-mapping stage, and this processor must not break them.
 *
 * The mode is read for every buffer, so changing it in the dialog takes effect on the next
 * few milliseconds of audio without restarting playback.
 */
@UnstableApi
class StereoMixAudioProcessor(
    private val modeProvider: () -> StereoMode,
) : BaseAudioProcessor() {

    private var stage = ByteArray(0)
    private var mixed = ByteArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (!Util.isEncodingLinearPcm(inputAudioFormat.encoding)) {
            // Non-PCM (passthrough) bypasses the processor chain; refuse it like the delay
            // processor does instead of corrupting the stream.
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val channels = inputAudioFormat.channelCount
        // Mono is widened once at configure time; stereo stays stereo; >2 and encodings
        // without a mixing rule stay untouched.
        val outputChannels = if (channels == 1 && StereoMixer.supports(inputAudioFormat.encoding)) 2 else channels
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, outputChannels, inputAudioFormat.encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val inChannels = inputAudioFormat.channelCount
        val encoding = inputAudioFormat.encoding
        val inBytes = inputBuffer.remaining()
        val mode = modeProvider()

        // Stage the samples first: the sink may hand us its own output buffer (aliasing), and
        // replaceOutputBuffer clears it.
        if (stage.size < inBytes) stage = ByteArray(inBytes)
        inputBuffer.duplicate().get(stage, 0, inBytes)
        inputBuffer.position(inputBuffer.limit())

        // Pass-through cases: untouched channel layouts, encodings without a mapping rule,
        // and Off on a stereo source.
        if (inChannels <= 0 || inChannels > 2 || !StereoMixer.supports(encoding) ||
            (inChannels == 2 && mode == StereoMode.OFF)
        ) {
            val out = replaceOutputBuffer(inBytes)
            out.put(stage, 0, inBytes)
            out.flip()
            return
        }

        val frameBytes = Util.getPcmFrameSize(encoding, inChannels.coerceAtLeast(1)).coerceAtLeast(1)
        val frames = inBytes / frameBytes
        val usableIn = frames * frameBytes
        val outChannels = 2
        val outFrameBytes = Util.getPcmFrameSize(encoding, outChannels).coerceAtLeast(1)
        val outBytes = frames * outFrameBytes
        if (mixed.size < outBytes) mixed = ByteArray(outBytes)
        StereoMixer.transform(stage, frames, inChannels, encoding, mode, mixed)

        val trailing = inBytes - usableIn
        val out = replaceOutputBuffer(outBytes + trailing)
        out.put(mixed, 0, outBytes)
        if (trailing > 0) out.put(stage, usableIn, trailing)
        out.flip()
    }
}

/**
 * Pure sample mapping behind [StereoMixAudioProcessor], unit tested on the JVM.
 *
 * Supports every linear PCM encoding Media3 can hand a processor (8/16/24/32-bit integer
 * and float). Sample bytes are written in the platform's native (little-endian) order,
 * which is the order PCM buffers arrive in.
 */
object StereoMixer {

    fun transform(
        src: ByteArray,
        frames: Int,
        inChannels: Int,
        encoding: Int,
        mode: StereoMode,
        dst: ByteArray,
    ): Int {
        val bytesPerSample = sampleBytes(encoding)
        val frameBytes = bytesPerSample * inChannels

        // Mono → dual mono stereo, or pass-through for unknown layouts.
        if (inChannels == 1) {
            for (f in 0 until frames) {
                val s = f * bytesPerSample
                val d = f * bytesPerSample * 2
                System.arraycopy(src, s, dst, d, bytesPerSample)
                System.arraycopy(src, s, dst, d + bytesPerSample, bytesPerSample)
            }
            return frames * bytesPerSample * 2
        }
        if (inChannels != 2) {
            System.arraycopy(src, 0, dst, 0, frames * frameBytes)
            return frames * frameBytes
        }

        val outFrameBytes = bytesPerSample * 2
        for (f in 0 until frames) {
            val s = f * frameBytes
            val d = f * outFrameBytes
            val left = s
            val right = s + bytesPerSample
            when (mode) {
                StereoMode.OFF -> {
                    System.arraycopy(src, left, dst, d, bytesPerSample)
                    System.arraycopy(src, right, dst, d + bytesPerSample, bytesPerSample)
                }
                StereoMode.SWAP -> {
                    System.arraycopy(src, right, dst, d, bytesPerSample)
                    System.arraycopy(src, left, dst, d + bytesPerSample, bytesPerSample)
                }
                StereoMode.LEFT -> {
                    System.arraycopy(src, left, dst, d, bytesPerSample)
                    System.arraycopy(src, left, dst, d + bytesPerSample, bytesPerSample)
                }
                StereoMode.RIGHT -> {
                    System.arraycopy(src, right, dst, d, bytesPerSample)
                    System.arraycopy(src, right, dst, d + bytesPerSample, bytesPerSample)
                }
                StereoMode.MONO -> averageSample(src, left, right, encoding, dst, d)
            }
        }
        return frames * outFrameBytes
    }

    /** True when [encoding] has an arithmetic rule in [transform] (little-endian PCM + float). */
    fun supports(encoding: Int): Boolean = when (encoding) {
        C.ENCODING_PCM_8BIT, C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT,
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> true
        else -> false
    }

    fun sampleBytes(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 1
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
        else -> 2
    }

    private fun averageSample(
        src: ByteArray,
        left: Int,
        right: Int,
        encoding: Int,
        dst: ByteArray,
        out: Int,
    ) {
        when (encoding) {
            C.ENCODING_PCM_8BIT -> {
                val avg = ((src[left].toInt() and 0xFF) + (src[right].toInt() and 0xFF)) / 2
                dst[out] = avg.toByte(); dst[out + 1] = avg.toByte()
            }
            C.ENCODING_PCM_16BIT -> {
                val a = readShortLe(src, left).toInt()
                val b = readShortLe(src, right).toInt()
                val avg = ((a + b) / 2).toShort()
                writeShortLe(dst, out, avg); writeShortLe(dst, out + 2, avg)
            }
            C.ENCODING_PCM_24BIT -> {
                val a = read24Le(src, left)
                val b = read24Le(src, right)
                val avg = (a + b) / 2
                write24Le(dst, out, avg); write24Le(dst, out + 3, avg)
            }
            C.ENCODING_PCM_32BIT -> {
                val a = readIntLe(src, left)
                val b = readIntLe(src, right)
                val avg = ((a.toLong() + b.toLong()) / 2L).toInt()
                writeIntLe(dst, out, avg); writeIntLe(dst, out + 4, avg)
            }
            C.ENCODING_PCM_FLOAT -> {
                val a = Float.fromBits(readIntLe(src, left))
                val b = Float.fromBits(readIntLe(src, right))
                val avg = (a + b) * 0.5f
                val bits = avg.toRawBits()
                writeIntLe(dst, out, bits); writeIntLe(dst, out + 4, bits)
            }
            else -> {
                System.arraycopy(src, left, dst, out, 2)
                System.arraycopy(src, left, dst, out + 2, 2)
            }
        }
    }

    private fun readShortLe(b: ByteArray, o: Int): Short =
        ((b[o].toInt() and 0xFF) or (b[o + 1].toInt() shl 8)).toShort()

    private fun writeShortLe(b: ByteArray, o: Int, v: Short) {
        b[o] = v.toInt().toByte()
        b[o + 1] = (v.toInt() shr 8).toByte()
    }

    private fun read24Le(b: ByteArray, o: Int): Int {
        val raw = (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            (b[o + 2].toInt() shl 16)
        return raw
    }

    private fun write24Le(b: ByteArray, o: Int, v: Int) {
        b[o] = v.toByte()
        b[o + 1] = (v shr 8).toByte()
        b[o + 2] = (v shr 16).toByte()
    }

    private fun readIntLe(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or
            ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or
            (b[o + 3].toInt() shl 24)

    private fun writeIntLe(b: ByteArray, o: Int, v: Int) {
        b[o] = v.toByte()
        b[o + 1] = (v shr 8).toByte()
        b[o + 2] = (v shr 16).toByte()
        b[o + 3] = (v shr 24).toByte()
    }
}
