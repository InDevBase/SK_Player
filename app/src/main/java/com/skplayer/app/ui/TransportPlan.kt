package com.skplayer.app.ui

/**
 * One interactive slot of the bottom transport deck.
 *
 * R09: the deck is laid out from the width actually available to the row (not
 * from the screen configuration), so split-screen, desktop windowing and
 * landscape/portrait changes all produce a deck that fits without clipping.
 */
enum class TransportSlot {
    LOCK,
    PREV,
    REWIND,
    PLAY,
    FORWARD,
    NEXT,
    PIP,
    ASPECT,
    MORE,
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
}

object TransportLayout {

    /** Every interactive slot is at least this large. */
    const val MIN_TARGET_DP = 48

    /** Horizontal page padding on each side of the deck. */
    const val PAGE_PADDING_DP = 6

    const val SMALLEST_SCREEN_DP = 320

    /** The play button is larger than the rest, and never smaller than 48dp. */
    const val PLAY_SIZE_DP = 56

    /** Space left for the row after the deck's own horizontal padding. */
    fun availableForScreen(screenWidthDp: Int): Int =
        (screenWidthDp - 2 * PAGE_PADDING_DP).coerceAtLeast(1)

    /**
     * Three tiers, chosen by the width the row really has:
     *
     * - `>= 456dp`: full row (lock, queue neighbours, +/-10s, play, PiP, aspect)
     * - `>= 264dp`: primary row, secondary controls in the overflow
     * - `< 264dp`:  extreme split-screen fallback (play + overflow only)
     */
    fun plan(
        availableWidthDp: Int,
        hasPrev: Boolean,
        hasNext: Boolean,
    ): TransportPlan = when {
        availableWidthDp >= 456 -> TransportPlan(
            slots = buildList {
                add(TransportSlot.LOCK)
                if (hasPrev) add(TransportSlot.PREV)
                add(TransportSlot.REWIND)
                add(TransportSlot.PLAY)
                add(TransportSlot.FORWARD)
                if (hasNext) add(TransportSlot.NEXT)
                add(TransportSlot.PIP)
                add(TransportSlot.ASPECT)
            },
            playSizeDp = PLAY_SIZE_DP,
            targetDp = MIN_TARGET_DP,
            gapDp = 6,
        )

        availableWidthDp >= 264 -> TransportPlan(
            slots = listOf(
                TransportSlot.LOCK,
                TransportSlot.REWIND,
                TransportSlot.PLAY,
                TransportSlot.FORWARD,
                TransportSlot.MORE,
            ),
            playSizeDp = PLAY_SIZE_DP,
            targetDp = MIN_TARGET_DP,
            gapDp = 4,
        )

        else -> TransportPlan(
            slots = listOf(
                TransportSlot.PLAY,
                TransportSlot.MORE,
            ),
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
}
