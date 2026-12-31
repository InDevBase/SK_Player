package com.skplayer.app.ui.player4

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Playback geometry, taken from the MX Player 3.7.1 view hierarchy captured in
 * `research/4.2-evidence/arch/` (1 dp = 2.625 px at 420 dpi).
 *
 * Portrait reference: 1080 x 1920 px = 411.4 x 731.4 dp.
 *   toolbar 0,63-1080,210 (56 dp) · progress row 0,1542-1080,1673 (50 dp)
 *   transport 0,1673-1080,1794 (46 dp)
 *   lock 24-173 · prev 316-465 · playpause 465-614 · next 614-763
 *   seek- 758-907 (overlaps next by 5 px) · seek+ 907-1056
 *   posText 21-141 · progressBar 141-939 · durationText 939-1059
 *
 * Landscape reference: 1920 x 1080 px = 731.4 x 411.4 dp.
 *   toolbar 0,63-1920,189 (48 dp) with playlist/decoder/subtitle/audio items
 *   progress row 0,702-1920,833 · transport 0,833-1920,954
 *   prev/play/next are 269 px = 102.5 dp wide there, the lock and seek pair stay 56.8 dp
 */
object MX {
    // vertical rhythm
    val TopBandPortrait = 56.dp
    val TopBandLandscape = 48.dp
    val SeekRow = 50.dp
    val Transport = 46.dp

    // transport
    val Slot = 56.8f.dp            // portrait prev/play/next, and every landscape end slot
    val SlotLandscape = 102.5f.dp  // landscape prev/play/next
    val Edge = 9.1f.dp             // 24 px left and right inset
    val LockWidth = 56.8f.dp

    // seek row
    val ClockBox = 45.7f.dp        // 120 px
    val TrackHeight = 3.dp
    val Thumb = 14.dp
    val SeekInset = 8.dp           // 21 px: MX insets the timestamps from both screen edges

    // toolbar: the four actions are 48 dp apart and the overflow is 40 dp, so the action
    // row ends at 1815 px and the overflow occupies 1815-1920, exactly like the reference
    val ToolbarAction = 48.dp
    val ToolbarOverflow = 40.dp

    // icon optical sizes: one primary size for transport, one for toolbar actions, and a
    // slightly larger play glyph so the row has a centre
    val IconPrimary = 24.dp
    val IconSecondary = 22.dp
    val IconPlay = 26.dp

    // drawer (measured 555-1070 px wide = 196 dp, rows 126 px = 48 dp)
    val DrawerWidth = 196.dp
    val DrawerRow = 48.dp
    val DrawerRadius = 14.dp

    // gesture HUDs: SoundBar 48-173 px wide (47.6 dp), 721-1199 tall (182 dp),
    // the bar itself 12 px (4.6 dp) at x 104-116, icon at the bottom of the bar
    val HudWidth = 47.6f.dp
    val HudHeight = 182.dp
    val HudInset = 18.3f.dp
    val HudBar = 4.6f.dp

    const val AUTO_HIDE_MS = 3500L      // comfortable default for reading & tapping player controls
    const val SEEK_WINDOW_S = 60         // default reference window when user customized drag sensitivity
    const val DOUBLE_TAP_MS = 210L       // snappy single-tap chrome toggle while catching natural double-taps
    const val DOUBLE_TAP_ACCEPT_MS = 300L // matches Android ViewConfiguration.getDoubleTapTimeout()
    const val MULTI_TAP_WINDOW_MS = 700L // comfortable cumulative ±10s multi-tap window (VLC/YouTube parity)
    const val HOLD_MS = 350L             // responsive hold-to-2x engagement
    const val SLOP_DP = 10f              // crisp touch slop (never less than platform scaledTouchSlop)
    const val EDGE_EXCLUSION_DP = 40f    // protects status bar pull-down & bottom gesture navigation bar
    const val FINE_SCRUB_Y_DP = 48f      // slide finger upward 48 dp while scrubbing for 3x fine precision
    const val FINE_SCRUB_RATIO = 3f      // Media3 DefaultTimeBar-equivalent 3x fine scrub divisor
    const val PINCH_DEADZONE = 0.06f     // 6% scale deadzone prevents accidental 2-finger micro-zoom jitter
    const val SCRUB_PREVIEW_INTERVAL_MS = 220L // calm hardware-only SeekBar CLOSEST_SYNC preview cadence
    const val SEEK_HOLD_OFF_MS = 450L    // prevents ticker from snapping thumb backward during async seek flush
    const val HUD_HOLD_MS = 420L         // brief readable post-release HUD settle instead of abrupt 0 ms blink
    const val SLOP_PX = 16
    const val HUD_FADE_MS = 180

    // subtitle: bottom-anchored exactly on the chrome edge (0,1390-1080,1542 with chrome up,
    // 0,1733-1080,1885 with the chrome hidden) - no extra gap, the box touches the band
    val SubtitleGap = 0.dp
    val SubtitleSideInset = 36.dp

    fun topBand(landscape: Boolean): Dp = if (landscape) TopBandLandscape else TopBandPortrait
    fun slot(landscape: Boolean): Dp = if (landscape) SlotLandscape else Slot
}

/** Behaviour numbers that are not geometry but are still part of the familiar feel. */
object Behaviour {
    const val SEEK_STEP_S = 10
    const val SPEED_HOLD = 2.0f
    const val SPEED_MIN = 0.25f
    const val SPEED_MAX = 2.0f
    const val ZOOM_MIN = 1.0f
    const val ZOOM_MAX = 4.0f
    // G4-16: the resume thresholds live in Player4Prefs (5 s / 5 s) and are enforced there; the
    // old duplicates here disagreed with them and nothing read them.
}

/**
 * Debug-gated input logging.
 *
 * The harness reads SKTAP to learn the live geometry, but a release build must not log every
 * touch (GLM G4-13).
 */
internal object TapLog {
    fun d(message: String) {
        if (com.skplayer.app.BuildConfig.DEBUG) android.util.Log.i("SKTAP", message)
    }
}
