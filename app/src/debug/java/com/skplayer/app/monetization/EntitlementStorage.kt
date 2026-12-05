package com.skplayer.app.monetization

import android.content.Context
import androidx.core.content.edit
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Hardware-backed seal for the entitlement cache.
 *
 * The key is generated inside Android Keystore and never leaves it (on a device with a TEE it is not
 * even extractable by the app). A cached purchase therefore cannot be forged by editing the
 * preferences file, restoring a backup from another install, or copying a file between devices: the
 * MAC will not verify.
 *
 * If the keystore is unavailable for any reason, [seal] returns null and the caller stores nothing —
 * the cache then simply does not exist, which fails closed (the user is asked to verify with Play).
 */
class KeystoreEntitlementSeal : EntitlementSeal {

    private companion object {
        const val ALIAS = "sk_player_entitlement_seal_v1"
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                .build()
        )
        return generator.generateKey()
    }

    private fun mac(payload: String): ByteArray? = runCatching {
        Mac.getInstance("HmacSHA256").apply { init(key()) }.doFinal(payload.toByteArray(Charsets.UTF_8))
    }.getOrNull()

    override fun seal(payload: String): String? =
        mac(payload)?.let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) }

    override fun verify(payload: String, mac: String): Boolean {
        val expected = mac(payload) ?: return false
        val given = runCatching {
            android.util.Base64.decode(mac, android.util.Base64.NO_WRAP)
        }.getOrNull() ?: return false
        if (expected.size != given.size) return false
        var diff = 0
        for (i in expected.indices) diff = diff or (expected[i].toInt() xor given[i].toInt())
        return diff == 0
    }
}

/** Sealed, advisory cache of the last purchase Play verified. Never the only source of truth. */
class EntitlementStore(context: Context, private val seal: EntitlementSeal = KeystoreEntitlementSeal()) {

    private val prefs = context.applicationContext
        .getSharedPreferences("sk_player_entitlement", Context.MODE_PRIVATE)

    fun save(entry: CachedEntitlement) {
        val payload = EntitlementCodec.encode(entry)
        val mac = seal.seal(payload) ?: return
        prefs.edit { putString(KEY, EntitlementCodec.store(payload, mac)) }
    }

    /** Returns the entry only when its seal verifies; anything else is treated as absent. */
    fun load(productId: String): CachedEntitlement? {
        val raw = prefs.getString(KEY, null) ?: return null
        val entry = EntitlementCodec.load(raw, seal) ?: run {
            prefs.edit { remove(KEY) }
            return null
        }
        return entry.takeIf { it.productId == productId }
    }

    fun clear() {
        prefs.edit { remove(KEY) }
    }

    private companion object {
        const val KEY = "verified_purchase"
    }
}

/** Internet reachability, used to gate ad requests and to interpret a billing failure. */
object NetworkState {
    fun online(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return@runCatching false
        val caps = manager.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}
