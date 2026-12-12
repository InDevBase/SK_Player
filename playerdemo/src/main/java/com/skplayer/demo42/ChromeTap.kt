package com.skplayer.demo42


/**
 * Resolves a tap that landed inside the chrome to the control under the finger.
 *
 * On this platform a native child view (the video surface) draws above the Compose canvas,
 * so a button's own pointer input is not reliably reached. One resolver over the whole
 * surface is deterministic, keeps a single gesture vocabulary, and uses exactly the same
 * measured rectangles the bands are laid out with.
 *
 * Returns true when the tap was inside the chrome and has been handled.
 */
fun chromeTap(
    state: PlayerState,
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
    topPx: Float,
    overflowPx: Float,
    backPx: Float,
    navPx: Float,
    onExit: () -> Unit,
): Boolean {
    val bandTop = h - navPx - seek - transport

    // transport row
    if (y >= bandTop + seek) {
        val trioLeft = w / 2 - slot * 1.5f
        val pairLeft = w - edge - lockW * 2
        when {
            x < edge + lockW -> state.toggleLock()
            x in trioLeft..(trioLeft + slot) -> state.seekTo(0)
            x in (trioLeft + slot)..(trioLeft + slot * 2) -> state.togglePlay()
            x in (trioLeft + slot * 2)..(trioLeft + slot * 3) -> state.seekTo(state.durationMs)
            x in pairLeft..(pairLeft + lockW) -> state.seekBy(-state.seekStepS)
            x > pairLeft + lockW -> state.seekBy(state.seekStepS)
            else -> return false
        }
        return true
    }

    // seek row: a tap anywhere on the bar seeks to that fraction
    if (y >= bandTop) {
        val barLeft = clockW
        val barRight = w - barLeft
        if (x in barLeft..barRight && state.durationMs > 0) {
            val fraction = ((x - barLeft) / (barRight - barLeft)).coerceIn(0f, 1f)
            state.seekTo((state.durationMs * fraction).toLong())
            return true
        }
        return false
    }

    // toolbar
    if (y <= topPx) {
        when {
            x < backPx -> onExit()
            x > w - overflowPx -> state.openDrawer(null)
            else -> state.showDialog(PlayerDialog.Queue)
        }
        return true
    }
    return false
}
