package com.skplayer.demo42

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regressions for the corrections made after the design audit (P1-1, P1-2, P2-1, P2-2, P2-3,
 * plus the subtitle anchor). These are the defects that were measured on the device; each one
 * gets a test here so it cannot silently come back.
 */
class AuditRegressionTest {

    private val dp = 2.625f          // 420 dpi
    private val width = 1920f        // landscape frame

    // ---- P1-1 / P2-1: every toolbar action must be a 48 dp target -------------
    @Test
    fun toolbarActionsAreAtLeast48dp() {
        val lay = toolbarLayout(width, 56f * dp, dp, actions = 4)
        assertEquals(48f * dp, lay.actionWidthPx, 0.01f)
        assertEquals(48f * dp, lay.overflowHitWidthPx, 0.01f)
        // the visual box is the target here: no invisible overlap, no 40 dp slot
        assertEquals(48f * dp, lay.overflowVisualWidthPx, 0.01f)
        assertTrue("action target below 48 dp", lay.actionWidthPx >= 48f * dp)
        assertTrue("overflow target below 48 dp", lay.overflowHitWidthPx >= 48f * dp)
    }

    @Test
    fun toolbarFitsInsideTheFrame() {
        val back = 56f * dp
        val lay = toolbarLayout(width, back, dp, actions = 4)
        assertEquals(width, lay.overflowVisualStartPx + lay.overflowVisualWidthPx, 0.01f)
        assertEquals(width, lay.overflowHitStartPx + lay.overflowHitWidthPx, 0.01f)
        assertEquals(lay.overflowHitStartPx, lay.overflowVisualStartPx, 0.01f)
        assertTrue("actions start before the back button", lay.actionsStartPx >= back)
        // the four actions end exactly where the overflow's visual box starts
        assertEquals(lay.overflowVisualStartPx, lay.actionsStartPx + 4 * lay.actionWidthPx, 0.01f)
        // no overlap: the hit box starts exactly where the last action ends
        assertEquals(lay.overflowHitStartPx, lay.actionsStartPx + 4 * lay.actionWidthPx, 0.01f)
    }

    @Test
    fun narrowFrameKeepsTheTitleColumnPositive() {
        val lay = toolbarLayout(800f, 56f * dp, dp, actions = 4)
        assertTrue("title column went negative", lay.actionsStartPx >= 56f * dp)
    }

    @Test
    fun portraitRowUsesTwoActions() {
        val lay = toolbarLayout(1080f, 56f * dp, dp, actions = 2)
        assertEquals(48f * dp, lay.actionWidthPx, 0.01f)
        assertEquals(1080f, lay.overflowVisualStartPx + lay.overflowVisualWidthPx, 0.01f)
    }

    // ---- P2-2: never claim hardware when the runtime picked software ----------
    @Test
    fun softwareDecodersAreClassifiedAsSoftware() {
        assertEquals(DecoderInfo.Kind.SOFTWARE, DecoderInfo.classify("OMX.google.h264.decoder"))
        assertEquals(DecoderInfo.Kind.SOFTWARE, DecoderInfo.classify("c2.android.avc.decoder"))
        assertEquals(DecoderInfo.Kind.SOFTWARE, DecoderInfo.classify("OMX.something.sw.h264"))
    }

    @Test
    fun vendorDecodersAreClassifiedAsHardware() {
        assertEquals(DecoderInfo.Kind.HARDWARE, DecoderInfo.classify("c2.qti.avc.decoder"))
        assertEquals(DecoderInfo.Kind.HARDWARE, DecoderInfo.classify("OMX.qcom.video.decoder.avc"))
    }

    @Test
    fun unknownAndMissingDecodersAreNotClaimedAsHardware() {
        assertEquals(DecoderInfo.Kind.UNKNOWN, DecoderInfo.classify(null))
        assertEquals(DecoderInfo.Kind.UNKNOWN, DecoderInfo.classify(""))
        assertEquals(DecoderInfo.Kind.UNKNOWN, DecoderInfo.classify("some.vendor.decoder"))
    }

    // ---- subtitle anchor: the reference box ends 21 px (8 dp) inside the band --
    @Test
    fun subtitleLandsOnTheReferenceLine() {
        // 1080 px frame, chrome top at 702 px, 8 dp overlap -> 0.33 fraction, box bottom 723
        val overlap = 8f * dp
        val fraction = PlayerMath.subtitlePadFraction(1080f, 702f, overlap, 1080f)
        assertEquals(0.33f, fraction, 0.005f)
        val boxBottom = 1080f - fraction * 1080f
        assertEquals(723f, boxBottom, 1f)
    }

    @Test
    fun subtitleFractionIsClampedAndSafe() {
        assertEquals(0f, PlayerMath.subtitlePadFraction(1080f, 2000f, 0f, 1080f), 0.001f)
        assertEquals(0f, PlayerMath.subtitlePadFraction(1080f, 0f, 0f, 0f), 0.001f)
        assertTrue(PlayerMath.subtitlePadFraction(1080f, 0f, 0f, 1080f) <= 0.6f)
    }

    // ---- seek row: the bar sits between the two timestamp boxes ----------------
    @Test
    fun seekBarMatchesTheMeasuredBounds() {
        val bounds = PlayerMath.seekBarBounds(width, 8f * dp, 45.7f * dp)
        assertEquals(141f, bounds.start, 1f)
        assertEquals(1779f, bounds.endInclusive, 1f)
    }

    // ---- P3-2 / tokens: one scrim family, ordered top -> bottom ----------------
    @Test
    fun scrimsAreOrderedAndOpaqueEnoughAtTheBottom() {
        val top = Tokens.ScrimTop.alpha
        val mid = Tokens.ScrimMid.alpha
        val bottom = Tokens.ScrimBottom.alpha
        // the top band fades 20 % -> 14 % and the bottom band 14 % -> 38 %
        assertTrue("scrims are not ordered", mid < top && top < bottom)
        assertEquals(0.20f, top, 0.01f)
        assertEquals(0.14f, mid, 0.01f)
        assertEquals(0.38f, bottom, 0.01f)
    }

    @Test
    fun panelAlphasStayInRange() {
        listOf(Tokens.DrawerPanel, Tokens.DrawerScrim, Tokens.DialogScrim, Tokens.HudSurface,
               Tokens.HudCard, Tokens.RippleDisc, Tokens.UnlockChip, Tokens.Toast).forEach {
            assertTrue("alpha out of range: $it", it > 0f && it <= 1f)
        }
    }

    // ---- P2-3: dialog labels are readable at distance -------------------------
    @Test
    fun dialogTypeIsAtLeastFourteenSp() {
        assertTrue("dialog row label too small", Tokens.DialogRowLabelSp >= 14f)
        assertTrue("dialog title not above the row label", Tokens.DialogTitleSp > Tokens.DialogRowLabelSp)
    }
}
