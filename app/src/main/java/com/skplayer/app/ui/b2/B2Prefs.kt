package com.skplayer.app.ui.b2

import android.content.Context
import androidx.core.content.edit

/** Persists B2 appearance and list-layout preferences (local only). */
class B2Prefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sk_b2_ui", Context.MODE_PRIVATE)

    /** B2 default is the approved dark B2 Blue look. */
    var themeLight: Boolean
        get() = prefs.getBoolean("theme_light", false)
        set(value) = prefs.edit { putBoolean("theme_light", value) }

    var paletteId: String
        get() = prefs.getString("palette", "b2") ?: "b2"
        set(value) = prefs.edit { putString("palette", b2Palette(value).id) }

    var viewMode: B2ViewMode
        get() = when (prefs.getString("view_mode", B2ViewMode.GRID.name)) {
            B2ViewMode.LIST.name -> B2ViewMode.LIST
            else -> B2ViewMode.GRID
        }
        set(value) = prefs.edit { putString("view_mode", value.name) }
}
