package com.skplayer.app.monetization

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Hardware-backed seal for the entitlement cache.
 *
 * The HMAC key is generated inside Android Keystore and never leaves it, so a cached purchase
 * cannot be forged by editing the preferences file or restoring a backup from another install:
 * the MAC will not verify. When keystore sealing is unavailable the cache is simply not stored
 * (the decision then asks Google Play), which fails closed.
 */
class KeystoreEntitlementSeal {

    private companion object {
        const val ALIAS = "sk_premium_seal_v1"
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY).build()
        )
        return generator.generateKey()
    }

    private fun mac(payload: String): ByteArray? = runCatching {
        Mac.getInstance("HmacSHA256").apply { init(key()) }.doFinal(payload.toByteArray(Charsets.UTF_8))
    }.getOrNull()

    fun seal(payload: String): String? =
        mac(payload)?.let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }

    fun verify(payload: String, mac: String): Boolean {
        val expected = mac(payload) ?: return false
        val given = runCatching { android.util.Base64.decode(mac, android.util.Base64.NO_WRAP) }.getOrNull() ?: return false
        if (expected.size != given.size) return false
        var diff = 0
        for (i in expected.indices) diff = diff or (expected[i].toInt() xor given[i].toInt())
        return diff == 0
    }
}

/** Encodes a cached entitlement into a single sealed preference value. Pure and testable. */
object PremiumCodec {
    fun encode(entry: CachedEntitlement): String = listOf(
        "v1", entry.entitlement.name, entry.productId, entry.tokenHash, entry.verifiedAtMs.toString(),
    ).joinToString("|")

    fun decode(payload: String): CachedEntitlement? {
        val parts = payload.split('|')
        if (parts.size != 5 || parts[0] != "v1") return null
        val entitlement = runCatching { Entitlement.valueOf(parts[1]) }.getOrNull() ?: return null
        val productId = parts[2]
        val tokenHash = parts[3]
        val verifiedAt = parts[4].toLongOrNull() ?: return null
        if (productId.isBlank() || tokenHash.isBlank() || verifiedAt <= 0L) return null
        return CachedEntitlement(entitlement, productId, tokenHash, verifiedAt)
    }

    fun tokenHash(token: String): String {
        if (token.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }.take(32)
    }

    fun store(payload: String, mac: String?): String = mac?.let { "$payload\n$it" } ?: ""

    fun load(stored: String, verify: (payload: String, mac: String) -> Boolean): CachedEntitlement? {
        val split = stored.split('\n', limit = 2)
        if (split.size != 2) return null
        val payload = split[0]
        val mac = split[1].trim()
        if (mac.isEmpty() || !verify(payload, mac)) return null
        return decode(payload)
    }
}

/**
 * Sealed, advisory cache of the last entitlement Google Play reported.
 *
 * This is also the existing-Premium compatibility layer: an older Premium flag stored by a
 * previous build (boolean in `sk_player_p4` / `sk_player_premium`) is honoured once and migrated
 * into the unified cached entitlement.
 */
class PremiumStore(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("sk_player_entitlement", Context.MODE_PRIVATE)
    private val seal = KeystoreEntitlementSeal()

    fun save(entry: CachedEntitlement) {
        val payload = PremiumCodec.encode(entry)
        val mac = seal.seal(payload) ?: return
        prefs.edit { putString(KEY_ENTRY, PremiumCodec.store(payload, mac)) }
    }

    fun savePrice(price: String?) {
        prefs.edit { putString(KEY_PRICE, price) }
    }

    fun price(): String? = prefs.getString(KEY_PRICE, null)?.takeIf { it.isNotBlank() }

    /** Returns the cached entry only when its seal verifies; anything else is discarded. */
    fun load(): CachedEntitlement? {
        val raw = prefs.getString(KEY_ENTRY, null) ?: return null
        val entry = PremiumCodec.load(raw) { payload, mac -> seal.verify(payload, mac) }
        if (entry == null) {
            prefs.edit { remove(KEY_ENTRY) }
            return null
        }
        return entry.takeIf { it.productId == PremiumCatalog.PRODUCT_ID }
    }

    /**
     * Removes the sealed entitlement and the legacy Premium flags. Clearing the legacy flags is
     * what makes a refund / chargeback stick: otherwise the next launch would migrate the old
     * flag back into a fresh ACTIVE entitlement.
     */
    fun clear() {
        prefs.edit { remove(KEY_ENTRY) }
        clearLegacy()
    }

    /** Consumes the legacy Premium flags written by an earlier SK Player build. */
    fun clearLegacy() {
        app.getSharedPreferences("sk_player_p4", Context.MODE_PRIVATE).edit {
            remove("premium_active")
        }
        app.getSharedPreferences("sk_player_premium", Context.MODE_PRIVATE).edit {
            remove("active")
        }
    }

    /**
     * Existing Premium compatibility: a Premium flag written by an earlier SK Player build is
     * migrated once into the unified cache (product id set, token hash derived from the legacy
     * marker). The legacy flags are consumed in the same step so a later refund cannot be
     * undone by a second migration. Returns the migrated entry or null.
     */
    fun migrateLegacy(): CachedEntitlement? {
        val p4 = app.getSharedPreferences("sk_player_p4", Context.MODE_PRIVATE)
        val legacyP4 = p4.getBoolean("premium_active", false)
        val premium = app.getSharedPreferences("sk_player_premium", Context.MODE_PRIVATE)
        val legacyPremium = premium.getBoolean("active", false)
        if (!legacyP4 && !legacyPremium) return null
        // Consume the old flags before granting so the migration runs exactly once.
        clearLegacy()
        // If a sealed entitlement already exists, keep the authoritative Play-backed record.
        load()?.let { return it }
        val entry = CachedEntitlement(
            entitlement = Entitlement.ACTIVE,
            productId = PremiumCatalog.PRODUCT_ID,
            tokenHash = PremiumCodec.tokenHash("legacy-premium"),
            verifiedAtMs = System.currentTimeMillis(),
        )
        save(entry)
        return entry
    }

    private companion object {
        const val KEY_ENTRY = "entry"
        const val KEY_PRICE = "price"
    }
}
