package com.skplayer.app.playback

/**
 * What one decoder on this device can do, in a form that is independent of the
 * Android framework so the selection policy can be tested with synthetic tables.
 *
 * [CodecProbe] turns the real `MediaCodecList` into this model; nothing else in
 * the app touches `MediaCodecInfo`. One entry covers **one MIME type** so that a
 * codec's HEVC limits are never confused with its H.264 limits (audit E04).
 */
data class CodecCapability(
    val codecName: String,
    val mimeType: String,
    val isHardwareAccelerated: Boolean,
    val isSoftwareOnly: Boolean,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    /** True when the codec advertises 10-bit / Main10 / VP9 profile 2 for this MIME. */
    val supportsTenBit: Boolean = false,
) {
    fun handles(mime: String): Boolean = mime.equals(this.mimeType, ignoreCase = true)
}

/** What the media needs from a decoder. */
data class DecoderRequest(
    val mimeType: String?,
    val width: Int = 0,
    val height: Int = 0,
    /** HEVC Main10 / VP9 profile 2 style content. */
    val tenBit: Boolean = false,
)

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
 * What the player is really doing, as opposed to what it could do (audit E05).
 *
 * [ACTIVE] is only ever produced from a decoder Media3 actually initialised
 * (`AnalyticsListener.onVideoDecoderInitialized`). [AVAILABLE] is a prediction
 * from the device capability table. The UI must not describe a prediction as the
 * decoder in use, and must say "unknown" when neither is known.
 */
enum class DecoderStateKind { ACTIVE, AVAILABLE, UNKNOWN }

data class DecoderStatus(
    val kind: DecoderStateKind,
    val codecName: String? = null,
    val isHardware: Boolean? = null,
    val mimeType: String? = null,
) {
    /** Short label for the details sheet. Never implies a mode the app can switch. */
    fun label(): String = when (kind) {
        DecoderStateKind.ACTIVE -> when (isHardware) {
            true -> "Active · Hardware · ${codecName.orEmpty()}"
            false -> "Active · Software · ${codecName.orEmpty()}"
            null -> "Active · ${codecName.orEmpty()}"
        }
        DecoderStateKind.AVAILABLE -> "Available · ${codecName.orEmpty()}"
        DecoderStateKind.UNKNOWN -> "Not reported yet"
    }
}

/** Turns a Media3 decoder name into a [DecoderStatus] without guessing. */
object DecoderStatusClassifier {

    private val PLATFORM_SOFTWARE_PREFIXES = listOf(
        "c2.android.",
        "OMX.google.",
        "OMX.ffmpeg.",
        "c2.ffmpeg.",
        "OMX.Exynos.sw",
        "OMX.qcom.video.decoder.avc.sw",
    )

    fun unknown(): DecoderStatus = DecoderStatus(DecoderStateKind.UNKNOWN)

    /**
     * Classifies a decoder Media3 reported as initialised.
     *
     * The device table wins when the name is known; otherwise the name convention
     * decides, and `null` is returned when even that is inconclusive rather than
     * inventing "hardware".
     */
    fun active(
        codecName: String,
        mimeType: String?,
        capabilities: List<CodecCapability> = emptyList(),
    ): DecoderStatus {
        val name = codecName.trim()
        if (name.isEmpty()) return unknown()
        val known = capabilities.firstOrNull { it.codecName.equals(name, ignoreCase = true) }
        val hardware = when {
            known != null -> known.isHardwareAccelerated && !known.isSoftwareOnly
            looksLikePlatformSoftware(name) -> false
            else -> null
        }
        return DecoderStatus(
            kind = DecoderStateKind.ACTIVE,
            codecName = name,
            isHardware = hardware,
            mimeType = mimeType ?: known?.mimeType,
        )
    }

    /** A prediction from the capability table, clearly labelled as such. */
    fun available(decision: DecoderDecision, mimeType: String?): DecoderStatus? =
        decision.codecName?.let { name ->
            DecoderStatus(
                kind = DecoderStateKind.AVAILABLE,
                codecName = name,
                isHardware = decision is DecoderDecision.Hardware,
                mimeType = mimeType,
            )
        }

    fun looksLikePlatformSoftware(codecName: String): Boolean =
        PLATFORM_SOFTWARE_PREFIXES.any { codecName.startsWith(it, ignoreCase = true) }
}

/**
 * Hardware-first decoder selection with explicit, evidence-based fallback.
 *
 * Rules (all unit tested):
 * 1. Never invent a mode: a decision names a codec from the capability table.
 * 2. Prefer hardware, but only when it advertises the resolution (and 10-bit when
 *    the content needs it).
 * 3. Fall back to a platform software decoder when hardware cannot do it — the
 *    only "software" the app may ever use, because no Media3 extension decoder is
 *    packaged.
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
     * The decoder names in the order a `MediaCodecSelector` would try them:
     * hardware first, then platform software, deduplicated.
     *
     * This is the *mechanism* a real software-preferred retry would need
     * (`DefaultRenderersFactory.setMediaCodecSelector` with a list in this order,
     * e.g. `MediaCodecSelector.PREFER_SOFTWARE`). The shipped retry does **not**
     * claim to apply it — it re-prepares and lets Media3 re-run decoder selection
     * (see `PlaybackRetry`). Keeping the order here makes the wiring a small,
     * verifiable change rather than a guess, and keeps the two states apart.
     */
    fun selectionOrder(
        request: DecoderRequest,
        capabilities: List<CodecCapability>,
        softwareFirst: Boolean = false,
    ): List<String> {
        val mime = request.mimeType?.takeIf { it.isNotBlank() } ?: return emptyList()
        val fitting = capabilities.filter { it.handles(mime) && fits(it, request) }
        val hardware = fitting.filter { it.isHardwareAccelerated && !it.isSoftwareOnly }
        val software = fitting.filterNot { it.isHardwareAccelerated && !it.isSoftwareOnly }
        val ordered = if (softwareFirst) software + hardware else hardware + software
        return ordered.map { it.codecName }.distinct()
    }

    /**
     * The next decoder worth trying after [failed]: hardware falls back to
     * software; software has nowhere left to go.
     */
    fun fallbackAfter(
        failed: DecoderDecision,
        request: DecoderRequest,
        capabilities: List<CodecCapability>,
    ): DecoderDecision? {
        if (failed !is DecoderDecision.Hardware) return null
        return softwareFallback(request, capabilities)
    }

    /** The platform software decoder for [request], if this device has one. */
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

    /** Human label for a *prediction*. Never claims a mode the app cannot switch to. */
    fun describe(decision: DecoderDecision): String = when (decision) {
        is DecoderDecision.Hardware -> "Hardware · ${decision.codecName}"
        is DecoderDecision.Software -> "Software · ${decision.codecName}"
        DecoderDecision.Blocked -> "No decoder for this format"
    }
}
