package com.skplayer.app

import androidx.compose.ui.graphics.Color
import com.skplayer.app.monetization.Entitlement
import com.skplayer.app.monetization.EntitlementPolicy
import com.skplayer.app.monetization.PremiumCatalog
import com.skplayer.app.monetization.PremiumFeatureGate
import com.skplayer.app.monetization.PremiumFeaturePrefs
import com.skplayer.app.playback.StreamBoostPolicy
import com.skplayer.app.ui.b2.B2Palettes
import com.skplayer.app.ui.b2.b2Colors
import com.skplayer.app.ui.b2.b2EffectivePalette
import com.skplayer.app.ui.player4.Player4Palette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Traceability regression tests for the Premium hardening audit:
 * allocator/cache bounds, theme consistency + preview, refund/account switch, free defaults.
 */
class PremiumHardeningTest {

    // ---- theme consistency and preview ---------------------------------------------------

    @Test
    fun premiumPalettesFallBackToTheFreeDefaultWithoutPremium() {
        B2Palettes.filter { it.premium }.forEach { palette ->
            assertEquals("b2", b2EffectivePalette(palette.id, premiumActive = false).id)
            assertEquals(palette.id, b2EffectivePalette(palette.id, premiumActive = true).id)
        }
        // Free palettes are never gated. Emerald was free in the shipped preview line.
        listOf("b2", "violet", "amber", "emerald").forEach { id ->
            assertEquals(id, b2EffectivePalette(id, premiumActive = false).id)
            assertEquals(id, b2EffectivePalette(id, premiumActive = true).id)
        }
    }

    @Test
    fun paletteDarkSurfaceOverridesReachTheThemeColors() {
        val midnight = b2Colors(false, "midnight")
        assertEquals(Color(0xFF000000), midnight.bg)
        assertEquals(Color(0xFF08090A), midnight.surface)
        assertEquals(Color(0xFF141619), midnight.surface2)

        val obsidian = b2Colors(false, "obsidian")
        assertEquals(Color(0xFF050505), obsidian.bg)
        assertEquals(Color(0xFFE7B65A), obsidian.accent)

        // A palette without overrides keeps the approved dark defaults.
        val b2 = b2Colors(false, "b2")
        assertEquals(Color(0xFF101418), b2.bg)
        assertEquals(Color(0xFF171C21), b2.surface)
    }

    @Test
    fun playerControlsAndDialogsFollowTheSameEffectivePaletteAsTheShell() {
        try {
            Player4Palette.applyPalette("obsidian", premiumActive = false)
            // Without Premium the shell is B2 Blue, so the player must be B2 Blue too.
            val shell = b2Colors(false, b2EffectivePalette("obsidian", false).id)
            assertEquals(shell.bg, Player4Palette.navy)
            assertEquals(shell.accent, Player4Palette.cyan)
            assertEquals(shell.text, Player4Palette.text)

            Player4Palette.applyPalette("obsidian", premiumActive = true)
            val premiumShell = b2Colors(false, "obsidian")
            assertEquals(premiumShell.bg, Player4Palette.navy)
            assertEquals(premiumShell.accent, Player4Palette.cyan)
            assertEquals(premiumShell.surface2, Player4Palette.panel2)
        } finally {
            Player4Palette.applyPalette("b2", premiumActive = false)
        }
    }

    @Test
    fun everyFreeAndPremiumPaletteKeepsTextAdherenceToAaInDarkMode() {
        fun argb(color: Color): Long {
            fun ch(v: Float): Long = Math.round(v.coerceIn(0f, 1f) * 255f).toLong()
            return (0xFFL shl 24) or (ch(color.red) shl 16) or (ch(color.green) shl 8) or ch(color.blue)
        }
        B2Palettes.forEach { palette ->
            val dark = b2Colors(false, palette.id)
            val bg = argb(dark.bg)
            val aa = com.skplayer.app.ui.theme.Contrast.AA_NORMAL
            assertTrue(
                "${palette.id}: text contrast ${com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.text), bg)} < $aa",
                com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.text), bg) >= aa,
            )
            assertTrue(
                "${palette.id}: muted contrast ${com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.muted), bg)} < $aa",
                com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.muted), bg) >= aa,
            )
            assertTrue(
                "${palette.id}: accent contrast ${com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.accent), bg)} < $aa",
                com.skplayer.app.ui.theme.Contrast.ratioOn(argb(dark.accent), bg) >= aa,
            )
        }
    }

    @Test
    fun everyPremiumPaletteIsAdvertisedByThePremiumCatalog() {
        val checks = mapOf(
            "signature" to "Emerald Signature theme",
            "midnight" to "Midnight AMOLED",
            "royal" to "Royal Sapphire",
            "obsidian" to "Obsidian Gold",
        )
        val titles = PremiumCatalog.benefits.map { it.first }
        B2Palettes.filter { it.premium }.forEach { palette ->
            val benefit = checks[palette.id]
            assertTrue("premium palette ${palette.id} has no catalog entry", benefit != null)
            assertTrue("catalog is missing $benefit", titles.contains(benefit))
        }
        assertEquals(checks.size, B2Palettes.count { it.premium })
    }

    // ---- cache size changes and eviction --------------------------------------------------

    @Test
    fun cacheBoundsMatchTheSelectableLimits() {
        assertEquals(64L * 1024 * 1024, StreamBoostPolicy.CACHE_MAX_BYTES)
        assertEquals(32L * 1024 * 1024, StreamBoostPolicy.CACHE_MIN_BYTES)
        assertEquals(256L * 1024 * 1024, StreamBoostPolicy.CACHE_HARD_MAX_BYTES)
        assertTrue(PremiumFeaturePrefs.CACHE_LIMIT_MB.all {
            it * 1024L * 1024L in StreamBoostPolicy.CACHE_MIN_BYTES..StreamBoostPolicy.CACHE_HARD_MAX_BYTES
        })
    }

    @Test
    fun loweringTheCacheLimitEvictsTheOldestFilesFirst() {
        val now = System.currentTimeMillis()
        val files = (0 until 4).map { i ->
            File.createTempFile("sk-cache-$i", ".bin").apply {
                writeBytes(ByteArray(1024))
                setLastModified(now - (4 - i) * 60_000L)
                deleteOnExit()
            }
        }
        val total = files.sumOf { it.length() }
        assertEquals(4096L, total)

        // Fits: nothing is deleted.
        assertTrue(StreamBoostPolicy.evictionOrder(files, total, 4096).isEmpty())

        // Half the limit: the two oldest files go first.
        val doomed = StreamBoostPolicy.evictionOrder(files, total, 2048)
        assertEquals(listOf(files[0], files[1]), doomed)

        // Zero limit: everything is deleted oldest first.
        assertEquals(files, StreamBoostPolicy.evictionOrder(files, total, 0))
    }

    // ---- refund / account switch / free preservation --------------------------------------

    private val product = PremiumCatalog.PRODUCT_ID
    private val cachedActive = com.skplayer.app.monetization.CachedEntitlement(
        Entitlement.ACTIVE, product, "hash", 1L,
    )

    @Test
    fun accountSwitchToAnAccountOwningAnotherProductRevokesTheCachedGrant() {
        val other = com.skplayer.app.monetization.PurchaseRecord(
            "some_other_product", "tok", com.skplayer.app.monetization.PurchaseState.PURCHASED, true, true,
        )
        val out = EntitlementPolicy.evaluate(product, listOf(other), cachedActive, true, true)
        assertEquals(Entitlement.REVOKED, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun refundedAccountWithNoPurchasesRevokesAndIsNotGranted() {
        val out = EntitlementPolicy.evaluate(product, emptyList(), cachedActive, true, true)
        assertEquals(Entitlement.REVOKED, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun aRevokedGrantCannotResurrectFromACacheOnlyOfflineRead() {
        // Once revoked the cache is cleared by the manager; with no cache offline is UNKNOWN.
        val out = EntitlementPolicy.evaluate(product, null, null, playReachable = false, cacheVerified = false)
        assertEquals(Entitlement.UNKNOWN, out.entitlement)
        assertFalse(out.isPremium)
    }

    @Test
    fun premiumToolsUseFreeDefaultsWhenNotPremium() {
        assertTrue(PremiumFeatureGate.gestureSeekStep(30, premium = false) == 10)
        assertTrue(PremiumFeatureGate.gestureSeekStep(30, premium = true) == 30)
        assertTrue(PremiumFeatureGate.gestureSeekStep(7, premium = true) == 10)
        assertTrue(PremiumFeatureGate.gestureHoldSpeed(3f, premium = false) == 2f)
        assertTrue(PremiumFeatureGate.gestureHoldSpeed(3f, premium = true) == 3f)
        assertTrue(PremiumFeatureGate.doubleTapSeek(false, premium = false))
        assertFalse(PremiumFeatureGate.doubleTapSeek(false, premium = true))
        assertTrue(PremiumFeatureGate.swipeLevels(false, premium = false))
        assertEquals(64, PremiumFeatureGate.cacheLimitMb(256, premium = false))
        assertEquals(256, PremiumFeatureGate.cacheLimitMb(256, premium = true))
        assertEquals("classic", PremiumFeatureGate.iconVariant("gold", premium = false))
        assertEquals("gold", PremiumFeatureGate.iconVariant("gold", premium = true))
    }

    @Test
    fun playerMaterialColorSchemeFollowsActivePaletteDynamically() {
        try {
            Player4Palette.applyPalette("midnight", premiumActive = true)
            val midnightScheme = Player4Palette.colorScheme()
            val midnightColors = b2Colors(false, "midnight")
            assertEquals(midnightColors.accent, midnightScheme.primary)
            assertEquals(midnightColors.onAccent, midnightScheme.onPrimary)
            assertEquals(midnightColors.bg, midnightScheme.background)
            assertEquals(midnightColors.surface, midnightScheme.surface)

            Player4Palette.applyPalette("midnight", premiumActive = false)
            val fallbackScheme = Player4Palette.colorScheme()
            val b2 = b2Colors(false, "b2")
            assertEquals(b2.accent, fallbackScheme.primary)
            assertEquals(b2.bg, fallbackScheme.background)
        } finally {
            Player4Palette.applyPalette("b2", premiumActive = false)
        }
    }

    @Test
    fun nestedSimpleCacheEvictionPreservesMetadataAndEvictsOldestSpans() {
        val root = java.nio.file.Files.createTempDirectory("sk-simplecache-test").toFile()
        try {
            val now = System.currentTimeMillis()
            val uid = File(root, "uid").apply { writeBytes(ByteArray(16)); setLastModified(now - 600_000L) }
            val index = File(root, "cached_content_index.exi").apply { writeBytes(ByteArray(64)); setLastModified(now - 500_000L) }
            val bucket0 = File(root, "0").apply { mkdirs() }
            val bucket1 = File(root, "1").apply { mkdirs() }
            val spanOld = File(bucket0, "1.0.100.v3.exo").apply { writeBytes(ByteArray(2048)); setLastModified(now - 300_000L) }
            val spanMid = File(bucket1, "2.0.200.v3.exo").apply { writeBytes(ByteArray(2048)); setLastModified(now - 200_000L) }
            val spanNew = File(bucket0, "3.0.300.v3.exo").apply { writeBytes(ByteArray(2048)); setLastModified(now - 100_000L) }

            val allFiles = root.walkTopDown().filter { it.isFile }.toList()
            val total = allFiles.sumOf { it.length() }
            val doomed = StreamBoostPolicy.evictionOrder(allFiles, total, limitBytes = 2500L)

            assertFalse("uid metadata must not be evicted", doomed.contains(uid))
            assertFalse("index metadata must not be evicted", doomed.contains(index))
            assertEquals(listOf(spanOld, spanMid), doomed)
            assertTrue(StreamBoostPolicy.isCacheMetadataFile("uid"))
            assertTrue(StreamBoostPolicy.isCacheMetadataFile("cached_content_index.exi"))
            assertFalse(StreamBoostPolicy.isCacheMetadataFile("1.0.100.v3.exo"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun appIconAliasComponentClassAlwaysUsesManifestNamespace() {
        PremiumFeaturePrefs.APP_ICON_VARIANTS.values.forEach { alias ->
            assertEquals(
                "com.skplayer.app.$alias",
                com.skplayer.app.monetization.AppIconManager.componentClassName(alias),
            )
        }
    }

    @Test
    fun adaptiveLoadControlSharesSingleAllocatorAndResetsOnStopAndRelease() {
        val control = com.skplayer.app.playback.AdaptiveLoadControl()
        val allocator = control.allocator
        val allocation = allocator.allocate()
        assertTrue(allocator.totalBytesAllocated > 0)
        // Releasing the allocation + stopping/releasing the LoadControl must leave 0 bytes pinned.
        allocator.release(allocation)
        control.onStopped(androidx.media3.exoplayer.analytics.PlayerId.UNSET)
        assertEquals(0, allocator.totalBytesAllocated)
        control.onReleased(androidx.media3.exoplayer.analytics.PlayerId.UNSET)
        assertEquals(0, allocator.totalBytesAllocated)
    }
}
