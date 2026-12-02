package com.skplayer.app.service

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat

/**
 * Notification permission state for the background playback service (audit P3-03).
 *
 * From Android 13 a media foreground service cannot show its controls without the
 * notification permission. Starting it anyway would produce a silent, uncontrollable
 * service, so the player checks this first and tells the user instead.
 */
object Notifications {

    fun areEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** True when a foreground media service can actually show its notification. */
    fun canPost(context: Context): Boolean {
        if (!areEnabled(context)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            return manager.areNotificationsEnabled()
        }
        return true
    }
}
