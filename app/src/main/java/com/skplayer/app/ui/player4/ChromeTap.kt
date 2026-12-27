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
): Boolean {
    // Measure, do not assume: the band's own layout publishes its top edge, and the transport
    // row is a touch taller than the 46 dp visual constant (48 dp accessibility floor). Using
    // the constant here made the last 2 dp of the row fall into the seek row, so a play tap
    // seeked instead of pausing.
    val bandTop = if (state.seekRowTopPx > 0f) state.seekRowTopPx else h - navPx - seek - transport
    TapLog.d("resolve " + x + "," + y + " h=" + h + " w=" + w + " bandTop=" + bandTop)

    // ---- transport row ----
    if (y >= bandTop + seek) {
        val trioLeft = w / 2 - slot * 1.5f
        val pairLeft = w - edge - lockW * 2
        when {
            x < edge + lockW -> state.toggleLock()
            x in trioLeft..(trioLeft + slot) -> state.previousClip()
            x in (trioLeft + slot)..(trioLeft + slot * 2) -> state.togglePlay()
            x in (trioLeft + slot * 2)..(trioLeft + slot * 3) -> state.nextClip()
            seekButtonsVisible && x in pairLeft..(pairLeft + lockW) -> state.seekBy(-state.seekStepS)
            seekButtonsVisible && x > pairLeft + lockW -> state.seekBy(state.seekStepS)
            else -> Unit   // empty part of the row: swallow it, do not toggle the chrome
        }
        return true
    }

    // ---- seek row: a tap on the bar seeks to that fraction ----
    if (y >= bandTop) {
        val barLeft = seekInset + clockW
        val barRight = w - seekInset - clockW
        if (x in barLeft..barRight && state.durationMs > 0) {
            val fraction = ((x - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            state.seekTo((state.durationMs * fraction).toLong())
            return true
        }
        // tapping a timestamp flips the remaining-time display, like the reference
        if (x < barLeft || x > barRight) {
            state.toggleRemaining()
            return true
        }
        return false
    }

    // ---- toolbar: back, then actions anchored to the right ----
    if (y <= topPx) {
        val overflowLeft = w - overflowPx
        if (x < backPx) { onExit(); return true }
        if (x > overflowLeft) { state.openDrawer(null); return true }
        // Actions sit 48 dp apart, immediately left of the overflow. G4-05: the row ends where the
        // actions end, so a tap on the title strip must not fall through to the last action.
        val index = ((overflowLeft - x) / actionW).toInt()   // 0 = rightmost action
        val order = if (landscape)
            listOf(PlayerDialog.AudioTrack, PlayerDialog.SubtitleTrack, PlayerDialog.Decoder, PlayerDialog.Queue)
        else
            listOf(PlayerDialog.Decoder, PlayerDialog.Queue)
        if (index < 0 || index >= order.size) return true
        state.showDialog(order[index])
        return true
    }
    return false
}
