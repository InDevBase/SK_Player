package com.skplayer.app.data

import android.net.Uri
import java.security.MessageDigest

/**
 * Playback history keys are derived identifiers, never raw URIs.
 *
 * Storing `pos_<uri>` leaked server names, query parameters and even embedded
 * credentials into shared preferences.
 */
object HistoryKeys {

    const val PREFIX = "h_"
    const val TIMESTAMP_PREFIX = "ht_"
    const val DURATION_PREFIX = "hd_"
    private const val TS_PREFIX = TIMESTAMP_PREFIX
    private const val LEGACY_POS_PREFIX = "pos_"
    private const val LEGACY_TS_PREFIX = "ts_"

    fun key(uri: Uri): String = key(uri.toString())

    fun key(uriString: String): String =
        PREFIX + sha256(uriString).take(32)

    fun timestampKey(uriString: String): String = TS_PREFIX + sha256(uriString).take(32)

    fun durationKey(uriString: String): String = DURATION_PREFIX + sha256(uriString).take(32)

    /** True for a position key, never for `ht_` timestamps or `hd_` durations. */
    fun isPositionKey(key: String): Boolean =
        key.startsWith(PREFIX) &&
            !key.startsWith(TIMESTAMP_PREFIX) &&
            !key.startsWith(DURATION_PREFIX)

    @Deprecated("Legacy lookup only, used by the one-time migration")
    fun legacyPositionKey(uriString: String): String = LEGACY_POS_PREFIX + uriString

    @Deprecated("Legacy lookup only, used by the one-time migration")
    fun legacyTimestampKey(uriString: String): String = LEGACY_TS_PREFIX + uriString

    fun isSafeKey(key: String): Boolean =
        key.startsWith(PREFIX) || key.startsWith(TS_PREFIX) || key.startsWith(DURATION_PREFIX)

    private val HEX = "0123456789abcdef".toCharArray()

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        val out = CharArray(digest.size * 2)
        digest.forEachIndexed { index, byte ->
            val value0 = byte.toInt() and 0xFF
            out[index * 2] = HEX[value0 ushr 4]
            out[index * 2 + 1] = HEX[value0 and 0x0F]
        }
        return String(out)
    }
}
