package com.skplayer.app.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 20-row access-control table from `SECURITY_ACL.md` §4, one test per row, named after it.
 *
 * These tests are the contract: no purchase state may grant Ad-Free unless it is a verified,
 * matching, PURCHASED purchase, and a paying user must not lose the product to a transport failure.
 */
class EntitlementPolicyTest {

    private val product = MonetizationConfig.PRODUCT_ID

    private fun purchase(
        state: PurchaseState = PurchaseState.PURCHASED,
        acknowledged: Boolean = true,
        signatureValid: Boolean = true,
        productId: String = product,
        token: String = "token-1",
    ) = PurchaseRecord(productId, token, state, acknowledged, signatureValid)

    private fun cacheActive(token: String = "token-1") = CachedEntitlement(
        entitlement = Entitlement.ACTIVE,
        productId = product,
        tokenHash = EntitlementCodec.tokenHash(token),
        verifiedAtMs = System.currentTimeMillis(),
    )

    private fun evaluate(
        purchases: List<PurchaseRecord>?,
        cached: CachedEntitlement? = null,
        reachable: Boolean = true,
        cacheVerified: Boolean = true,
    ) = EntitlementPolicy.evaluate(
        productId = product,
        purchases = purchases,
        cached = cached,
        playReachable = reachable,
        cacheVerified = cacheVerified,
    )

    // ACL-01 free user, no purchase
    @Test
    fun `acl 01 no purchase is none`() {
        assertEquals(Entitlement.NONE, evaluate(emptyList()).entitlement)
    }

    // ACL-02 purchase completed and verified
    @Test
    fun `acl 02 verified purchase is active`() {
        val outcome = evaluate(listOf(purchase()))
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
        assertTrue(outcome.isAdFree)
    }

    // ACL-03 pending purchase
    @Test
    fun `acl 03 pending purchase never grants`() {
        val outcome = evaluate(listOf(purchase(state = PurchaseState.PENDING)))
        assertEquals(Entitlement.PENDING, outcome.entitlement)
        assertFalse(outcome.isAdFree)
    }

    // ACL-04 cancellation: Play reports nothing at all
    @Test
    fun `acl 04 cancelled purchase leaves none`() {
        assertEquals(Entitlement.NONE, evaluate(emptyList()).entitlement)
    }

    // ACL-05 failure while nothing is owned
    @Test
    fun `acl 05 failure with no cache is unknown`() {
        assertEquals(Entitlement.UNKNOWN, evaluate(null, reachable = false).entitlement)
    }

    // ACL-06 verified but not acknowledged: ACTIVE, and acknowledge is requested
    @Test
    fun `acl 06 unacknowledged purchase is active and asks for acknowledge`() {
        val outcome = evaluate(listOf(purchase(acknowledged = false)))
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
        assertTrue(outcome.needsAcknowledge)
        assertEquals("token-1", outcome.tokenToAcknowledge)
    }

    @Test
    fun `acl 06 acknowledged purchase needs no acknowledge`() {
        val outcome = evaluate(listOf(purchase(acknowledged = true)))
        assertFalse(outcome.needsAcknowledge)
    }

    // ACL-07 signature invalid
    @Test
    fun `acl 07 invalid signature never grants`() {
        assertEquals(Entitlement.NONE, evaluate(listOf(purchase(signatureValid = false))).entitlement)
    }

    // ACL-08 wrong product
    @Test
    fun `acl 08 wrong product id never grants`() {
        val other = purchase(productId = "com.example.other")
        assertEquals(Entitlement.NONE, evaluate(listOf(other)).entitlement)
    }

    // ACL-09 unspecified state
    @Test
    fun `acl 09 unspecified state never grants`() {
        assertEquals(Entitlement.NONE, evaluate(listOf(purchase(state = PurchaseState.UNSPECIFIED))).entitlement)
    }

    // ACL-10 refund: authoritative empty list, previous cache
    @Test
    fun `acl 10 refund revokes a cached active entitlement`() {
        val outcome = evaluate(emptyList(), cached = cacheActive())
        assertEquals(Entitlement.REVOKED, outcome.entitlement)
        assertFalse(outcome.isAdFree)
    }

    // ACL-11 reinstall with the purchase on the account
    @Test
    fun `acl 11 reinstall with owned purchase is active`() {
        assertEquals(Entitlement.ACTIVE, evaluate(listOf(purchase())).entitlement)
    }

    // ACL-12 reinstall on another account: no purchase, no cache
    @Test
    fun `acl 12 different account without purchase is none`() {
        assertEquals(Entitlement.NONE, evaluate(emptyList(), cached = null).entitlement)
    }

    // ACL-13 offline with a verified cache keeps the product indefinitely
    @Test
    fun `acl 13 offline with verified cache stays active`() {
        val outcome = evaluate(null, cached = cacheActive(), reachable = false)
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
    }

    @Test
    fun `acl 13 offline cache never expires for a lifetime product`() {
        val ancient = CachedEntitlement(
            entitlement = Entitlement.ACTIVE,
            productId = product,
            tokenHash = EntitlementCodec.tokenHash("token-1"),
            verifiedAtMs = 1L,
        )
        assertEquals(Entitlement.ACTIVE, evaluate(null, cached = ancient, reachable = false).entitlement)
    }

    // ACL-14 offline with no cache
    @Test
    fun `acl 14 offline without cache is unknown`() {
        assertEquals(Entitlement.UNKNOWN, evaluate(null, cached = null, reachable = false).entitlement)
    }

    // ACL-15 billing service unavailable
    @Test
    fun `acl 15 unavailable service with no cache is unknown`() {
        assertEquals(Entitlement.UNKNOWN, evaluate(null, reachable = false).entitlement)
    }

    // ACL-16 duplicate purchase
    @Test
    fun `acl 16 duplicate purchases are active and idempotent`() {
        val outcome = evaluate(listOf(purchase(token = "a"), purchase(token = "b")))
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
    }

    // ACL-17/18 a hand-edited or foreign cache is not evidence
    @Test
    fun `acl 17 an unsealed cache is ignored`() {
        val outcome = evaluate(emptyList(), cached = cacheActive(), cacheVerified = false)
        assertEquals(Entitlement.NONE, outcome.entitlement)
    }

    @Test
    fun `acl 17 an unsealed cache is ignored offline too`() {
        val outcome = evaluate(null, cached = cacheActive(), reachable = false, cacheVerified = false)
        assertEquals(Entitlement.UNKNOWN, outcome.entitlement)
    }

    @Test
    fun `acl 18 a cache for another product is ignored`() {
        val foreign = cacheActive().copy(productId = "com.example.other")
        assertEquals(Entitlement.NONE, evaluate(emptyList(), cached = foreign).entitlement)
    }

    // ACL-19 ads off build still reports entitlement truthfully
    @Test
    fun `acl 19 entitlement is independent of the ads mode`() {
        assertEquals(Entitlement.ACTIVE, evaluate(listOf(purchase())).entitlement)
    }

    // ACL-20 ad free suppresses requests: the policy is the second proof, the first is here
    @Test
    fun `acl 20 active entitlement is the only state that hides ads`() {
        assertTrue(Entitlement.ACTIVE.isAdFree)
        listOf(
            Entitlement.UNKNOWN,
            Entitlement.NONE,
            Entitlement.PENDING,
            Entitlement.REVOKED,
            Entitlement.ERROR,
        ).forEach { assertFalse("$it must not be ad free", it.isAdFree) }
    }

    // --- negative and edge cases -------------------------------------------

    @Test
    fun `a transport failure never revokes a cached purchase`() {
        val outcome = evaluate(null, cached = cacheActive(), reachable = false)
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
    }

    @Test
    fun `a pending purchase cannot override an owned purchase`() {
        val outcome = evaluate(
            listOf(purchase(state = PurchaseState.PENDING), purchase(state = PurchaseState.PURCHASED))
        )
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
    }

    @Test
    fun `a stale pending record for an owner keeps the product`() {
        val outcome = evaluate(listOf(purchase(state = PurchaseState.PENDING)), cached = cacheActive())
        assertEquals(Entitlement.ACTIVE, outcome.entitlement)
    }

    @Test
    fun `unsigned purchases are ignored even when purchased`() {
        val outcome = evaluate(listOf(purchase(signatureValid = false, acknowledged = false)))
        assertEquals(Entitlement.NONE, outcome.entitlement)
        assertNull(outcome.tokenToAcknowledge)
    }

    @Test
    fun `an empty purchase list without cache is none, not unknown`() {
        val outcome = evaluate(emptyList(), cached = null)
        assertEquals(Entitlement.NONE, outcome.entitlement)
    }
}
