package com.skplayer.app.playback

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/**
 * Reads this device's **decoder** table and turns it into the pure
 * [CodecCapability] model that [DecoderPolicy] works with.
 *
 * Audit E04 fixes:
 * - **Encoders are excluded.** A device usually lists an encoder for a MIME it
 *   cannot decode; including it made "no decoder" look like "decoder available".
 * - **One entry per MIME type.** Resolution and 10-bit support are read from that
 *   MIME's own `CodecCapabilities`, so HEVC limits are never applied to H.264.
 * - **Almost never built on the UI thread.** Enumeration is expensive (hundreds of
 *   entries); callers use [prefetch] from a background dispatcher and read
 *   [cachedOrNull] — which never enumerates — from the UI.
 */
object CodecProbe {

    @Volatile
    private var cache: List<CodecCapability>? = null

    /** Never enumerates; returns null until [prefetch] has run once. */
    fun cachedOrNull(): List<CodecCapability>? = cache

    /**
     * Builds the snapshot once. Call from `Dispatchers.IO` (or any worker thread):
     * this is the only method that touches `MediaCodecList`.
     */
    fun prefetch(): List<CodecCapability> = cache ?: build().also { cache = it }

    /** Test hook: forget the snapshot. */
    fun invalidate() {
        cache = null
    }

    private fun build(): List<CodecCapability> = runCatching {
        val out = mutableListOf<CodecCapability>()
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.forEach { info ->
            if (info.isEncoder) return@forEach
            runCatching {
                info.supportedTypes
                    .filter { it.startsWith("video/") || it.startsWith("audio/") }
                    .forEach { mime ->
                        val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull()
                            ?: return@forEach
                        val (hardware, softwareOnly) = classify(info)
                        out += CodecCapability(
                            codecName = info.name,
                            mimeType = mime,
                            isHardwareAccelerated = hardware,
                            isSoftwareOnly = softwareOnly,
                            maxWidth = caps.videoCapabilities?.supportedWidths?.upper ?: 0,
                            maxHeight = caps.videoCapabilities?.supportedHeights?.upper ?: 0,
                            supportsTenBit = supportsTenBit(caps, mime),
                        )
                    }
            }
        }
        out
    }.getOrDefault(emptyList())

    /**
     * Hardware/software flags, reconciled so the two can never both be true for one
     * codec. The platform answers on API 29+; below that the naming convention does.
     * A platform codec with a known software-only prefix is treated as software
     * even if the platform claims hardware support, because such codecs are the
     * ones that fail on real streams.
     */
    private fun classify(info: MediaCodecInfo): Pair<Boolean, Boolean> {
        val byName = DecoderStatusClassifier.looksLikePlatformSoftware(info.name)
        val platformHardware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            !byName
        }
        val platformSoftware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isSoftwareOnly
        } else {
            byName
        }
        val softwareOnly = platformSoftware || byName
        val hardware = platformHardware && !softwareOnly
        return hardware to softwareOnly
    }

    private fun supportsTenBit(caps: MediaCodecInfo.CodecCapabilities, mime: String): Boolean {
        if (!mime.startsWith("video/")) return false
        val profiles = caps.profileLevels.map { it.profile }.toSet()
        // Profiles available since API 24 (minSdk is 26).
        val baseline = profiles.any { profile ->
            profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2
        }
        if (baseline) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        // HDR-flavoured 10-bit profiles are API 29+; the values are inlined, but the
        // guard keeps lint honest about the platform level they came from.
        return profiles.any { profile ->
            profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus ||
                profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR ||
                profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 ||
                profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 ||
                profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10Plus
        }
    }
}
