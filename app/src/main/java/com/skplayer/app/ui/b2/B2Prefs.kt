package com.skplayer.app.ui.b2

import android.content.Context
import androidx.core.content.edit
import com.skplayer.app.ui.player4.PlayerStyle
import com.skplayer.app.ui.player4.canPersistPlayerStyle
import com.skplayer.app.ui.player4.playerStyleById

/** Persists B2 appearance, player presentation style, and list-layout preferences (local only). */
class B2Prefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sk_b2_ui", Context.MODE_PRIVATE)

    /** B2 default is the approved dark Ocean Blue look. */
    var themeLight: Boolean
        get() = prefs.getBoolean("theme_light", false)
        set(value) = prefs.edit { putBoolean("theme_light", value) }

    var paletteId: String
        get() = prefs.getString("palette", "b2") ?: "b2"
        set(value) = prefs.edit { putString("palette", b2Palette(value).id) }

    /** Persisted player presentation style ID (defaults to free Professional Power). */
    var playerStyleId: String
        get() = playerStyleById(prefs.getString("player_style", PlayerStyle.DEFAULT.id)).id
        set(value) = prefs.edit { putString("player_style", playerStyleById(value).id) }

    /** Persists [style] only when allowed by [premiumActive]; free users cannot persist Premium styles. */
    fun savePlayerStyleIfAllowed(style: PlayerStyle, premiumActive: Boolean): Boolean {
        if (!canPersistPlayerStyle(style, premiumActive)) return false
        playerStyleId = style.id
        return true
    }

    var viewMode: B2ViewMode
        get() = when (prefs.getString("view_mode", B2ViewMode.GRID.name)) {
            B2ViewMode.LIST.name -> B2ViewMode.LIST
            else -> B2ViewMode.GRID
        }
        set(value) = prefs.edit { putString("view_mode", value.name) }
}
