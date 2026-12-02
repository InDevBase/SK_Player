package com.skplayer.app.playback

import android.content.Context
import android.os.Looper
import androidx.media3.common.Format
import androidx.media3.common.text.Cue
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
 * Media3 1.4.1 has **no** subtitle-delay parameter (`MediaItem.SubtitleConfiguration`
 * carries no timing, `Player` has no `setSubtitleOffset`), so the offset is applied
 * where Media3 allows it: at the decoder boundary that `TextRenderer` owns. The
 * verified mechanism, checked against the 1.4.1 jars:
 *
 * - `DefaultRenderersFactory.buildTextRenderers(...)` is protected and overridable,
 * - `TextRenderer(TextOutput, Looper, SubtitleDecoderFactory)` is public,
 * - `SubtitleDecoderFactory.createDecoder(Format)` is the injection point,
 * - `SubtitleDecoder` extends `Decoder<SubtitleInputBuffer, SubtitleOutputBuffer,
 *   SubtitleDecoderException>` and `SubtitleOutputBuffer` exposes `setContent`,
 *   `timeUs` and the `Subtitle` timing accessors to override.
 *
 * Every cue is shifted by a single, bounded offset ([SyncOffsetPolicy]); the shift
 * is read per dequeue, so a change takes effect immediately without a reload.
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
        delegate.setPositionUs(positionUs)
    }

    @Throws(SubtitleDecoderException::class)
    override fun dequeueInputBuffer(): SubtitleInputBuffer? = delegate.dequeueInputBuffer()

    @Throws(SubtitleDecoderException::class)
    override fun queueInputBuffer(inputBuffer: SubtitleInputBuffer) {
        delegate.queueInputBuffer(inputBuffer)
    }

    @Throws(SubtitleDecoderException::class)
    override fun dequeueOutputBuffer(): SubtitleOutputBuffer? {
        val buffer = delegate.dequeueOutputBuffer() ?: return null
        val shiftUs = offsetUsProvider()
        // Zero offset stays a zero-cost pass-through.
        if (shiftUs == 0L) return buffer
        return ShiftedSubtitleOutputBuffer().apply { bind(buffer, shiftUs) }
    }

    override fun flush() = delegate.flush()

    override fun release() = delegate.release()
}

/**
 * A `SubtitleOutputBuffer` that presents another buffer's cues shifted in time.
 *
 * `setContent(timeUs, this, 0)` is reused so the buffer's own bookkeeping (time,
 * flags, subsample offset) is Media3's, while the timing accessors are shifted. The
 * contained subtitle is the source buffer, which keeps cue objects (and their
 * styling) untouched.
 */
@UnstableApi
private class ShiftedSubtitleOutputBuffer : SubtitleOutputBuffer() {

    private var source: SubtitleOutputBuffer? = null
    private var shiftUs: Long = 0L

    fun bind(source: SubtitleOutputBuffer, shiftUs: Long) {
        this.source = source
        this.shiftUs = shiftUs
        setContent(source.timeUs + shiftUs, source, 0L)
    }

    override fun getEventTimeCount(): Int = source?.eventTimeCount ?: 0

    override fun getEventTime(index: Int): Long = (source?.getEventTime(index) ?: 0L) + shiftUs

    override fun getNextEventTimeIndex(timeUs: Long): Int =
        source?.getNextEventTimeIndex(timeUs - shiftUs) ?: -1

    override fun getCues(timeUs: Long): List<Cue> =
        source?.getCues(timeUs - shiftUs) ?: emptyList()

    override fun release() {
        source?.release()
        source = null
    }

    override fun clear() {
        super.clear()
        source = null
        shiftUs = 0L
    }
}

/**
 * The renderers factory used by [Media3Backend]: the documented Media3 decoder
 * fallback, no extension decoders, and a text renderer that can shift subtitles.
 */
@UnstableApi
open class SkRenderersFactory(
    context: Context,
    private val subtitleOffsetUs: () -> Long,
) : DefaultRenderersFactory(context) {

    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
        // Replace Media3's text renderer with one that owns the shifting factory, so
        // every subtitle path (embedded and side-loaded) is affected consistently.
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
