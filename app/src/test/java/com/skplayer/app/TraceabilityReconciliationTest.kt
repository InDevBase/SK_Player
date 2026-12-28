package com.skplayer.app

import androidx.compose.ui.graphics.Color
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import com.skplayer.app.playback.AdaptiveLoadControl
import com.skplayer.app.playback.StreamBoostPolicy
import com.skplayer.app.ui.b2.B2Palettes
import com.skplayer.app.ui.b2.accessiblePalette
import com.skplayer.app.ui.b2.b2Colors
import com.skplayer.app.ui.player4.Player4Palette
import com.skplayer.app.ui.theme.Contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Targeted regression tests for the verified traceability fixes ported onto 01dbab4:
 * - TA-01 / TA-13: single shared DefaultAllocator in AdaptiveLoadControl
 * - TA-04 / TA-15: player chrome and Material3 colorScheme follow active B2 palette
 * - TA-06 / TA-14: nested SimpleCache eviction preserves metadata and evicts oldest spans first
 */
class TraceabilityReconciliationTest {

    @Test
    @UnstableApi
    fun adaptiveLoadControlSharesSingleAllocatorAndResetsOnStopAndRelease() {
        val control = AdaptiveLoadControl()
        val allocator = control.allocator
        val allocation = allocator.allocate()
        assertTrue(allocator.totalBytesAllocated > 0)
        allocator.release(allocation)
        control.onStopped(PlayerId.UNSET)
        assertEquals(0, allocator.totalBytesAllocated)
        control.onReleased(PlayerId.UNSET)
        assertEquals(0, allocator.totalBytesAllocated)
    }

    @Test
    fun playerControlsAndColorSchemeFollowEffectivePalette() {
        try {
            Player4Palette.applyPalette("amoled", premiumActive = false)
            val fallback = b2Colors(false, accessiblePalette("amoled", false).id)
            assertEquals(fallback.bg, Player4Palette.navy)
            assertEquals(fallback.accent, Player4Palette.cyan)
            assertEquals(fallback.accent, Player4Palette.colorScheme().primary)
            assertEquals(fallback.bg, Player4Palette.colorScheme().background)

            Player4Palette.applyPalette("amoled", premiumActive = true)
            val amoled = b2Colors(false, "amoled")
            assertEquals(amoled.bg, Player4Palette.navy)
            assertEquals(amoled.accent, Player4Palette.cyan)
            assertEquals(amoled.onAccent, Player4Palette.colorScheme().onPrimary)
            assertEquals(amoled.bg, Player4Palette.colorScheme().background)
        } finally {
            Player4Palette.applyPalette("b2", premiumActive = false)
        }
    }

    @Test
    fun everyFreeAndPremiumPaletteKeepsAaContrastInDarkMode() {
        fun argb(color: Color): Long {
            fun ch(v: Float): Long = Math.round(v.coerceIn(0f, 1f) * 255f).toLong()
            return (0xFFL shl 24) or (ch(color.red) shl 16) or (ch(color.green) shl 8) or ch(color.blue)
        }
        B2Palettes.forEach { palette ->
            val dark = b2Colors(false, palette.id)
            val bg = argb(dark.bg)
            val aa = Contrast.AA_NORMAL
            assertTrue("${palette.id} text contrast < AA", Contrast.ratioOn(argb(dark.text), bg) >= aa)
            assertTrue("${palette.id} muted contrast < AA", Contrast.ratioOn(argb(dark.muted), bg) >= aa)
            assertTrue("${palette.id} accent contrast < AA", Contrast.ratioOn(argb(dark.accent), bg) >= aa)
        }
    }

    @Test
    fun cacheBoundsAndNestedSimpleCacheEvictionPreserveMetadata() {
        assertEquals(16L * 1024 * 1024, StreamBoostPolicy.CACHE_MIN_BYTES)
        assertEquals(64L * 1024 * 1024, StreamBoostPolicy.CACHE_MAX_BYTES)

        val root = Files.createTempDirectory("sk-simplecache-reconcile").toFile()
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
    fun holdSpeedPillFormatsActiveMultiplierAccurately() {
        assertEquals("2× speed", com.skplayer.app.ui.player4.formatHoldSpeedLabel(2f))
        assertEquals("1.5× speed", com.skplayer.app.ui.player4.formatHoldSpeedLabel(1.5f))
        assertEquals("1.25× speed", com.skplayer.app.ui.player4.formatHoldSpeedLabel(1.25f))
    }
}
