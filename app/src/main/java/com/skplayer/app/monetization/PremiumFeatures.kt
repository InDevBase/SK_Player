package com.skplayer.app.monetization

import android.content.Context
import androidx.core.content.edit

/** One saved custom equalizer curve: band levels in millibels, as the platform effect reports. */
data class CustomEqPreset(val name: String, val bands: List<Int>)

/** Per-video playback profile: the player settings remembered for one media key. */
data class VideoProfile(
    val speed: Float,
    val aspect: String,
    val zoomMode: String,
    val boostDb: Float,
    val stereoMode: String,
    val subtitleSize: Float,
    val subtitleColor: Int,
    val subtitleBackground: Int,
) {
    fun encode(): String = listOf(
        "v1", speed.toString(), aspect, zoomMode, boostDb.toString(), stereoMode,
        subtitleSize.toString(), subtitleColor.toString(), subtitleBackground.toString(),
    ).joinToString("|")

    companion object {
        fun decode(raw: String?): VideoProfile? {
            val p = raw?.split('|') ?: return null
            if (p.size != 9 || p[0] != "v1") return null
            return VideoProfile(
                speed = p[1].toFloatOrNull() ?: return null,
                aspect = p[2],
                zoomMode = p[3],
                boostDb = p[4].toFloatOrNull() ?: return null,
                stereoMode = p[5],
                subtitleSize = p[6].toFloatOrNull() ?: return null,
                subtitleColor = p[7].toIntOrNull() ?: return null,
                subtitleBackground = p[8].toIntOrNull() ?: return null,
            )
        }
    }
}

/**
 * Storage for the advanced Premium tools: gesture settings, custom equalizer presets,
 * per-video playback profiles, the cache limit and the launcher icon choice.
 *
 * Everything is device-local (no account data) and validated on read, so a damaged
 * preference falls back to the default instead of breaking the player.
 */
class PremiumFeaturePrefs(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("sk_premium_features", Context.MODE_PRIVATE)

    // ---- gestures ---------------------------------------------------------------------

    /** Double-tap seek step in seconds; one of [GESTURE_SEEK_STEPS]. */
    var gestureSeekStepS: Int
        get() = prefs.getInt("gesture_seek_s", 10).takeIf { it in GESTURE_SEEK_STEPS } ?: 10
        set(value) = prefs.edit { putInt("gesture_seek_s", value.coerceIn(5, 30)) }

    /** Hold-to-speed multiplier; one of [GESTURE_HOLD_SPEEDS]. */
    var gestureHoldSpeed: Float
        get() = prefs.getFloat("gesture_hold_speed", 2f).takeIf { it in GESTURE_HOLD_SPEEDS } ?: 2f
        set(value) = prefs.edit { putFloat("gesture_hold_speed", value) }

    var gestureDoubleTapSeek: Boolean
        get() = prefs.getBoolean("gesture_double_tap", true)
        set(value) = prefs.edit { putBoolean("gesture_double_tap", value) }

    var gestureSwipeBrightnessVolume: Boolean
        get() = prefs.getBoolean("gesture_swipe_levels", true)
        set(value) = prefs.edit { putBoolean("gesture_swipe_levels", value) }

    // ---- advanced cache controls -------------------------------------------------------

    /** StreamBoost Pro disk-cache limit in MB; one of [CACHE_LIMIT_MB]. */
    var cacheLimitMb: Int
        get() = prefs.getInt("cache_limit_mb", 64).takeIf { it in CACHE_LIMIT_MB } ?: 64
        set(value) = prefs.edit { putInt("cache_limit_mb", value) }

    // ---- app icon -----------------------------------------------------------------------

    /** Launcher icon alias variant: one of [APP_ICON_VARIANTS] keys. */
    var iconVariant: String
        get() = prefs.getString("icon_variant", "classic").takeIf { it in APP_ICON_VARIANTS } ?: "classic"
        set(value) = prefs.edit { putString("icon_variant", value) }

    // ---- per-video playback profiles ----------------------------------------------------

    fun profile(key: String): VideoProfile? = VideoProfile.decode(prefs.getString("profile_" + key, null))

    fun saveProfile(key: String, profile: VideoProfile) {
        prefs.edit { putString("profile_" + key, profile.encode()) }
    }

    fun clearProfile(key: String) {
        prefs.edit { remove("profile_" + key) }
    }

    // ---- custom equalizer presets -------------------------------------------------------

    fun customPresets(): List<CustomEqPreset> =
        prefs.getString("eq_custom", null)
            ?.split('\n')
            ?.mapNotNull { line ->
                val parts = line.split('\u001f')
                if (parts.size != 2 || parts[0].isBlank()) return@mapNotNull null
                val bands = parts[1].split(',').mapNotNull { it.trim().toIntOrNull() }
                if (bands.isEmpty()) null else CustomEqPreset(parts[0], bands)
            }
            ?: emptyList()

    fun saveCustomPreset(preset: CustomEqPreset) {
        val rest = customPresets().filterNot { it.name.equals(preset.name, true) }
        writePresets(rest + preset)
    }

    fun deleteCustomPreset(name: String) {
        writePresets(customPresets().filterNot { it.name.equals(name, true) })
    }

    private fun writePresets(presets: List<CustomEqPreset>) {
        val encoded = presets.joinToString("\n") { "${it.name}\u001f${it.bands.joinToString(",")}" }
        prefs.edit { putString("eq_custom", encoded) }
    }

    companion object {
        val GESTURE_SEEK_STEPS = listOf(5, 10, 15, 30)
        val GESTURE_HOLD_SPEEDS = listOf(2f, 2.5f, 3f)
        val CACHE_LIMIT_MB = listOf(32, 64, 128, 256)
        /** variant id → launcher activity-alias class name suffix. */
        val APP_ICON_VARIANTS = linkedMapOf(
            "classic" to "IconClassic",
            "emerald" to "IconEmerald",
            "midnight" to "IconMidnight",
            "gold" to "IconGold",
        )
    }
}

/**
 * Pure gating for the Premium tool values. A refunded / account-switched entitlement must never
 * leave a paid customisation in force: without Premium the player uses the free defaults that
 * existed before the tool was introduced, while the stored value is kept so re-purchasing
 * restores the user's choice.
 */
object PremiumFeatureGate {
    const val FREE_SEEK_STEP_S = 10
    const val FREE_HOLD_SPEED = 2f
    const val FREE_DOUBLE_TAP = true
    const val FREE_SWIPE_LEVELS = true
    const val FREE_CACHE_LIMIT_MB = 64

    fun gestureSeekStep(stored: Int, premium: Boolean): Int =
        if (premium && stored in PremiumFeaturePrefs.GESTURE_SEEK_STEPS) stored else FREE_SEEK_STEP_S

    fun gestureHoldSpeed(stored: Float, premium: Boolean): Float =
        if (premium && stored in PremiumFeaturePrefs.GESTURE_HOLD_SPEEDS) stored else FREE_HOLD_SPEED

    fun doubleTapSeek(stored: Boolean, premium: Boolean): Boolean =
        if (premium) stored else FREE_DOUBLE_TAP

    fun swipeLevels(stored: Boolean, premium: Boolean): Boolean =
        if (premium) stored else FREE_SWIPE_LEVELS

    fun cacheLimitMb(stored: Int, premium: Boolean): Int =
        if (premium && stored in PremiumFeaturePrefs.CACHE_LIMIT_MB) stored else FREE_CACHE_LIMIT_MB

    fun iconVariant(stored: String, premium: Boolean): String =
        if (premium && stored in PremiumFeaturePrefs.APP_ICON_VARIANTS) stored else "classic"
}
