package com.skplayer.app.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mode table from `ARCHITECTURE.md` §2, one test per row.
 *
 * Every illegal combination must fail closed to OFF: a demo id in a release build is the expensive
 * mistake this class exists to prevent.
 */
class AdsModeResolverTest {

    private val demoApp = "ca-app-pub-3940256099942544~3347511713"
    private val demoUnit = "ca-app-pub-3940256099942544/9214589741"
    private val realApp = "ca-app-pub-1234567890123456~1234567890"
    private val realUnit = "ca-app-pub-1234567890123456/1234567890"

    private fun resolve(
        debug: Boolean,
        requested: AdsMode,
        appId: String,
        unitId: String,
        inManifest: Boolean = true,
    ) = AdsModeResolver.resolve(debug, requested, appId, unitId, inManifest)

    // --- demo id recognition -------------------------------------------------

    @Test
    fun `demo app id is recognised`() {
        assertTrue(AdsModeResolver.isDemoId(demoApp))
    }

    @Test
    fun `demo banner unit is recognised`() {
        assertTrue(AdsModeResolver.isDemoId(demoUnit))
    }

    @Test
    fun `real id is not a demo id`() {
        assertFalse(AdsModeResolver.isDemoId(realApp))
    }

    @Test
    fun `blank id is not a demo id`() {
        assertFalse(AdsModeResolver.isDemoId(""))
    }

    // --- debug build ---------------------------------------------------------

    @Test
    fun `debug off stays off`() {
        assertEquals(AdsMode.OFF, resolve(true, AdsMode.OFF, demoApp, demoUnit))
    }

    @Test
    fun `debug test uses test`() {
        assertEquals(AdsMode.TEST, resolve(true, AdsMode.TEST, demoApp, demoUnit))
    }

    @Test
    fun `debug asking for live with real ids still resolves to test`() {
        assertEquals(AdsMode.TEST, resolve(true, AdsMode.LIVE, realApp, realUnit))
    }

    @Test
    fun `debug asking for live with demo ids resolves to test`() {
        assertEquals(AdsMode.TEST, resolve(true, AdsMode.LIVE, demoApp, demoUnit))
    }

    // --- release build -------------------------------------------------------

    @Test
    fun `release off stays off`() {
        assertEquals(AdsMode.OFF, resolve(false, AdsMode.OFF, realApp, realUnit))
    }

    @Test
    fun `release test is refused`() {
        assertEquals(AdsMode.OFF, resolve(false, AdsMode.TEST, demoApp, demoUnit))
    }

    @Test
    fun `release live with demo ids is refused`() {
        assertEquals(AdsMode.OFF, resolve(false, AdsMode.LIVE, demoApp, demoUnit))
    }

    @Test
    fun `release live with mixed ids is refused`() {
        assertEquals(AdsMode.OFF, resolve(false, AdsMode.LIVE, realApp, demoUnit))
    }

    @Test
    fun `release live with real ids is allowed`() {
        assertEquals(AdsMode.LIVE, resolve(false, AdsMode.LIVE, realApp, realUnit))
    }

    // --- missing configuration ----------------------------------------------

    @Test
    fun `missing unit id fails closed`() {
        assertEquals(AdsMode.OFF, resolve(true, AdsMode.TEST, demoApp, ""))
    }

    @Test
    fun `missing app id fails closed`() {
        assertEquals(AdsMode.OFF, resolve(true, AdsMode.TEST, "", demoUnit))
    }

    @Test
    fun `app id absent from the manifest fails closed`() {
        assertEquals(AdsMode.OFF, resolve(true, AdsMode.TEST, demoApp, demoUnit, inManifest = false))
    }
}
