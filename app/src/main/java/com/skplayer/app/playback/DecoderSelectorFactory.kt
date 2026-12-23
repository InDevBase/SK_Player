package com.skplayer.app.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * A real `MediaCodecSelector` driven by [DecoderPolicy] (checklist B-12).
 *
 * Media3 asks the selector for the decoders of a MIME type in priority order and
 * tries them in that order, so ordering *is* the selection mechanism. This selector:
 *
 * 1. asks Media3 for its own candidate list (`MediaCodecSelector.DEFAULT`), so only
 *    codecs the platform actually exposes — and only decoders — can ever be returned;
 * 2. orders those candidates by the policy's tested preference (hardware first, or
 *    software first when [preferSoftware] is set), using the device capability table;
 * 3. keeps every candidate. Nothing is filtered out, so Media3's own decoder fallback
 *    still has somewhere to go.
 *
 * It is installed at player construction (`SkRenderersFactory`), which is the only
 * point Media3 re-reads the selector. It is deliberately **not** exposed as a UI
 * switch: applying it to a running engine would require rebuilding the player, and a
 * control that silently did nothing until the next launch would be a fake control.
 */
@UnstableApi
object DecoderSelectorFactory {

    /**
     * Dynamic variant read on every decoder query: Playback Rescue can flip to software-first
     * after a decoder failure and re-prepare without rebuilding the engine.
     */
    fun createDynamic(
        preferSoftware: () -> Boolean,
        capabilities: () -> List<CodecCapability> = { CodecProbe.cachedOrNull().orEmpty() },
        delegate: MediaCodecSelector = MediaCodecSelector.DEFAULT,
    ): MediaCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val candidates = delegate.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        if (candidates.size <= 1) {
            candidates
        } else {
            val order = DecoderPolicy.selectionOrder(
                request = DecoderRequest(mimeType = mimeType),
                capabilities = capabilities(),
                softwareFirst = preferSoftware(),
            )
            if (order.isEmpty()) {
                candidates
            } else {
                candidates.sortedBy { info -> rank(info, order) }
            }
        }
    }

    /** Rank of [info] in the policy order; unknown codecs go last, keeping their order. */
    private fun rank(info: MediaCodecInfo, order: List<String>): Int {
        val index = order.indexOfFirst { it.equals(info.name, ignoreCase = true) }
        return if (index >= 0) index else Int.MAX_VALUE
    }
}
