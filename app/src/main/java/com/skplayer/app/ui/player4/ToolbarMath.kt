package com.skplayer.app.ui.player4

/**
 * Toolbar arithmetic, kept out of the composable so it can be unit tested.
 *
 * The reference puts its last action at 1815 px and a 40 dp overflow at 1815-1920, which is
 * below the 44 dp accessibility floor. Two ways out exist: overlap a 48 dp hit box over the
 * audio action (which then only has 40 dp of usable width), or widen the overflow to 48 dp and
 * move the four actions 8 dp left. The audit took the second: every target is 48 dp, nothing
 * overlaps, and the only cost is an 8 dp shift of the action cluster (recorded as D-2').
 */
data class ToolbarLayout(
    val actionWidthPx: Float,
    val overflowHitWidthPx: Float,
    val overflowVisualWidthPx: Float,
    val actionsStartPx: Float,
    val overflowHitStartPx: Float,
    val overflowVisualStartPx: Float,
)

fun toolbarLayout(widthPx: Float, backPx: Float, dpPx: Float, actions: Int = 4): ToolbarLayout {
    require(actions >= 0) { "actions must be >= 0" }
    val actionPx = 48f * dpPx
    val overflowHit = 48f * dpPx
    val overflowVisual = 48f * dpPx   // 48 dp target and 48 dp visual box, no overlap
    val visualStart = widthPx - overflowVisual
    val hitStart = widthPx - overflowHit
    val actionsStart = visualStart - actions * actionPx
    // never let the title column go negative on a very narrow window
    val safeStart = if (actionsStart < backPx) backPx else actionsStart
    return ToolbarLayout(actionPx, overflowHit, overflowVisual, safeStart, hitStart, visualStart)
}
