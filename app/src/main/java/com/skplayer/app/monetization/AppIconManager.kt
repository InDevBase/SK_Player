package com.skplayer.app.monetization

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Premium app-icon customization.
 *
 * Each icon is an `<activity-alias>` of the launcher activity in the manifest. Applying a
 * variant enables that alias and disables the other three through [PackageManager]
 * (`DONT_KILL_APP`), which is the standard Android mechanism for switching a launcher icon.
 */
object AppIconManager {

    /**
     * Manifest `<activity-alias android:name=".Icon...">` resolves against the app namespace
     * (`com.skplayer.app`), even in `debug` and `preview` builds that add an applicationIdSuffix.
     */
    internal const val ALIAS_NAMESPACE = "com.skplayer.app"

    fun componentClassName(alias: String): String = "$ALIAS_NAMESPACE.$alias"

    /** @return true when the requested variant is now the single enabled launcher alias. */
    fun apply(context: Context, variant: String): Boolean {
        val app = context.applicationContext
        val wanted = variant.takeIf { it in PremiumFeaturePrefs.APP_ICON_VARIANTS } ?: "classic"
        val pm = app.packageManager
        var ok = true
        for ((id, alias) in PremiumFeaturePrefs.APP_ICON_VARIANTS) {
            val component = ComponentName(app.packageName, componentClassName(alias))
            val newState = if (id == wanted) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val result = runCatching {
                pm.setComponentEnabledSetting(component, newState, PackageManager.DONT_KILL_APP)
            }
            if (result.isFailure) ok = false
        }
        if (ok) PremiumFeaturePrefs(app).iconVariant = wanted
        return ok
    }
}
