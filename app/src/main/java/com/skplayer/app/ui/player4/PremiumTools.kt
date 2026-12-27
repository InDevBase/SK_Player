package com.skplayer.app.ui.player4

import android.content.Context
import androidx.core.content.edit
import com.skplayer.app.playback.PremiumEntitlement
import com.skplayer.app.playback.StereoMode
import java.security.MessageDigest

internal data class VideoProfile(val speed: Float, val aspect: AspectOption, val stereo: StereoMode) {
    fun encode() = "$speed|${aspect.name}|${stereo.name}"

    companion object {
        fun decode(value: String?): VideoProfile? = runCatching {
            val parts = value?.split('|') ?: return null
            if (parts.size != 3) return null
            val speed = parts[0].toFloat()
            if (speed !in Behaviour.SPEED_MIN..Behaviour.SPEED_MAX) return null
            VideoProfile(speed, AspectOption.valueOf(parts[1]), StereoMode.valueOf(parts[2]))
        }.getOrNull()
    }
}

internal fun decodeBands(data: String?, count: Int, min: Short, max: Short): List<Short>? {
    if (data == null || count < 1 || min > max) return null
    val parts = data.split(',')
    if (parts.size != count) return null
    return parts.map { it.toShortOrNull()?.coerceIn(min, max) ?: return null }
}

internal class PremiumTools(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("sk_premium_tools", Context.MODE_PRIVATE)
    val active get() = PremiumEntitlement.isActive(app)

    var hold: Float
        get() = if (active) prefs.getFloat("hold", Behaviour.SPEED_HOLD)
            .takeIf { it in listOf(1.25f, 1.5f, 2f) } ?: Behaviour.SPEED_HOLD else Behaviour.SPEED_HOLD
        set(value) { if (active) prefs.edit { putFloat("hold", value) } }
    var drag: Int
        get() = if (active) prefs.getInt("drag", MX.SEEK_WINDOW_S)
            .takeIf { it in listOf(30, 60, 120) } ?: MX.SEEK_WINDOW_S else MX.SEEK_WINDOW_S
        set(value) { if (active) prefs.edit { putInt("drag", value) } }

    private fun key(uri: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray())
        return "video_" + java.util.Base64.getUrlEncoder().encodeToString(digest)
    }

    fun profile(uri: String) = if (active) VideoProfile.decode(prefs.getString(key(uri), null)) else null
    fun save(uri: String, value: VideoProfile?) {
        if (active) prefs.edit { putString(key(uri), value?.encode()) }
    }

    fun saveBands(slot: Int, levels: List<Short>) {
        if (active && levels.isNotEmpty()) prefs.edit { putString("eq_$slot", levels.joinToString(",")) }
    }

    fun bands(slot: Int, count: Int, min: Short, max: Short) =
        if (active) decodeBands(prefs.getString("eq_$slot", null), count, min, max) else null
}
