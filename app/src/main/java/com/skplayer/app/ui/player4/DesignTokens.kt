package com.skplayer.app.ui.player4

import androidx.compose.ui.graphics.Color

/**
 * One place for every translucent surface in the player.
 *
 * Before this file the same scrims and panel alphas were written as literals in PlayerScreen
 * and Dialogs, so a tweak in one place drifted from the others. The band scrims are the alphas
 * measured on the reference (20 % / 14 % / 38 %); the panel alphas are SK's own.
 */
object Tokens {
    // band gradients, measured on the reference
    val ScrimTop = Color(0x33000000)      // 20 %
    val ScrimMid = Color(0x24000000)      // 14 %
    val ScrimBottom = Color(0x61000000)   // 38 %

    // panels
    const val DrawerPanel = 0.98f
    const val DrawerScrim = 0.35f
    const val DialogScrim = 0.45f
    const val HudSurface = 0.82f
    const val HudCard = 0.90f
    const val RippleDisc = 0.55f
    const val UnlockChip = 0.78f
    const val Toast = 0.94f

    // type steps used by the selection dialogs
    const val DialogRowLabelSp = 14f
    const val DialogTitleSp = 18f
}
