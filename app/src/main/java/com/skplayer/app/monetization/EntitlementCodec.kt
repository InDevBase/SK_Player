package com.skplayer.app.monetization

import java.security.MessageDigest

/**
 * Serialisation for the entitlement cache, plus the seal contract.
 *
 * A cached purchase is **not** trusted because it exists: the payload is sealed with a key that
 * never leaves the device's hardware-backed keystore (`EntitlementSeal`), and the decision layer
 * refuses any entry whose seal does not verify ([EntitlementPolicy] takes `cacheVerified`).
 *
 * This is deliberately stronger than "a token hash and a timestamp". A hash proves only that the
 * file was written by some code that knew the token; it does not prove that the file was not edited
 * afterwards. The seal does — for any attacker who cannot run code inside the app process, which is
 * the threat model that also covers shared backups and adb-edited preferences on a locked device.
 *
 * Honest limit: on a rooted device with a patched APK neither the seal nor any other client-side
 * check can help. Only server-side verification (deferred by owner decision D2) can.
 */
interface EntitlementSeal {
    /** Returns a MAC string for [payload], or null when the seal is unavailable on this device. */
    fun seal(payload: String): String?

    /** Constant-time check of [mac] against [payload]. */
    fun verify(payload: String, mac: String): Boolean
}

/** Serialises and authenticates one cache entry. Pure and unit tested. */
object EntitlementCodec {

    private const val VERSION = "v1"
    private const val FIELDS = 5

    fun encode(entry: CachedEntitlement): String = listOf(
        VERSION,
        entry.entitlement.name,
        entry.productId,
        entry.tokenHash,
        entry.verifiedAtMs.toString(),
    ).joinToString("|")

    /** Returns null for anything that is not a well-formed v1 payload. */
    fun decode(payload: String): CachedEntitlement? {
        val parts = payload.split('|')
        if (parts.size != FIELDS) return null
        if (parts[0] != VERSION) return null
        val entitlement = runCatching { Entitlement.valueOf(parts[1]) }.getOrNull() ?: return null
        val productId = parts[2]
        val tokenHash = parts[3]
        val verifiedAt = parts[4].toLongOrNull() ?: return null
        if (productId.isBlank() || tokenHash.isBlank() || verifiedAt <= 0L) return null
        return CachedEntitlement(entitlement, productId, tokenHash, verifiedAt)
    }

    /** Stable, non-reversible identity for a purchase token. */
    fun tokenHash(token: String): String {
        if (token.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }.take(32)
    }

    /**
     * Storage format: payload on the first line, MAC on the second. A payload without a MAC, or a
     * MAC that does not verify, decodes to null — the entry is treated as absent.
     */
    fun store(payload: String, mac: String?): String = mac?.let { "$payload\n$it" } ?: ""

    fun load(stored: String, seal: EntitlementSeal): CachedEntitlement? {
        val split = stored.split('\n', limit = 2)
        if (split.size != 2) return null
        val payload = split[0]
        val mac = split[1].trim()
        if (mac.isEmpty()) return null
        if (!seal.verify(payload, mac)) return null
        return decode(payload)
    }
}
