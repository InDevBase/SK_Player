package com.skplayer.app.ui.player4

import androidx.compose.ui.graphics.Color
import com.skplayer.app.ui.b2.B2Palettes
import com.skplayer.app.ui.b2.b2Colors
import com.skplayer.app.ui.theme.Contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying the three-style presentation architecture, Premium entitlement gating,
 * free-user preview safety, expiry/revocation fallback to Professional Power, palette-aware
 * surfaces, and responsive layout breakpoints.
 */
class PlayerStylePolicyTest {

    @Test
    fun professionalPowerIsFreeAndDefaultWhileModernAndMinimalRequirePremium() {
        assertEquals(PlayerStyle.POWER_PLAYER, PlayerStyle.DEFAULT)
        assertFalse(PlayerStyle.POWER_PLAYER.requiresPremium)
        assertTrue(PlayerStyle.PREMIUM_MODERN.requiresPremium)
        assertTrue(PlayerStyle.CINEMATIC_MINIMAL.requiresPremium)

        assertEquals(PlayerStyle.POWER_PLAYER, playerStyleById(null))
        assertEquals(PlayerStyle.POWER_PLAYER, playerStyleById(""))
        assertEquals(PlayerStyle.POWER_PLAYER, playerStyleById("unknown_style"))
        assertEquals(PlayerStyle.POWER_PLAYER, playerStyleById("power_player"))
        assertEquals(PlayerStyle.PREMIUM_MODERN, playerStyleById("premium_modern"))
        assertEquals(PlayerStyle.CINEMATIC_MINIMAL, playerStyleById("cinematic_minimal"))
    }

    @Test
    fun entitlementExpiryAndFreeMigrationSafelyFallBackToPowerPlayer() {
        // Active Premium user keeps any chosen style (including legacy saved Cinematic Minimal)
        assertEquals(PlayerStyle.POWER_PLAYER, accessiblePlayerStyle("power_player", true))
        assertEquals(PlayerStyle.PREMIUM_MODERN, accessiblePlayerStyle("premium_modern", true))
        assertEquals(PlayerStyle.CINEMATIC_MINIMAL, accessiblePlayerStyle("cinematic_minimal", true))

        // Free user or expired/revoked Premium immediately falls back to Professional Power
        assertEquals(PlayerStyle.POWER_PLAYER, accessiblePlayerStyle("power_player", false))
        assertEquals(PlayerStyle.POWER_PLAYER, accessiblePlayerStyle("premium_modern", false))
        assertEquals(PlayerStyle.POWER_PLAYER, accessiblePlayerStyle("cinematic_minimal", false))

        // Persistence guard blocks saving Premium styles when not entitled
        assertTrue(canPersistPlayerStyle(PlayerStyle.POWER_PLAYER, false))
        assertFalse(canPersistPlayerStyle(PlayerStyle.PREMIUM_MODERN, false))
        assertFalse(canPersistPlayerStyle(PlayerStyle.CINEMATIC_MINIMAL, false))
        assertTrue(canPersistPlayerStyle(PlayerStyle.PREMIUM_MODERN, true))
        assertTrue(canPersistPlayerStyle(PlayerStyle.CINEMATIC_MINIMAL, true))
    }

    @Test
    fun freeUsersCanPreviewPremiumStylesWithoutGrantingEntitlement() {
        // Free user previewing Premium Modern -> transient preview=true
        val freePreviewModern = resolvePlayerStyle(
            savedId = "power_player",
            previewId = "premium_modern",
            premiumActive = false,
        )
        assertEquals(PlayerStyle.PREMIUM_MODERN, freePreviewModern.style)
        assertTrue(freePreviewModern.isPreview)

        // Free user previewing Cinematic Minimal -> transient preview=true
        val freePreviewMinimal = resolvePlayerStyle(
            savedId = "power_player",
            previewId = "cinematic_minimal",
            premiumActive = false,
        )
        assertEquals(PlayerStyle.CINEMATIC_MINIMAL, freePreviewMinimal.style)
        assertTrue(freePreviewMinimal.isPreview)

        // Free user previewing Power Player -> not a locked preview
        val freePower = resolvePlayerStyle(
            savedId = "power_player",
            previewId = "power_player",
            premiumActive = false,
        )
        assertEquals(PlayerStyle.POWER_PLAYER, freePower.style)
        assertFalse(freePower.isPreview)

        // Without previewId, even if savedId had a Premium style before expiry, falls back cleanly
        val afterExpiry = resolvePlayerStyle(
            savedId = "cinematic_minimal",
            previewId = null,
            premiumActive = false,
        )
        assertEquals(PlayerStyle.POWER_PLAYER, afterExpiry.style)
        assertFalse(afterExpiry.isPreview)

        // Premium user opening with savedId -> never marked as free preview
        val proStyle = resolvePlayerStyle(
            savedId = "cinematic_minimal",
            previewId = null,
            premiumActive = true,
        )
        assertEquals(PlayerStyle.CINEMATIC_MINIMAL, proStyle.style)
        assertFalse(proStyle.isPreview)
    }

    @Test
    fun player4PaletteAppliesStyleAndRevertsOnEntitlementLoss() {
        try {
            Player4Palette.applyStyle("cinematic_minimal", premiumActive = true)
            assertEquals(PlayerStyle.CINEMATIC_MINIMAL, Player4Palette.activeStyle)
            assertFalse(Player4Palette.isPreviewStyle)

            // Entitlement expires -> safe fallback to Professional Power
            Player4Palette.applyStyle("cinematic_minimal", premiumActive = false)
            assertEquals(PlayerStyle.POWER_PLAYER, Player4Palette.activeStyle)
            assertFalse(Player4Palette.isPreviewStyle)

            // Free user transient preview -> shows Premium Modern marked as preview
            Player4Palette.applyStyle("power_player", premiumActive = false, previewStyleId = "premium_modern")
            assertEquals(PlayerStyle.PREMIUM_MODERN, Player4Palette.activeStyle)
            assertTrue(Player4Palette.isPreviewStyle)
        } finally {
            Player4Palette.applyStyle("power_player", premiumActive = false)
        }
    }

    @Test
    fun responsiveBreakpointsClassifyCompactStandardTabletAndSplitPortrait() {
        assertEquals(PlayerViewportClass.COMPACT, PlayerResponsivePolicy.viewportClass(320))
        assertEquals(PlayerViewportClass.COMPACT, PlayerResponsivePolicy.viewportClass(360))
        assertEquals(PlayerViewportClass.STANDARD, PlayerResponsivePolicy.viewportClass(412))
        assertEquals(PlayerViewportClass.TABLET, PlayerResponsivePolicy.viewportClass(600))
        assertEquals(PlayerViewportClass.TABLET, PlayerResponsivePolicy.viewportClass(840))

        // Landscape & tablets use side sheet; portrait phone uses bottom sheet
        assertTrue(PlayerResponsivePolicy.useSideSheet(landscape = true, screenWidthDp = 640))
        assertTrue(PlayerResponsivePolicy.useSideSheet(landscape = false, screenWidthDp = 720))
        assertFalse(PlayerResponsivePolicy.useSideSheet(landscape = false, screenWidthDp = 390))

        // Side sheet width leaves room for video on compact landscape phones
        assertTrue(PlayerResponsivePolicy.sideSheetWidthDp(640) in 300..340)
        assertTrue(PlayerResponsivePolicy.sideSheetWidthDp(900) == 380)

        // Portrait split eligibility: 16:9 horizontal yes, 9:16 vertical no, landscape no
        assertTrue(PlayerResponsivePolicy.isHorizontalVideoInPortrait(false, 1920, 1080))
        assertFalse(PlayerResponsivePolicy.isHorizontalVideoInPortrait(false, 720, 1280))
        assertFalse(PlayerResponsivePolicy.isHorizontalVideoInPortrait(true, 1920, 1080))
    }

    @Test
    fun allEightPalettesPreserveAaContrastAcrossLightAndPaletteAwareDarkSurfaces() {
        fun argb(color: Color): Long {
            fun ch(v: Float): Long = Math.round(v.coerceIn(0f, 1f) * 255f).toLong()
            return (0xFFL shl 24) or (ch(color.red) shl 16) or (ch(color.green) shl 8) or ch(color.blue)
        }
        B2Palettes.forEach { pal ->
            val dark = b2Colors(light = false, paletteId = pal.id)
            assertTrue("${pal.id} dark text on bg", Contrast.ratioOn(argb(dark.text), argb(dark.bg)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} dark text on surface", Contrast.ratioOn(argb(dark.text), argb(dark.surface)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} dark muted on surface", Contrast.ratioOn(argb(dark.muted), argb(dark.surface)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} dark accent on surface", Contrast.ratioOn(argb(dark.accent), argb(dark.surface)) >= Contrast.AA_NORMAL)

            val light = b2Colors(light = true, paletteId = pal.id)
            assertTrue("${pal.id} light text on bg", Contrast.ratioOn(argb(light.text), argb(light.bg)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} light text on surface", Contrast.ratioOn(argb(light.text), argb(light.surface)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} light muted on surface", Contrast.ratioOn(argb(light.muted), argb(light.surface)) >= Contrast.AA_NORMAL)
            assertTrue("${pal.id} light accent on surface", Contrast.ratioOn(argb(light.accent), argb(light.surface)) >= Contrast.AA_NORMAL)
        }
        // AMOLED uses true black bg and neutral charcoal surface (no blue-grey clash)
        val amoled = b2Colors(light = false, paletteId = "amoled")
        assertEquals(Color.Black, amoled.bg)
        val gold = b2Colors(light = false, paletteId = "gold")
        assertTrue("Gold surface must be warm (red >= blue)", gold.surface.red > gold.surface.blue)
    }

    @Test
    fun chromeHitRegistrySupportsMultiSlotActionsAndCleanClear() {
        val reg = ChromeHitRegistry()
        reg.register(ChromeActionId.AUDIO, 20f, 40f, 140f, 88f, slotKey = "TOP_STATUS_AUDIO")
        reg.register(ChromeActionId.AUDIO, 800f, 16f, 860f, 64f, slotKey = "TOP_BTN_AUDIO")
        reg.register(ChromeActionId.SETTINGS, 1080f, 16f, 1140f, 76f)

        assertEquals(ChromeActionId.AUDIO, reg.hitTest(80f, 60f))
        assertEquals(ChromeActionId.AUDIO, reg.hitTest(830f, 40f))
        assertEquals(ChromeActionId.SETTINGS, reg.hitTest(1100f, 40f))
        assertTrue(reg.boundsOf(ChromeActionId.AUDIO) != null)

        reg.clear()
        assertEquals(null, reg.hitTest(80f, 60f))
        assertEquals(null, reg.hitTest(830f, 40f))
    }

    @Test
    fun continueWatchingExcludesHiddenCompletedAndUnderThresholdItems() {
        val candidates = listOf(
            com.skplayer.app.ui.b2.B2LibraryPolicy.ContinueCandidate(1L, "b:1", 30_000L, 120_000L, 1_000L), // valid older
            com.skplayer.app.ui.b2.B2LibraryPolicy.ContinueCandidate(2L, "b:2", 45_000L, 120_000L, 5_000L), // hidden folder -> excluded
            com.skplayer.app.ui.b2.B2LibraryPolicy.ContinueCandidate(3L, "b:1", 2_000L, 120_000L, 4_000L),  // < 5s -> excluded
            com.skplayer.app.ui.b2.B2LibraryPolicy.ContinueCandidate(4L, "b:1", 119_000L, 120_000L, 6_000L), // completed -> excluded
            com.skplayer.app.ui.b2.B2LibraryPolicy.ContinueCandidate(5L, "b:1", 60_000L, 120_000L, 3_000L), // valid newer
        )
        val ids = com.skplayer.app.ui.b2.B2LibraryPolicy.selectContinueWatchingIds(
            candidates = candidates,
            hiddenKeys = setOf("b:2"),
            limit = 5,
        )
        assertEquals(listOf(5L, 1L), ids)
    }
}
