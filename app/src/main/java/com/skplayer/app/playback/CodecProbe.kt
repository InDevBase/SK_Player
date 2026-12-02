package com.skplayer.app.playback

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/**
 * Reads this device's decoder table once and turns it into the pure
 * [CodecCapability] model that [DecoderPolicy] works with.
 *
 * Nothing is invented here: every entry is a codec the platform actually
 * reports. Hardware/software flags come from the platform on API 29+, and from
 * the well-known naming convention (`c2.android.*`, `OMX.google.*`) below that,
 * because `MediaCodecInfo.isHardwareAccelerated` does not exist there.
 */
object CodecProbe {

    @Volatile
    private var cache: List<CodecCapability>? = null

    /** Cached snapshot; the first call costs one `MediaCodecList` walk. */
    fun cached(): List<CodecCapability> = cache ?: build().also { cache = it }

    /** Test hook: forget the snapshot (e.g. after a device configuration change). */
    fun invalidate() {
        cache = null
    }

    private fun build(): List<CodecCapability> = runCatching {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.mapNotNull { info ->
            runCatching {
                val hardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !looksLikePlatformSoftware(info.name)
                }
                val softwareOnly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isSoftwareOnly
                } else {
                    looksLikePlatformSoftware(info.name)
                }
                val video = info.supportedTypes
                    .filter { it.startsWith("video/") }
                    .mapNotNull { mime -> runCatching { info.getCapabilitiesForType(mime) }.getOrNull() }
                val caps = video.firstOrNull()?.videoCapabilities
                val tenBit = video.any { mimeCaps ->
                    mimeCaps.profileLevels.any { profile ->
                        profile.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                            profile.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                            profile.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2 ||
                            profile.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR
                    }
                }
                CodecCapability(
                    codecName = info.name,
                    mimeTypes = info.supportedTypes.toSet(),
                    isHardwareAccelerated = hardware,
                    isSoftwareOnly = softwareOnly,
                    maxWidth = caps?.supportedWidths?.upper ?: 0,
                    maxHeight = caps?.supportedHeights?.upper ?: 0,
                    supportsTenBit = tenBit,
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    private fun looksLikePlatformSoftware(name: String): Boolean =
        name.startsWith("c2.android.") || name.startsWith("OMX.google.")
}
