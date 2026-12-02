package com.skplayer.app.ui

/**
 * One interactive slot of the bottom transport deck.
 *
 * Device feedback (P2): the deck follows the MX-familiar arrangement — previous,
 * rewind, one prominent play/pause, forward, next. Lock and aspect/display moved
 * to side rails, so they are no longer transport slots.
 */
enum class TransportSlot {
    PREV,
    REWIND,
    PLAY,
    FORWARD,
    NEXT,
    MORE,
}

/** Side-rail controls: lock on the left, display controls on the right. */
enum class RailSlot {
    LOCK,
    ASPECT,
    ORIENTATION,
    FULLSCREEN,
}

data class TransportPlan(
    val slots: List<TransportSlot>,
    val playSizeDp: Int,
    val targetDp: Int,
    val gapDp: Int,
) {
    /** Sum of the rendered button widths. */
    val contentWidthDp: Int
        get() = slots.sumOf { if (it == TransportSlot.PLAY) playSizeDp else targetDp } +
            (slots.size - 1).coerceAtLeast(0) * gapDp

    /** True when the row fits the space actually available to it. */
    fun fits(availableWidthDp: Int): Boolean = contentWidthDp <= availableWidthDp

    /** Every rendered control is at least the 48dp touch target (BUG08). */
    val allTargetsLargeEnough: Boolean
        get() = playSizeDp >= TransportLayout.MIN_TARGET_DP &&
            targetDp >= TransportLayout.MIN_TARGET_DP

    /** BUG01: at most one play/pause slot can ever be present. */
    val playSlotCount: Int get() = slots.count { it == TransportSlot.PLAY }

    /** The MX-familiar order is part of the contract. */
    val transportOrderCorrect: Boolean
        get() = if (slots.contains(TransportSlot.MORE)) {
            slots == listOf(TransportSlot.PLAY, TransportSlot.MORE)
        } else {
            slots == listOf(
                TransportSlot.PREV,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.NEXT,
            )
        }
}

/**
 * The whole player chrome for one window size: the bottom deck plus the two
 * side rails.
 */
data class ChromePlan(
    val transport: TransportPlan,
    val leftRail: List<RailSlot>,
    val rightRail: List<RailSlot>,
) {
    val railsVisible: Boolean get() = leftRail.isNotEmpty() || rightRail.isNotEmpty()
}

object TransportLayout {

    /** Every interactive slot is at least this large. */
    const val MIN_TARGET_DP = 48

    /** Comfortable size on a phone in landscape. */
    const val LARGE_TARGET_DP = 52

    /** Horizontal page padding on each side of the deck. */
    const val PAGE_PADDING_DP = 6

    const val SMALLEST_SCREEN_DP = 320

    /** The play button is larger than the rest, and never smaller than 48dp. */
    const val PLAY_SIZE_DP = 56
    const val LARGE_PLAY_SIZE_DP = 64

    /** A rail needs this much height for three stacked 48dp controls. */
    const val RAIL_MIN_HEIGHT_DP = 220

    /** Space left for the row after the deck's own horizontal padding. */
    fun availableForScreen(screenWidthDp: Int): Int =
        (screenWidthDp - 2 * PAGE_PADDING_DP).coerceAtLeast(1)

    /**
     * Three tiers, chosen by the width the row really has:
     *
     * - `>= 456dp`: large controls (52/64dp, 10dp gaps)
     * - `>= 264dp`: phone controls (48/56dp, 4dp gaps) — fits exactly at 264
     * - `< 264dp`: extreme split-screen fallback (play + overflow only)
     */
    fun plan(
        availableWidthDp: Int,
        hasPrev: Boolean,
        hasNext: Boolean,
    ): TransportPlan = when {
        availableWidthDp >= 456 -> TransportPlan(
            slots = listOf(
                TransportSlot.PREV,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.NEXT,
            ),
            playSizeDp = LARGE_PLAY_SIZE_DP,
            targetDp = LARGE_TARGET_DP,
            gapDp = 10,
        )

        availableWidthDp >= 264 -> TransportPlan(
            slots = listOf(
                TransportSlot.PREV,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.NEXT,
            ),
            playSizeDp = PLAY_SIZE_DP,
            targetDp = MIN_TARGET_DP,
            gapDp = 4,
        )

        else -> TransportPlan(
            slots = listOf(TransportSlot.PLAY, TransportSlot.MORE),
            playSizeDp = PLAY_SIZE_DP,
            targetDp = MIN_TARGET_DP,
            gapDp = 4,
        )
    }

    /** Convenience for callers that only know the screen width. */
    fun planForScreen(
        screenWidthDp: Int,
        hasPrev: Boolean,
        hasNext: Boolean,
    ): TransportPlan = plan(availableForScreen(screenWidthDp), hasPrev, hasNext)

    /**
     * Full chrome for a window: bottom deck plus side rails. The rails need
     * vertical room; on a very short window they are dropped and every rail
     * action stays reachable from the More menu.
     */
    fun planChrome(
        availableWidthDp: Int,
        availableHeightDp: Int,
        hasPrev: Boolean,
        hasNext: Boolean,
    ): ChromePlan {
        val railsFit = availableHeightDp >= RAIL_MIN_HEIGHT_DP && availableWidthDp >= 240
        return ChromePlan(
            transport = plan(availableWidthDp, hasPrev, hasNext),
            leftRail = if (railsFit) listOf(RailSlot.LOCK) else emptyList(),
            rightRail = if (railsFit) {
                listOf(RailSlot.ASPECT, RailSlot.ORIENTATION, RailSlot.FULLSCREEN)
            } else {
                emptyList()
            },
        )
    }
}
