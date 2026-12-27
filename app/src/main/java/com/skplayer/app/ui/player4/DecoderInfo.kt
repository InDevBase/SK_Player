@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Reports the decoder that is actually running.
 *
 * The previous build hard-coded "HW decoder (Media3) - active", which became misleading as soon
 * as the platform fell back to a software component (it does in this container). The selector
 * records the component ExoPlayer really picked; the UI shows that name and its kind, and the
 * settings row follows it instead of claiming hardware.
 */
object DecoderInfo {

    enum class Kind(val label: String) {
        HARDWARE("hardware"),
        SOFTWARE("software"),
        UNKNOWN("unknown"),
    }

    /** Software components ship with these prefixes; everything else on Android is vendor/HW. */
    fun classify(name: String?): Kind = when {
        name.isNullOrBlank() -> Kind.UNKNOWN
        name.startsWith("OMX.google.", ignoreCase = true) -> Kind.SOFTWARE
        name.startsWith("c2.android.", ignoreCase = true) -> Kind.SOFTWARE
        name.contains(".sw.", ignoreCase = true) -> Kind.SOFTWARE
        name.startsWith("OMX.", ignoreCase = true) -> Kind.HARDWARE
        name.startsWith("c2.", ignoreCase = true) -> Kind.HARDWARE
        else -> Kind.UNKNOWN
    }

    /** Records the component name of the last decoder ExoPlayer selected. */
    class RecordingSelector(
        private val delegate: MediaCodecSelector = MediaCodecSelector.DEFAULT,
    ) : MediaCodecSelector {
        @Volatile
        var activeName: String? = null
            private set

        override fun getDecoderInfos(
            mimeType: String,
            requiresSecureDecoder: Boolean,
            requiresTunnelingDecoder: Boolean,
        ): List<MediaCodecInfo> {
            val list = delegate.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            // record the video component only: the audio decoder would otherwise overwrite it
            if (list.isNotEmpty() && mimeType.startsWith("video/")) activeName = list.first().name
            return list
        }
    }
}
