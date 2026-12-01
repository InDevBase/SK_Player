package com.skplayer.app.ui

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout

/** Aspect modes exposed by the player, in tap-cycle order. */
enum class AspectMode(val label: String, val shortLabel: String) {
    FIT("Fit Screen", "Fit"),
    CROP("Crop / Zoom", "Crop"),
    FILL("Fill Screen", "Fill"),
    ORIGINAL("Original Size", "1:1");

    /** Media3 resize mode for this aspect option. */
    @androidx.annotation.OptIn(UnstableApi::class)
    fun resizeMode(): Int = when (this) {
        FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    /** Exactly one step forward: Fit → Crop → Fill → Original → Fit. */
    fun next(): AspectMode = entries[(ordinal + 1) % entries.size]
}

private const val PREFS = "sk_player_settings"
private const val KEY_ASPECT = "aspect_mode"

fun loadAspectMode(context: Context): AspectMode {
    val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_ASPECT, null)
    return AspectMode.entries.firstOrNull { it.name == stored } ?: AspectMode.FIT
}

fun saveAspectMode(context: Context, mode: AspectMode) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ASPECT, mode.name)
        .apply()
}

private const val KEY_ORIENTATION = "orientation_mode"

fun loadOrientationMode(context: Context): OrientationMode {
    val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(KEY_ORIENTATION, null)
    return OrientationMode.entries.firstOrNull { it.name == stored } ?: OrientationMode.AUTO
}

fun saveOrientationMode(context: Context, mode: OrientationMode) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ORIENTATION, mode.name)
        .apply()
}
