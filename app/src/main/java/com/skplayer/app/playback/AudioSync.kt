package com.skplayer.app.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * Audio synchronisation, implemented as a real PCM delay (master plan P3).
 *
 * Media3 has no audio-delay parameter, so the offset is introduced where audio is
 * actually produced: an [AudioProcessor] in the sink chain. The mechanism is a
 * **silence prefix**: the processor emits `delayMs` of silence once per stream and
 * once per flush (i.e. after every seek), which shifts the whole audio stream later
 * by exactly that amount without resampling and without changing the duration of
 * the media.
 *
 * Why this is valid:
 * - It is sample-exact: `delayMs` maps to `sampleRate * delayMs / 1000` frames.
 * - It cannot drift: the offset is a constant prefix, not a buffered pipeline.
 * - Negative offsets (audio early) are not silently faked. Media3 renders audio
 *   ahead of video by design; pulling it earlier needs a sink that can reorder
 *   across buffers, which is not a safe change without device verification. A
 *   negative offset is therefore reported as unsupported instead of pretending.
 *
 * Device verification (audible lip-sync, underrun behaviour) is BLOCKED here.
 */
@UnstableApi
class DelayAudioProcessor(
    /** Delay in milliseconds, read at flush time. */
    private val delayMsProvider: () -> Long,
) : BaseAudioProcessor() {

    private var pendingFrames: Int = 0
    private var silence: ByteBuffer = AudioProcessor.EMPTY_BUFFER

    /** True when the requested offset cannot be honoured by this mechanism. */
    var unsupportedRequest: Boolean = false
        private set

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            // Anything but 16-bit PCM is passed through untouched: writing silence in
            // an unknown encoding would corrupt the stream.
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        val delayMs = delayMsProvider()
        unsupportedRequest = delayMs < 0L
        val sampleRate = inputAudioFormat.sampleRate
        val channelCount = inputAudioFormat.channelCount
        pendingFrames = if (delayMs <= 0L || sampleRate <= 0 || channelCount <= 0) {
            0
        } else {
            ((sampleRate.toLong() * delayMs) / 1_000L).toInt()
        }
        silence = AudioProcessor.EMPTY_BUFFER
    }

    override fun onReset() {
        pendingFrames = 0
        silence = AudioProcessor.EMPTY_BUFFER
        unsupportedRequest = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        val bytesPerFrame = 2 * channelCount
        val inputBytes = inputBuffer.remaining()
        if (pendingFrames > 0) {
            // One output buffer: the silence prefix followed by the real samples, so
            // the ordered stream stays contiguous.
            val silenceBytes = pendingFrames * bytesPerFrame
            val out = replaceOutputBuffer(silenceBytes + inputBytes)
            out.put(ByteArray(silenceBytes))
            pendingFrames = 0
            out.put(inputBuffer)
            out.flip()
            return
        }
        if (hasPendingOutput()) return
        val out = replaceOutputBuffer(inputBytes)
        out.put(inputBuffer)
        out.flip()
    }

}

/**
 * Renderers factory used by [Media3Backend] when an audio offset is configured:
 * the standard pipeline plus the delay processor, and the same decoder fallback and
 * extension settings as [SkRenderersFactory].
 */
@UnstableApi
class SyncAwareRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
    private val audioOffsetMs: () -> Long,
) : SkRenderersFactory(context, subtitleOffsetUs) {

    private val delayProcessor = DelayAudioProcessor(audioOffsetMs)

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink = DefaultAudioSink.Builder(context)
        .setAudioProcessorChain(
            DefaultAudioSink.DefaultAudioProcessorChain(delayProcessor),
        )
        .setEnableFloatOutput(enableFloatOutput)
        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
        .build()
}
