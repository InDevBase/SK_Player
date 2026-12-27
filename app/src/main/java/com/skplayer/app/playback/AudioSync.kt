package com.skplayer.app.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * Audio synchronisation through a real PCM delay (master plan P3).
 *
 * ### The mechanism
 *
 * Media3 has no audio-delay parameter, so the offset is introduced in the sink
 * chain: the processor emits `delayMs` of silence once per stream and once per
 * flush (i.e. after every seek), which shifts the audio later by exactly that
 * amount without resampling.
 *
 * ### The clock problem the audit pointed at
 *
 * Inserting samples changes the **output** timeline, so a naive processor makes
 * Media3's audio clock disagree with the timeline: the sink sees more frames than
 * the media contains, the reported position runs ahead, and A/V sync drifts by
 * precisely the offset — the opposite of the intent. In Media3 1.4.1 the sink maps
 * durations exclusively through [DelayAudioProcessorChain.getMediaDuration], which
 * subtracts the inserted amount again so the sink converts its playback-head position
 * back into media time correctly. That mapping — not the silence itself — is what
 * keeps audio and video aligned. [getDurationAfterProcessorApplied] is retained as a
 * forward-compatible declaration for newer Media3 versions; it is not consulted by
 * the 1.4.1 sink (verified against the 1.4.1 bytecode).
 *
 * The arithmetic lives in [AudioDelayClock] so it is unit tested independently of
 * the platform sink. Whether the *rendered* result is in sync is device-only.
 */
@UnstableApi
class DelayAudioProcessor(
    private val stereoMode: () -> StereoMode = { StereoMode.ORIGINAL },
    /** Delay in milliseconds, read at flush time and for duration accounting. */
    private val delayMsProvider: () -> Long,
) : BaseAudioProcessor() {

    private var pendingFrames: Int = 0

    /** Delay actually inserted at the most recent flush; the clock uses the same value. */
    @Volatile
    var appliedDelayMs: Long = 0L
        private set

    /** The currently applied delay in microseconds (0 when disabled). */
    fun delayUs(): Long = AudioDelayClock.delayUs(appliedDelayMs)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (!Util.isEncodingLinearPcm(inputAudioFormat.encoding)) {
            // Writing silence into an unknown encoding would corrupt the stream.
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    /** Clears the mapping when the sink switches away from a PCM pipeline (passthrough). */
    fun resetAppliedDelay() {
        pendingFrames = 0
        appliedDelayMs = 0L
    }

    /**
     * The sink asks how long the output will be. The silence prefix makes it longer
     * by exactly the delay, which is what keeps the clock mapping consistent.
     */
    override fun getDurationAfterProcessorApplied(inputDurationUs: Long): Long =
        AudioDelayClock.outputDurationUs(inputDurationUs, appliedDelayMs)

    override fun onFlush() {
        val delayMs = delayMsProvider().coerceAtLeast(0L)
        // Snapshot the delay AT FLUSH: pending silence and the clock mapping must come from the
        // same value until the next flush (a mid-stream nudge takes effect at the next seek/start).
        appliedDelayMs = delayMs
        val sampleRate = inputAudioFormat.sampleRate
        val channelCount = inputAudioFormat.channelCount
        pendingFrames = AudioDelayClock.silenceFrames(delayMs, sampleRate, channelCount)
    }

    override fun onReset() {
        pendingFrames = 0
        appliedDelayMs = 0L
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        val bytesPerFrame = Util.getPcmFrameSize(inputAudioFormat.encoding, channelCount)
            .coerceAtLeast(1)
        val inputBytes = inputBuffer.remaining()
        val mode = if (channelCount == 2 && inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) stereoMode() else StereoMode.ORIGINAL
        if (pendingFrames > 0) {
            // One output buffer: silence prefix followed by the real samples, so the
            // ordered stream stays contiguous.
            val silenceBytes = pendingFrames * bytesPerFrame
            val out = replaceOutputBuffer(silenceBytes + inputBytes)
            AudioBufferCopy.withSilencePrefix(out, inputBuffer, silenceBytes, inputBytes)
            mode.mix(out, silenceBytes)
            pendingFrames = 0
            out.flip()
            return
        }
        if (hasPendingOutput()) return
        val out = replaceOutputBuffer(inputBytes)
        AudioBufferCopy.passThrough(out, inputBuffer)
        mode.mix(out, 0)
        out.flip()
    }
}

/**
 * The byte-copy rules of the delay processor, pure and unit tested.
 *
 * Playback died with `IllegalArgumentException: The source buffer is this buffer` inside
 * `java.nio.ByteBuffer.put`, thrown from [DelayAudioProcessor.queueInput], and ExoPlayer surfaced
 * it as "Cannot play this video". The sink may hand the processor a buffer that *is* its own
 * output buffer (pass-through, when no silence is pending), and `put` on itself throws - so the
 * whole playback failed whenever the delay processor was in the chain, even at offset 0.
 *
 * These helpers never write a buffer onto itself, and stage the samples before writing a prefix so
 * an overlapping move cannot clobber them.
 */
internal object AudioBufferCopy {

    /** Pass-through copy; a buffer is never put onto itself. */
    fun passThrough(output: ByteBuffer, input: ByteBuffer) {
        // Aliased: the bytes are already in place and the pending size was just declared.
        if (output === input) return
        output.put(input)
    }

    /** [silenceBytes] of silence followed by exactly [sampleBytes] of samples. */
    fun withSilencePrefix(
        output: ByteBuffer,
        input: ByteBuffer,
        silenceBytes: Int,
        sampleBytes: Int,
    ) {
        if (output === input) {
            // Stage the samples first: writing the prefix would overwrite them in place. The count
            // is explicit because a grown aliased buffer's remaining() also covers the new prefix.
            val samples = ByteArray(sampleBytes)
            val reader = input.duplicate()
            reader.limit(reader.position() + sampleBytes)
            reader.get(samples)
            output.put(ByteArray(silenceBytes))
            output.put(samples)
            return
        }
        val reader = input.duplicate()
        reader.limit(reader.position() + sampleBytes)
        output.put(ByteArray(silenceBytes))
        output.put(reader)
        // Consume the copied samples from the real input buffer: Media3 computes consumed bytes
        // as before.remaining() - after.remaining(). Leaving the source untouched re-queued the
        // same samples a second time after the silence-prefixed buffer.
        val advance = sampleBytes.coerceAtMost(input.remaining())
        input.position(input.position() + advance)
    }
}

/**
 * The clock arithmetic of the audio delay, pure and unit tested.
 *
 * `output = input + delay` (we insert silence), therefore
 * `media = output - delay` (what the sink must report as media time).
 */
object AudioDelayClock {

    /** Delay microseconds for a millisecond request; negative requests count as 0. */
    fun delayUs(delayMs: Long): Long = if (delayMs > 0L) delayMs * 1_000L else 0L

    /** Output duration for an input duration, including the inserted silence. */
    fun outputDurationUs(inputDurationUs: Long, delayMs: Long): Long =
        inputDurationUs.coerceAtLeast(0L) + delayUs(delayMs)

    /**
     * Media duration for a playback duration observed at the sink, i.e. the inverse
     * of [outputDurationUs]. Never negative.
     */
    fun mediaDurationUs(playbackDurationUs: Long, delayMs: Long): Long =
        (playbackDurationUs - delayUs(delayMs)).coerceAtLeast(0L)

    /** Frames of silence for a delay, or 0 when the delay or format is unusable. */
    fun silenceFrames(delayMs: Long, sampleRate: Int, channelCount: Int): Int {
        val delay = delayUs(delayMs)
        if (delay <= 0L || sampleRate <= 0 || channelCount <= 0) return 0
        val frames = (sampleRate.toLong() * delay) / 1_000_000L
        return frames.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }
}

/**
 * Wraps Media3's default chain so the sink's media-time conversion accounts for the
 * inserted silence. Without this the reported position runs ahead by the offset.
 */
@UnstableApi
class DelayAudioProcessorChain(
    private val appliedDelayMsProvider: () -> Long,
    private val delegate: DefaultAudioSink.DefaultAudioProcessorChain,
) : AudioProcessorChain {

    override fun getAudioProcessors(): Array<AudioProcessor> = delegate.audioProcessors

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters =
        delegate.applyPlaybackParameters(playbackParameters)

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean =
        delegate.applySkipSilenceEnabled(skipSilenceEnabled)

    override fun getMediaDuration(playbackDurationUs: Long): Long =
        AudioDelayClock.mediaDurationUs(delegate.getMediaDuration(playbackDurationUs), appliedDelayMsProvider())

    override fun getSkippedOutputFrameCount(): Long = delegate.skippedOutputFrameCount
}

/**
 * Delegating AudioSink wrapper: when DefaultAudioSink configures a non-PCM (passthrough)
 * stream it skips our processor pipeline entirely, so stale silence compensation from a
 * previous PCM stream must not leak into its clock mapping.
 */
@UnstableApi
private class DelayAwareAudioSink(
    private val delegate: AudioSink,
    private val delayProcessor: DelayAudioProcessor,
) : AudioSink by delegate {

    override fun configure(
        format: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?,
    ) {
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW) {
            delayProcessor.resetAppliedDelay()
        }
        delegate.configure(format, specifiedBufferSize, outputChannels)
    }
}

/**
 * Renderers factory used by [Media3Backend]: subtitle shifting, the audio delay in
 * the sink chain, the documented decoder fallback and no extension decoders.
 */
@UnstableApi
class SyncAwareRenderersFactory(
    context: Context,
    subtitleOffsetUs: () -> Long,
    private val audioOffsetMs: () -> Long,
    stereoMode: () -> StereoMode,
    preferSoftwareDecoder: Boolean = false,
    softwareFirstProvider: (() -> Boolean)? = null,
    private val onAudioSink: (AudioSink) -> Unit = {},
) : SkRenderersFactory(
    context,
    subtitleOffsetUs,
    DecoderSelectorFactory.createDynamic(
        preferSoftware = { softwareFirstProvider?.invoke() ?: preferSoftwareDecoder },
    ),
) {

    private val delayProcessor = DelayAudioProcessor(stereoMode, audioOffsetMs)

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val chain = DefaultAudioSink.DefaultAudioProcessorChain(delayProcessor)
        val sink = DefaultAudioSink.Builder(context)
            .setAudioProcessorChain(DelayAudioProcessorChain({ delayProcessor.appliedDelayMs }, chain))
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
        val wrapped = DelayAwareAudioSink(sink, delayProcessor)
        onAudioSink(wrapped)
        return wrapped
    }
}
