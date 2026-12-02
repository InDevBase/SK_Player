package com.skplayer.app.playback

/**
 * What one decoder on this device can do, in a form that is independent of the
 * Android framework so the selection policy can be tested with synthetic tables.
 *
 * [CodecProbe] turns the real `MediaCodecList` into this model; nothing else in
 * the app touches `MediaCodecInfo`.
 */
data class CodecCapability(
    val codecName: String,
    val mimeTypes: Set<String>,
    val isHardwareAccelerated: Boolean,
    val isSoftwareOnly: Boolean,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    /** True when the codec advertises 10-bit / Main10 support. */
    val supportsTenBit: Boolean = false,
) {
    fun handles(mime: String): Boolean = mimeTypes.any { it.equals(mime, ignoreCase = true) }
}

/** What the media needs from a decoder. */
data class DecoderRequest(
    val mimeType: String?,
    val width: Int = 0,
    val height: Int = 0,
    /** HEVC Main10 / VP9 profile 2 style content. */
    val tenBit: Boolean = false,
)

/** Why a decode cannot be attempted on this device. */
enum class DecoderBlockReason {
    /** The container was parsed but the video MIME type is unknown. */
    UNKNOWN_CODEC,

    /** No hardware and no platform software decoder can handle this MIME. */
    NO_DECODER,
}

sealed interface DecoderDecision {
    /** A hardware-accelerated decoder is available and fits the stream. */
    data class Hardware(override val codecName: String) : DecoderDecision

    /** Only a platform software decoder can handle it (slower, more battery). */
    data class Software(override val codecName: String) : DecoderDecision

    data object Blocked : DecoderDecision

    val isBlocked: Boolean get() = this is Blocked
    val codecName: String? get() = when (this) {
        is Hardware -> codecName
        is Software -> codecName
        Blocked -> null
    }
}

/**
 * Hardware-first decoder selection with an explicit, evidence-based fallback.
 *
 * Rules (all unit tested):
 * 1. Never invent a mode: a decision names a real codec from the capability table.
 * 2. Prefer hardware, but only when it advertises the resolution (and 10-bit when
 *    the content needs it).
 * 3. Fall back to a platform software decoder when the hardware entry cannot do
 *    it — this is the only "software" the app may ever use, because no Media3
 *    extension decoder is packaged.
 * 4. When nothing fits, block with a reason instead of failing at runtime.
 */
object DecoderPolicy {

    fun decide(request: DecoderRequest, capabilities: List<CodecCapability>): DecoderDecision {
        val mime = request.mimeType?.takeIf { it.isNotBlank() } ?: return DecoderDecision.Blocked
        val candidates = capabilities.filter { it.handles(mime) }
        if (candidates.isEmpty()) return DecoderDecision.Blocked

        val hardware = candidates.firstOrNull { it.isHardwareAccelerated && fits(it, request) }
        if (hardware != null) return DecoderDecision.Hardware(hardware.codecName)

        val software = candidates.firstOrNull {
            (it.isSoftwareOnly || !it.isHardwareAccelerated) && fits(it, request)
        }
        if (software != null) return DecoderDecision.Software(software.codecName)

        return DecoderDecision.Blocked
    }

    private fun fits(capability: CodecCapability, request: DecoderRequest): Boolean {
        if (request.tenBit && !capability.supportsTenBit) return false
        if (request.width > 0 && capability.maxWidth > 0 &&
            request.width > capability.maxWidth
        ) {
            return false
        }
        if (request.height > 0 && capability.maxHeight > 0 &&
            request.height > capability.maxHeight
        ) {
            return false
        }
        return true
    }

    /**
     * The next decoder worth trying after [failed]. Hardware falls back to
     * software; software has nowhere left to go. Returns null when the app must
     * stop instead of looping.
     */
    fun fallbackAfter(
        failed: DecoderDecision,
        request: DecoderRequest,
        capabilities: List<CodecCapability>,
    ): DecoderDecision? {
        if (failed !is DecoderDecision.Hardware) return null
        return softwareFallback(request, capabilities)
    }

    /**
     * The platform software decoder for [request], if this device has one.
     * Used when Media3 reports that the decoder it chose failed: the engine
     * retries with its next decoder, and this describes which one that is for
     * the diagnostics line, so no mode is ever invented in the UI.
     */
    fun softwareFallback(
        request: DecoderRequest,
        capabilities: List<CodecCapability>,
    ): DecoderDecision? {
        val mime = request.mimeType ?: return null
        return capabilities
            .filter { it.handles(mime) }
            .firstOrNull { (it.isSoftwareOnly || !it.isHardwareAccelerated) && fits(it, request) }
            ?.let { DecoderDecision.Software(it.codecName) }
    }

    /** Human label for the settings sheet. Never claims a mode the app cannot use. */
    fun describe(decision: DecoderDecision): String = when (decision) {
        is DecoderDecision.Hardware -> "Hardware · ${decision.codecName}"
        is DecoderDecision.Software -> "Software · ${decision.codecName}"
        DecoderDecision.Blocked -> "No decoder for this format"
    }
}
