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
    /**
     * Optional manual Rotate button: defaults OFF so landscape bottom controls stay symmetrically
     * balanced (`Lock · Speed` on the left, centered transport, `Fit · PiP` on the right) while
     * remaining 1-tap toggleable in Settings → Player Customization (`P2-UI-01`).
     */
    val showRotate: Boolean = false,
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

/**
 * Pure, deterministic layout constraints solver for the shared player chrome (`P1-01`).
 *
 * Computes layout decisions from **actual usable width in dp** (measured inside `BoxWithConstraints`
 * AFTER display cutouts, system insets, outer edge margins, and dock inner horizontal padding) —
 * never from raw screen width and never by shrinking touch targets below 48 dp.
 */
data class BottomControlsLayoutPlan(
    val singleRow: Boolean,
    val transportGapDp: Float,
    val clusterGapDp: Float,
    val playSizeDp: Float,
    val speedButtonMinWidthDp: Float,
    val leftClusterWidthDp: Float,
    val transportWidthDp: Float,
    val rightClusterWidthDp: Float,
)

object PlayerChromeLayoutPolicy {
    const val MIN_TOUCH_DP = 48f
    const val PLAY_SIZE_STANDARD_DP = 56f
    const val PLAY_SIZE_COMPACT_DP = 52f
    const val MIN_CLUSTER_SEPARATION_DP = 12f
    const val MIN_TITLE_SPACE_SINGLE_ROW_TOP_DP = 156f

    /**
     * Width reserved for the Speed button so text like `"1.25×"` remains unclipped under
     * increased accessibility font scales (`1.0x..2.0x`) without shrinking icons.
     */
    fun speedButtonMinWidthDp(fontScale: Float): Float {
        val scale = fontScale.coerceIn(1f, 2f)
        return maxOf(MIN_TOUCH_DP, 48f * (0.75f + 0.35f * scale))
    }

    /**
     * Decides whether the Top Bar fits cleanly on a single horizontal row without clipping
     * the title, status chips, or 4 right-side 48 dp action buttons.
     */
    fun useSingleRowTopBar(
        usableWidthDp: Float,
        showStatusIndicators: Boolean,
        fontScale: Float = 1f,
    ): Boolean {
        val safeFontScale = fontScale.coerceIn(1f, 2f)
        // Back (48) + 4 right actions (4 * 48 = 192) + horizontal gaps (16) = 256 dp fixed buttons.
        val fixedButtonsDp = MIN_TOUCH_DP * 5f + 16f
        val neededTitleDp = MIN_TITLE_SPACE_SINGLE_ROW_TOP_DP *
            (if (showStatusIndicators) 1.15f else 1f) *
            (if (safeFontScale > 1.25f) 1.20f else 1f)
        return usableWidthDp >= fixedButtonsDp + neededTitleDp
    }

    /**
     * Solves single-row (dead-center Play/Pause) vs two-row (dedicated centered transport row
     * above Left/Right utility row) bottom controls layout for ANY [usableWidthDp],
     * [PlayerCustomization] combination, [pipSupported], and [fontScale].
     *
     * Mathematical non-overlap guarantee:
     * In a centered single-row `Box`, Left occupies `[0, leftW]`, Right occupies
     * `[usableW - rightW, usableW]`, and Transport centered at `usableW / 2` occupies
     * `[usableW/2 - transportW/2, usableW/2 + transportW/2]`.
     * Zero overlap with >= [MIN_CLUSTER_SEPARATION_DP] clearance holds iff:
     *   `usableW >= transportW + 2 * max(leftW, rightW) + 2 * MIN_CLUSTER_SEPARATION_DP`.
     */
    fun solveBottomControls(
        usableWidthDp: Float,
        customization: PlayerCustomization,
        pipSupported: Boolean,
        fontScale: Float = 1f,
    ): BottomControlsLayoutPlan {
        val speedW = speedButtonMinWidthDp(fontScale)
        val leftCount = 1 + if (customization.showSpeed) 1 else 0
        val rightCount = (if (customization.showRotate) 1 else 0) +
            (if (customization.showFit) 1 else 0) +
            (if (customization.showPip && pipSupported) 1 else 0)
        val secondaryTransportCount = (if (customization.showPrevNext) 2 else 0) +
            (if (customization.showSeekButtons) 2 else 0)

        fun buildPlan(
            playSize: Float,
            transportGap: Float,
            clusterGap: Float,
        ): BottomControlsLayoutPlan {
            val leftW = MIN_TOUCH_DP + if (customization.showSpeed) (clusterGap + speedW) else 0f
            val rightW = if (rightCount == 0) 0f
            else rightCount * MIN_TOUCH_DP + (rightCount - 1) * clusterGap
            val transportW = if (customization.controlsPosition == PlaybackControlsPosition.BOTTOM) {
                playSize + secondaryTransportCount * MIN_TOUCH_DP +
                    secondaryTransportCount * transportGap
            } else {
                0f
            }
            val fitsSingleRow = if (customization.controlsPosition == PlaybackControlsPosition.CENTER) {
                leftW + rightW + MIN_CLUSTER_SEPARATION_DP <= usableWidthDp
            } else {
                val maxSide = maxOf(leftW, rightW)
                val required = transportW + 2f * maxSide + 2f * MIN_CLUSTER_SEPARATION_DP
                usableWidthDp >= required
            }
            return BottomControlsLayoutPlan(
                singleRow = fitsSingleRow,
                transportGapDp = transportGap,
                clusterGapDp = clusterGap,
                playSizeDp = playSize,
                speedButtonMinWidthDp = speedW,
                leftClusterWidthDp = leftW,
                transportWidthDp = transportW,
                rightClusterWidthDp = rightW,
            )
        }

        // First try full-spacious single-row spacing (56 dp hero, 6 dp transport gap, 4 dp cluster gap).
        val spacious = buildPlan(PLAY_SIZE_STANDARD_DP, transportGap = 6f, clusterGap = 4f)
        if (spacious.singleRow) return spacious

        // Next try tighter inter-button gaps while keeping full 48 dp touch targets & 52 dp hero.
        val tight = buildPlan(PLAY_SIZE_COMPACT_DP, transportGap = 2f, clusterGap = 0f)
        if (tight.singleRow) return tight

        // Otherwise switch cleanly to the two-row layout so Play/Pause stays dead-center with zero
        // overlap or clipping and full 48 dp touch targets on every button.
        val twoRowGap = if (usableWidthDp < 340f) 2f else 6f
        val twoRowPlay = if (usableWidthDp < 340f) PLAY_SIZE_COMPACT_DP else PLAY_SIZE_STANDARD_DP
        return buildPlan(twoRowPlay, transportGap = twoRowGap, clusterGap = 4f).copy(singleRow = false)
    }
}
