package com.skplayer.app.playback

import android.content.Context
import androidx.core.content.edit

/**
 * Opt-in switch for background audio (P3).
 *
 * Defaults to **off**: with the switch off the player behaves exactly as in 3.5
 * (the screen owns the engine, leaving the player screen stops playback). With it
 * on, the engine is owned by [com.skplayer.app.service.PlaybackService] and playback
 * continues when the app is backgrounded or the screen is off.
 *
 * Keeping the switch means an experimental feature can always be turned off without
 * reinstalling, and the accepted 3.5 behaviour stays reachable.
 */
object BackgroundPlayback {

    private const val PREFS = "sk_player_background"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, enabled)
        }
    }
}
