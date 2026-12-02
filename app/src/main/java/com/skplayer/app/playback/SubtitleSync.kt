package com.skplayer.app.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.SubtitleDecoderFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.extractor.text.SubtitleDecoder
import androidx.media3.extractor.text.SubtitleDecoderException
import androidx.media3.extractor.text.SubtitleInputBuffer
import androidx.media3.extractor.text.SubtitleOutputBuffer

/**
 * Subtitle synchronisation, implemented the Media3-compatible way (master plan P2).
 *
 * Media3 1.4.1 has no subtitle-delay parameter, so the offset is applied inside the
 * decoder that `TextRenderer` owns. **Where** it is applied matters, and audit
 * feedback moved it from the output side to the input side:
 *
 * - Shifting the **input** buffer's `timeUs` (and the decoder position) makes Media3
 *   itself produce the shifted cue timings. Flags, end-of-stream, output-buffer
 *   recycling and the cue timeline all stay Media3's own — nothing to reimplement
 *   and nothing to get subtly wrong.
 * - The earlier design wrapped `SubtitleOutputBuffer` and re-implemented its timing
 *   accessors. That lost the buffer flags (`isDecodeOnly`, `isEndOfStream`), which
 *   are final in `Buffer` and cannot be copied, so a preloaded cue could have been
 *   shown early. That whole class is gone.
 *
 * Seeking: `setPositionUs` is shifted too, because with an offset the cues that
 * belong at media time `P` live at `P - offset` in the unshifted stream. It is
 * clamped at 0 so the first cue of a file is never skipped.
 *
 * Live changes: the offset is read per input buffer, so changing it takes effect as
 * the next chunk is parsed — no reload, no restart.
 *
 * Device verification of lip-sync is BLOCKED (no hardware here).
 */
@UnstableApi
class ShiftingSubtitleDecoderFactory(
    private val delegate: SubtitleDecoderFactory = SubtitleDecoderFactory.DEFAULT,
    /** Offset in microseconds; positive shows subtitles later. */
    private val offsetUsProvider: () -> Long,
) : SubtitleDecoderFactory {

    override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

    override fun createDecoder(format: Format): SubtitleDecoder =
        ShiftingSubtitleDecoder(delegate.createDecoder(format), offsetUsProvider)
}

@UnstableApi
private class ShiftingSubtitleDecoder(
    private val delegate: SubtitleDecoder,
    private val offsetUsProvider: () -> Long,
) : SubtitleDecoder {

    override fun getName(): String = delegate.name

    override fun setOutputStartTimeUs(outputStartTimeUs: Long) {
        delegate.setOutputStartTimeUs(outputStartTimeUs)
    }

    override fun setPositionUs(positionUs: Long) {
        val offsetUs = offsetUsProvider()
        delegate.setPositionUs(SyncOffsetPolicy.decoderPositionUs(positionUs, offsetUs))
    }

    @Throws(SubtitleDecoderException::class)
    override fun dequeueInputBuffer(): SubtitleInputBuffer? = delegate.dequeueInputBuffer()

    @Throws(SubtitleDecoderException::class)
    override fun queueInputBuffer(inputBuffer: SubtitleInputBuffer) {
        val offsetUs = offsetUsProvider()
        if (offsetUs != 0L) {
            // Media3 re-assigns `timeUs` from the sample before every queue, so this
            // adjustment cannot accumulate across re-queues. End-of-stream buffers
            // keep their flag; only the time base moves.
            inputBuffer.timeUs = SyncOffsetPolicy.inputTimeUs(inputBuffer.timeUs, offsetUs)
        }
        delegate.queueInputBuffer(inputBuffer)
    }

    @Throws(SubtitleDecoderException::class)
    override fun dequeueOutputBuffer(): SubtitleOutputBuffer? = delegate.dequeueOutputBuffer()

    override fun flush() = delegate.flush()

    override fun release() = delegate.release()
}

/**
 * The renderers factory used by [Media3Backend]: the documented Media3 decoder
 * fallback, no extension decoders, and a text renderer that can shift subtitles.
 *
 * `DefaultRenderersFactory.buildTextRenderers(...)` and
 * `TextRenderer(TextOutput, Looper, SubtitleDecoderFactory)` were both verified
 * against the 1.4.1 jars before use.
 */
@UnstableApi
open class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
    /** Optional decoder ordering; Media3 reads it when the player is built. */
    mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector? = null,
) : DefaultRenderersFactory(context) {

    init {
        mediaCodecSelector?.let { setMediaCodecSelector(it) }
    }

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        // Replace Media3's text renderer with one that owns the shifting factory, so
        // embedded and side-loaded subtitles are treated identically.
        out.removeAll { renderer -> renderer is TextRenderer }
        out.add(
            TextRenderer(
                output,
                outputLooper,
                ShiftingSubtitleDecoderFactory(SubtitleDecoderFactory.DEFAULT, subtitleOffsetUs),
            ),
        )
    }
}
