package com.skplayer.app.ui.player4

/** Where the primary playback transport controls (`Prev · -10s · Play/Pause · +10s · Next`) sit. */
enum class PlaybackControlsPosition(val id: String, val label: String) {
    BOTTOM("bottom", "Bottom"),
    CENTER("center", "Center"),
    ;

    companion object {
        fun fromId(raw: String?): PlaybackControlsPosition =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: BOTTOM
    }
}

/**
 * Truthful decoder selection modes exposed in the simplified Decoder dialog.
 *
 * Media3 always retains its platform fallback when a requested hardware codec cannot initialize a
 * specific stream; [HARDWARE] never claims unsupported hardware-only decoding of arbitrary formats.
 */
enum class DecoderMode(val id: String, val label: String, val shortLabel: String, val summary: String) {
    AUTO(
        id = "auto",
        label = "Auto (Hardware First)",
        shortLabel = "Auto",
        summary = "Recommended · hardware with automatic fallback",
    ),
    HARDWARE(
        id = "hardware",
        label = "Hardware",
        shortLabel = "Hardware",
        summary = "Prefer hardware decoder · falls back if unsupported",
    ),
    SOFTWARE(
        id = "software",
        label = "Software",
        shortLabel = "Software",
        summary = "Prefer software decoder for compatibility",
    ),
    ;

    val preferSoftware: Boolean get() = this == SOFTWARE

    companion object {
        fun fromId(raw: String?, fallbackPreferSoftware: Boolean = false): DecoderMode {
            val match = entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
            if (match != null) return match
            return if (fallbackPreferSoftware) SOFTWARE else AUTO
        }
    }
}

/**
 * User-customizable player control layout & button visibility (Settings → Player Customization).
 *
 * Safety invariants:
 * - Essential controls (Back, Play/Pause, Seek Bar, Lock/Unlock, Audio, Subtitles, Playlist,
 *   Settings) are ALWAYS reachable and can never be hidden or trap the user.
 * - Optional controls automatically collapse spacing when hidden while keeping Play/Pause centered.
 */
data class PlayerCustomization(
    val controlsPosition: PlaybackControlsPosition = PlaybackControlsPosition.BOTTOM,
    val showRotate: Boolean = true,
    val showFit: Boolean = true,
    val showPip: Boolean = true,
    val showSpeed: Boolean = true,
    val showPrevNext: Boolean = true,
    val showSeekButtons: Boolean = true,
    val showStatusIndicators: Boolean = true,
) {
    /** Bottom-left cluster always starts with Lock (never traps user), plus optional Speed. */
    fun bottomLeftActions(): List<ChromeActionId> = buildList {
        add(ChromeActionId.LOCK)
        if (showSpeed) add(ChromeActionId.SPEED)
    }

    /** Bottom-right cluster collapses cleanly as Rotate / Fit / PiP are toggled. */
    fun bottomRightActions(pipSupported: Boolean): List<ChromeActionId> = buildList {
        if (showRotate) add(ChromeActionId.ROTATE)
        if (showFit) add(ChromeActionId.FIT_FILL)
        if (showPip && pipSupported) add(ChromeActionId.PIP)
    }

    /**
     * Primary transport cluster (Play/Pause is ALWAYS present and centered).
     * When [hasQueue] is false, Prev/Next may still be shown muted or omitted cleanly; in
     * landscape approved arrangement they appear when [showPrevNext] is enabled (and dimmed
     * when the queue has 1 item) so spacing stays symmetrical around centered Play/Pause.
     */
    fun transportActions(includePrevNext: Boolean = showPrevNext): List<ChromeActionId> = buildList {
        if (includePrevNext) add(ChromeActionId.PREV)
        if (showSeekButtons) add(ChromeActionId.REWIND)
        add(ChromeActionId.PLAY_PAUSE)
        if (showSeekButtons) add(ChromeActionId.FORWARD)
        if (includePrevNext) add(ChromeActionId.NEXT)
    }

    /** Compact diagnostic string for automated QA & logs. */
    fun summaryCode(): String = buildString {
        append("pos=").append(controlsPosition.id)
        append(",rot=").append(if (showRotate) 1 else 0)
        append(",fit=").append(if (showFit) 1 else 0)
        append(",pip=").append(if (showPip) 1 else 0)
        append(",spd=").append(if (showSpeed) 1 else 0)
        append(",pn=").append(if (showPrevNext) 1 else 0)
        append(",sk=").append(if (showSeekButtons) 1 else 0)
        append(",st=").append(if (showStatusIndicators) 1 else 0)
    }

    companion object {
        val DEFAULT = PlayerCustomization()
    }
}
