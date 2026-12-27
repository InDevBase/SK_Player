package com.skplayer.app.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The entitlement cache: serialisation, token hashing and the seal contract.
 *
 * The seal is what makes a cache entry "proof of a past verification" rather than a flag: a payload
 * with a wrong MAC must decode to nothing, in every direction.
 */
class EntitlementCodecTest {

    private val product = MonetizationConfig.PRODUCT_ID

    /** A deterministic stand-in for the keystore seal, so the logic is testable on the JVM. */
    private class TestSeal(private val key: String = "test-key") : EntitlementSeal {
        private fun mac(payload: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
            return mac.doFinal(payload.toByteArray()).joinToString("") { "%02x".format(it) }
        }

        override fun seal(payload: String): String = mac(payload)
        override fun verify(payload: String, mac: String): Boolean = mac(payload) == mac
    }

    private fun entry(entitlement: Entitlement = Entitlement.ACTIVE) = CachedEntitlement(
        entitlement = entitlement,
        productId = product,
        tokenHash = EntitlementCodec.tokenHash("token-1"),
        verifiedAtMs = 1_700_000_000_000L,
    )

    @Test
    fun `encode and decode round trip`() {
        val decoded = EntitlementCodec.decode(EntitlementCodec.encode(entry()))
        assertEquals(entry(), decoded)
    }

    @Test
    fun `decode rejects a wrong field count`() {
        assertNull(EntitlementCodec.decode("v1|ACTIVE|only-three"))
    }

    @Test
    fun `decode rejects an unknown version`() {
        assertNull(EntitlementCodec.decode("v9|ACTIVE|$product|hash|123"))
    }

    @Test
    fun `decode rejects an unknown state name`() {
        assertNull(EntitlementCodec.decode("v1|SHINY|$product|hash|123"))
    }

    @Test
    fun `decode rejects a non numeric timestamp`() {
        assertNull(EntitlementCodec.decode("v1|ACTIVE|$product|hash|soon"))
    }

    @Test
    fun `decode rejects an empty token hash`() {
        assertNull(EntitlementCodec.decode("v1|ACTIVE|$product||123"))
    }

    @Test
    fun `token hash is stable and does not leak the token`() {
        val a = EntitlementCodec.tokenHash("purchase-token")
        val b = EntitlementCodec.tokenHash("purchase-token")
        assertEquals(a, b)
        assertEquals(32, a.length)
        assertFalse(a.contains("purchase"))
        assertNotEquals(a, EntitlementCodec.tokenHash("other-token"))
    }

    @Test
    fun `empty token hashes to empty`() {
        assertEquals("", EntitlementCodec.tokenHash(""))
    }

    @Test
    fun `a sealed entry loads`() {
        val seal = TestSeal()
        val payload = EntitlementCodec.encode(entry())
        val stored = EntitlementCodec.store(payload, seal.seal(payload))
        assertEquals(entry(), EntitlementCodec.load(stored, seal))
    }

    @Test
    fun `an unsealed entry does not load`() {
        val stored = EntitlementCodec.store(EntitlementCodec.encode(entry()), null)
        assertNull(EntitlementCodec.load(stored, TestSeal()))
    }

    @Test
    fun `an edited payload does not load`() {
        val seal = TestSeal()
        val payload = EntitlementCodec.encode(entry())
        val stored = EntitlementCodec.store(payload.replace("ACTIVE", "ACTIVE"), seal.seal("other"))
        assertNull(EntitlementCodec.load(stored, seal))
    }

    @Test
    fun `a truncated mac does not load`() {
        val seal = TestSeal()
        val payload = EntitlementCodec.encode(entry())
        val stored = EntitlementCodec.store(payload, seal.seal(payload).dropLast(4))
        assertNull(EntitlementCodec.load(stored, seal))
    }

    @Test
    fun `a foreign key cannot open an entry`() {
        val payload = EntitlementCodec.encode(entry())
        val stored = EntitlementCodec.store(payload, TestSeal("device-a").seal(payload))
        assertNull(EntitlementCodec.load(stored, TestSeal("device-b")))
    }

    @Test
    fun `garbage never loads`() {
        assertNull(EntitlementCodec.load("", TestSeal()))
        assertNull(EntitlementCodec.load("just-one-line", TestSeal()))
        assertNull(EntitlementCodec.load("payload\n\n", TestSeal()))
    }

    @Test
    fun `a revoked entry round trips without granting`() {
        val revoked = entry(Entitlement.REVOKED)
        val decoded = EntitlementCodec.decode(EntitlementCodec.encode(revoked))
        assertEquals(Entitlement.REVOKED, decoded?.entitlement)
        assertFalse(decoded!!.entitlement.isAdFree)
    }

    @Test
    fun `a pending entry round trips without granting`() {
        val pending = entry(Entitlement.PENDING)
        assertEquals(Entitlement.PENDING, EntitlementCodec.decode(EntitlementCodec.encode(pending))?.entitlement)
        assertFalse(pending.entitlement.isAdFree)
    }
}
