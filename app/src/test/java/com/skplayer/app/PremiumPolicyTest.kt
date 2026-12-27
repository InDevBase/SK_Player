package com.skplayer.app

import com.skplayer.app.monetization.CachedEntitlement
import com.skplayer.app.monetization.Entitlement
import com.skplayer.app.monetization.EntitlementPolicy
import com.skplayer.app.monetization.PremiumCatalog
import com.skplayer.app.monetization.PremiumCodec
import com.skplayer.app.monetization.PremiumManager
import com.skplayer.app.monetization.PremiumState
import com.skplayer.app.monetization.PurchaseRecord
import com.skplayer.app.monetization.PurchaseState
import com.skplayer.app.monetization.VideoProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure tests for the unified Premium entitlement policy (Play Billing + sealed cache). */
class PremiumPolicyTest {

    private val product = PremiumCatalog.PRODUCT_ID

    private fun purchased(
        acknowledged: Boolean = false,
        verified: Boolean = true,
        id: String = product,
    ) = PurchaseRecord(id, "tok-123", PurchaseState.PURCHASED, acknowledged, verified)

    private fun cached(active: Boolean = true) = CachedEntitlement(
        entitlement = if (active) Entitlement.ACTIVE else Entitlement.NONE,
        productId = product,
        tokenHash = "0123456789abcdef0123456789abcdef",
        verifiedAtMs = 1_000L,
    )

    @Test
    fun verifiedPurchaseGrantsActiveAndAsksForAcknowledgement() {
        val out = EntitlementPolicy.evaluate(product, listOf(purchased()), null, playReachable = true, cacheVerified = false)
        assertEquals(Entitlement.ACTIVE, out.entitlement)
        assertTrue(out.needsAcknowledge)
        assertEquals("tok-123", out.tokenToAcknowledge)
    }

    @Test
    fun acknowledgedPurchaseNeedsNoAcknowledgement() {
        val out = EntitlementPolicy.evaluate(product, listOf(purchased(acknowledged = true)), null, true, false)
        assertEquals(Entitlement.ACTIVE, out.entitlement)
        assertFalse(out.needsAcknowledge)
    }

    @Test
    fun unverifiedRecordNeverGrants() {
        val out = EntitlementPolicy.evaluate(product, listOf(purchased(verified = false)), null, true, false)
        assertEquals(Entitlement.NONE, out.entitlement)
    }

    @Test
    fun pendingPurchaseNeverGrants() {
        val pending = PurchaseRecord(product, "tok", PurchaseState.PENDING, false, true)
        val out = EntitlementPolicy.evaluate(product, listOf(pending), null, true, false)
        assertEquals(Entitlement.PENDING, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun aDifferentProductDoesNotGrant() {
        val out = EntitlementPolicy.evaluate(product, listOf(purchased(id = "other_product")), null, true, false)
        assertEquals(Entitlement.NONE, out.entitlement)
    }

    @Test
    fun offlineOwnerKeepsPremiumFromTheSealedCache() {
        val out = EntitlementPolicy.evaluate(product, null, cached(), playReachable = false, cacheVerified = true)
        assertEquals(Entitlement.ACTIVE, out.entitlement)
    }

    @Test
    fun offlineWithNoCacheIsUnknownNotGranted() {
        val out = EntitlementPolicy.evaluate(product, null, null, playReachable = false, cacheVerified = false)
        assertEquals(Entitlement.UNKNOWN, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun anUnverifiedCacheIsIgnored() {
        val out = EntitlementPolicy.evaluate(product, null, cached(), playReachable = false, cacheVerified = false)
        assertEquals(Entitlement.UNKNOWN, out.entitlement)
    }

    @Test
    fun refundRevokesAtTheNextAuthoritativePlayAnswer() {
        val out = EntitlementPolicy.evaluate(product, emptyList(), cached(), playReachable = true, cacheVerified = true)
        assertEquals(Entitlement.REVOKED, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun pendingDuplicateDoesNotTakeAwayActivePremium() {
        val pending = PurchaseRecord(product, "tok", PurchaseState.PENDING, false, true)
        val out = EntitlementPolicy.evaluate(product, listOf(pending), cached(), true, true)
        assertEquals(Entitlement.ACTIVE, out.entitlement)
    }

    @Test
    fun cachedEntryMustMatchTheProduct() {
        val wrong = cached().copy(productId = "someone_else")
        val out = EntitlementPolicy.evaluate(product, null, wrong, playReachable = false, cacheVerified = true)
        assertEquals(Entitlement.UNKNOWN, out.entitlement)
    }

    @Test
    fun codecRoundTripsAndRejectsMalformedPayloads() {
        val entry = CachedEntitlement(Entitlement.ACTIVE, product, "abc123", 123456L)
        val encoded = PremiumCodec.encode(entry)
        assertEquals(entry, PremiumCodec.decode(encoded))
        assertNull(PremiumCodec.decode("v1|BOGUS|x|y|1"))
        assertNull(PremiumCodec.decode("not-a-payload"))
        assertNull(PremiumCodec.decode("v1|ACTIVE||abc|1"))
    }

    @Test
    fun sealedStorageRejectsTamperedMac() {
        val entry = CachedEntitlement(Entitlement.ACTIVE, product, "abc123", 123456L)
        val stored = PremiumCodec.store(PremiumCodec.encode(entry), "goodmac")
        assertNotNull(PremiumCodec.load(stored) { _, mac -> mac == "goodmac" })
        assertNull(PremiumCodec.load(stored) { _, mac -> mac == "othermac" })
    }

    @Test
    fun tokenHashIsStableAndNonReversible() {
        val a = PremiumManager.tokenHash("purchase-token-1")
        val b = PremiumManager.tokenHash("purchase-token-1")
        val c = PremiumManager.tokenHash("purchase-token-2")
        assertEquals(a, b)
        assertTrue(a != c)
        assertEquals(32, a.length)
        assertFalse(a.contains("token"))
    }

    @Test
    fun premiumStateReportsHonestStatusLines() {
        assertTrue(PremiumState(entitlement = Entitlement.ACTIVE).premium)
        assertFalse(PremiumState(entitlement = Entitlement.PENDING).premium)
        assertTrue(PremiumState(entitlement = Entitlement.ACTIVE, cached = true).statusLine.contains("offline"))
    }

    @Test
    fun videoProfileRoundTripsAndRejectsBadInput() {
        val profile = VideoProfile(1.25f, "R16_9", "CROP", 3f, "mono", 1.2f, 2, 1)
        assertEquals(profile, VideoProfile.decode(profile.encode()))
        assertNull(VideoProfile.decode("v1|bad"))
        assertNull(VideoProfile.decode(null))
    }

    @Test
    fun catalogListsEveryPremiumPromise() {
        val titles = PremiumCatalog.benefits.map { it.first }
        listOf(
            "Ad-free experience", "StreamBoost Pro", "Emerald Signature theme",
            "Midnight AMOLED", "Royal Sapphire", "Obsidian Gold",
            "Custom gesture settings", "Custom equalizer presets",
            "Per-video playback profiles", "Advanced cache controls",
            "App icon customization", "Advanced diagnostics",
        ).forEach { assertTrue("missing $it", titles.contains(it)) }
        assertEquals("skplayer_premium_lifetime", PremiumCatalog.PRODUCT_ID)
    }
}
