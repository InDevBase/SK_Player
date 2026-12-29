@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4


/**
 * Resolves a tap that landed inside the chrome to the control under the finger.
 *
 * On this platform a native child view (the video surface) draws above the Compose canvas,
 * so a button's own pointer input is not reliably reached. One resolver over the whole
 * surface is deterministic, keeps a single gesture vocabulary, and uses exactly the same
 * measured rectangles the bands are laid out with.
 *
 * Geometry (1920 x 1080 landscape): seek row 702-833 with 21 px side insets and 120 px
 * timestamp boxes, so the bar runs 141-1779; transport 833-954 with lock 24-173,
 * prev/play/next 102.5 dp each centred on the screen, and - when they are enabled - the
 * seek pair 1597-1895. Toolbar 0,63-1920,189: back 0-147, then four 48 dp actions ending
 * at 1815, then the 40 dp overflow.
 *
 * Returns true when the tap was inside the chrome and has been handled.
 */
/** Single source of truth for TopBand action buttons, shared by rendering and touch hit-testing. */
enum class TopBarAction(val label: String) {
    QUEUE("Playlist"),
    DECODER("Decoder"),
    SUBTITLE("Subtitle"),
    AUDIO("Audio track"),
    FIT_FILL("Display mode"),
    ROTATE("Rotate screen"),
}

object TopBarPolicy {
    fun actionsFor(landscape: Boolean): List<TopBarAction> = if (landscape) {
        listOf(
            TopBarAction.QUEUE,
            TopBarAction.DECODER,
            TopBarAction.SUBTITLE,
            TopBarAction.AUDIO,
            TopBarAction.FIT_FILL,
            TopBarAction.ROTATE,
        )
    } else {
        listOf(
            TopBarAction.FIT_FILL,
            TopBarAction.ROTATE,
        )
    }
}

/**
 * Pure geometry for the 6-slot bottom transport row (`lock | prev | play | next | -step | +step`).
 *
 * Shared by both [TransportRow] (rendering) and [chromeTap] (touch hit-testing) so drawn controls
 * and touch targets can never disagree — including on narrow portrait widths (~360 dp) where the
 * outer lock and seek buttons compact slightly to stay inside [width] without clipping or overlap.
 */
data class TransportRowGeometry(
    val slotW: Float,
    val lockBtnW: Float,
    val seekBtnW: Float,
    val leftGap: Float,
    val rightGap: Float,
    val lockEnd: Float,
    val prevStart: Float,
    val prevEnd: Float,
    val playStart: Float,
    val playEnd: Float,
    val nextStart: Float,
    val nextEnd: Float,
    val rewStart: Float,
    val rewEnd: Float,
    val fwdStart: Float,
    val fwdEnd: Float,
)

object TransportLayout {
    fun compute(
        width: Float,
        slot: Float,
        lockW: Float,
        edge: Float,
        showSeekPair: Boolean,
        minTouchW: Float = lockW * (48f / 54f),
    ): TransportRowGeometry {
        val trio = slot * 3f
        val pair = lockW * 2f
        val rawRightGap = (width - edge - pair) - (width / 2f + trio / 2f)
        val compact = showSeekPair && rawRightGap < 0f
        // On narrow portrait widths (320-360 dp), compact all 6 slots together toward 48 dp
        // (scale-invariant via minTouchW) so every button keeps a >= 48 dp touch target width
        // with zero clipping or overlap.
        val available = (width - edge * 2f).coerceAtLeast(0f)
        val effSlot: Float
        val lockBtnW: Float
        val seekBtnW: Float
        if (compact) {
            val equalShare = available / 6f
            val targetBtn = equalShare.coerceIn(minTouchW.coerceAtMost(equalShare), lockW)
            effSlot = targetBtn.coerceAtMost(slot)
            lockBtnW = targetBtn
            seekBtnW = targetBtn
        } else {
            effSlot = slot
            lockBtnW = lockW
            seekBtnW = lockW
        }
        val effTrio = effSlot * 3f
        val used = edge * 2f + lockBtnW + effTrio + if (showSeekPair) seekBtnW * 2f else 0f
        val remaining = (width - used).coerceAtLeast(0f)
        val leftGap = if (compact) {
            remaining / 2f
        } else {
            ((width / 2f - effTrio / 2f) - edge - lockBtnW).coerceAtLeast(0f)
        }
        val rightGap = if (compact) {
            remaining - leftGap
        } else {
            rawRightGap.coerceAtLeast(0f)
        }

        val lockEnd = edge + lockBtnW
        val prevStart = lockEnd + leftGap
        val prevEnd = prevStart + effSlot
        val playStart = prevEnd
        val playEnd = playStart + effSlot
        val nextStart = playEnd
        val nextEnd = nextStart + effSlot
        val rewStart = nextEnd + rightGap
        val rewEnd = rewStart + seekBtnW
        val fwdStart = rewEnd
        val fwdEnd = fwdStart + seekBtnW

        return TransportRowGeometry(
            slotW = effSlot,
            lockBtnW = lockBtnW,
            seekBtnW = seekBtnW,
            leftGap = leftGap,
            rightGap = rightGap,
            lockEnd = lockEnd,
            prevStart = prevStart,
            prevEnd = prevEnd,
            playStart = playStart,
            playEnd = playEnd,
            nextStart = nextStart,
            nextEnd = nextEnd,
            rewStart = rewStart,
            rewEnd = rewEnd,
            fwdStart = fwdStart,
            fwdEnd = fwdEnd,
        )
    }
}

fun chromeTap(
    state: Player4State,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    seek: Float,
    transport: Float,
    slot: Float,
    lockW: Float,
    edge: Float,
    clockW: Float,
    seekInset: Float,
    actionW: Float,
    overflowPx: Float,
    backPx: Float,
    topPx: Float,
    navPx: Float,
    seekButtonsVisible: Boolean,
    landscape: Boolean,
    onExit: () -> Unit,
    leftInsetPx: Float = 0f,
    rightInsetPx: Float = 0f,
): Boolean {
    val contentW = (w - leftInsetPx - rightInsetPx).coerceAtLeast(1f)
    val localX = x - leftInsetPx
    // Measure, do not assume: the band's own layout publishes its top edge, and the transport
    // row is a touch taller than the 46 dp visual constant (48 dp accessibility floor). Using
    // the constant here made the last 2 dp of the row fall into the seek row, so a play tap
    // seeked instead of pausing.
    val bandTop = if (state.seekRowTopPx > 0f) state.seekRowTopPx else h - navPx - seek - transport
    TapLog.d("resolve " + x + "," + y + " h=" + h + " w=" + w + " bandTop=" + bandTop)

    // ---- transport row ----
    if (y >= bandTop + seek) {
        val g = TransportLayout.compute(
            width = contentW,
            slot = slot,
            lockW = lockW,
            edge = edge,
            showSeekPair = seekButtonsVisible,
        )
        when {
            localX < g.lockEnd -> state.toggleLock()
            localX in g.prevStart..g.prevEnd -> state.previousClip()
            localX in g.playStart..g.playEnd -> state.togglePlay()
            localX in g.nextStart..g.nextEnd -> state.nextClip()
            seekButtonsVisible && localX in g.rewStart..g.rewEnd -> state.seekBy(-state.seekStepS)
            seekButtonsVisible && localX >= g.fwdStart -> state.seekBy(state.seekStepS)
            else -> Unit   // empty part of the row: swallow it, do not toggle the chrome
        }
        return true
    }

    // ---- seek row: a tap on the bar seeks to that fraction ----
    if (y >= bandTop) {
        val barLeft = seekInset + clockW
        val barRight = contentW - seekInset - clockW
        if (localX in barLeft..barRight && state.durationMs > 0) {
            val fraction = ((localX - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            state.seekTo((state.durationMs * fraction).toLong())
            return true
        }
        // tapping a timestamp flips the remaining-time display, like the reference
        if (localX < barLeft || localX > barRight) {
            state.toggleRemaining()
            return true
        }
        return false
    }

    // ---- toolbar: back, then actions anchored to the right ----
    if (y <= topPx) {
        val overflowLeft = contentW - overflowPx
        if (localX < backPx) { onExit(); return true }
        if (localX > overflowLeft) { state.openDrawer(null); return true }
        // Actions sit 48 dp apart, immediately left of the overflow, matching TopBarPolicy order.
        val actions = TopBarPolicy.actionsFor(landscape)
        val idxFromRight = ((overflowLeft - localX) / actionW).toInt()
        val actionIndex = actions.lastIndex - idxFromRight
        val action = actions.getOrNull(actionIndex) ?: return true
        when (action) {
            TopBarAction.QUEUE -> state.showDialog(PlayerDialog.Queue)
            TopBarAction.DECODER -> state.showDialog(PlayerDialog.Decoder)
            TopBarAction.SUBTITLE -> state.showDialog(PlayerDialog.SubtitleTrack)
            TopBarAction.AUDIO -> state.showDialog(PlayerDialog.AudioTrack)
            TopBarAction.FIT_FILL -> state.cycleFitFillZoom()
            TopBarAction.ROTATE -> state.toggleManualOrientation(landscape)
        }
        return true
    }
    return false
}
