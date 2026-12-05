package com.skplayer.app.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The banner decision, including every reason it must stay hidden. */
class AdsPolicyTest {

    private val unit = "ca-app-pub-3940256099942544/9214589741"

    private fun context(
        mode: AdsMode = AdsMode.TEST,
        entitlement: Entitlement = Entitlement.NONE,
        consent: Boolean = true,
        online: Boolean = true,
        surface: Surface = Surface.LIBRARY,
        unitId: String = unit,
        adState: AdLoadState = AdLoadState.IDLE,
    ) = AdsContext(mode, entitlement, consent, online, surface, unitId, adState)

    @Test
    fun `shows the banner when everything is allowed`() {
        val decision = AdsPolicy.decide(context())
        assertTrue(decision is AdsDecision.Show)
        assertEquals(unit, (decision as AdsDecision.Show).unitId)
    }

    @Test
    fun `mode off hides for mode reason`() {
        val decision = AdsPolicy.decide(context(mode = AdsMode.OFF)) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.MODE_OFF, decision.reason)
    }

    @Test
    fun `ad free hides before anything else`() {
        val decision = AdsPolicy.decide(
            context(entitlement = Entitlement.ACTIVE, consent = false, online = false)
        ) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.AD_FREE, decision.reason)
    }

    @Test
    fun `pending purchase keeps the banner`() {
        val decision = AdsPolicy.decide(context(entitlement = Entitlement.PENDING))
        assertTrue(decision is AdsDecision.Show)
    }

    @Test
    fun `revoked entitlement keeps the banner`() {
        assertTrue(AdsPolicy.decide(context(entitlement = Entitlement.REVOKED)) is AdsDecision.Show)
    }

    @Test
    fun `unknown entitlement keeps the banner`() {
        assertTrue(AdsPolicy.decide(context(entitlement = Entitlement.UNKNOWN)) is AdsDecision.Show)
    }

    @Test
    fun `error entitlement keeps the banner`() {
        assertTrue(AdsPolicy.decide(context(entitlement = Entitlement.ERROR)) is AdsDecision.Show)
    }

    @Test
    fun `no consent hides`() {
        val decision = AdsPolicy.decide(context(consent = false)) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.NO_CONSENT, decision.reason)
    }

    @Test
    fun `offline hides`() {
        val decision = AdsPolicy.decide(context(online = false)) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.OFFLINE, decision.reason)
    }

    @Test
    fun `player surface hides`() {
        val decision = AdsPolicy.decide(context(surface = Surface.PLAYER)) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.NOT_LIBRARY_ROUTE, decision.reason)
    }

    @Test
    fun `any other surface hides`() {
        val decision = AdsPolicy.decide(context(surface = Surface.OTHER)) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.NOT_LIBRARY_ROUTE, decision.reason)
    }

    @Test
    fun `blank unit id hides instead of crashing`() {
        val decision = AdsPolicy.decide(context(unitId = "")) as AdsDecision.Hidden
        assertEquals(AdsHiddenReason.SDK_UNAVAILABLE, decision.reason)
    }

    @Test
    fun `request is allowed only while nothing is loaded`() {
        assertTrue(AdsPolicy.shouldRequest(context(adState = AdLoadState.IDLE)))
    }

    @Test
    fun `a loaded banner is not requested twice`() {
        assertFalse(AdsPolicy.shouldRequest(context(adState = AdLoadState.LOADED)))
    }

    @Test
    fun `a failed banner may be retried later`() {
        assertTrue(AdsPolicy.shouldRequest(context(adState = AdLoadState.FAILED)))
    }

    @Test
    fun `an ad free user never requests`() {
        assertFalse(
            AdsPolicy.shouldRequest(
                context(entitlement = Entitlement.ACTIVE, adState = AdLoadState.FAILED)
            )
        )
    }
}
