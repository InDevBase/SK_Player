package com.skplayer.app.monetization

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.skplayer.app.playback.PremiumEntitlement

object LauncherIcon {
    private fun alias(context: Context, emerald: Boolean) = ComponentName(
        context.packageName, "com.skplayer.app." + if (emerald) "EmeraldLauncher" else "ClassicLauncher"
    )

    fun emerald(context: Context) =
        context.packageManager.getComponentEnabledSetting(alias(context, true)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun select(context: Context, emerald: Boolean): Boolean {
        if (emerald && !PremiumEntitlement.isActive(context)) return false
        return runCatching {
            val pm = context.packageManager
            // Enable the target before disabling the old alias so the app stays launchable.
            pm.setComponentEnabledSetting(alias(context, emerald),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
            pm.setComponentEnabledSetting(alias(context, !emerald),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }.isSuccess
    }
}
