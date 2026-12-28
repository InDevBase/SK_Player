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

    @Test
    fun transportLayoutFitsAllSixControlsWithoutClippingOrOverlap() {
        val widths = listOf(320f, 360f, 390f, 411f, 640f, 800f)
        for (w in widths) {
            val g = com.skplayer.app.ui.player4.TransportLayout.compute(
                width = w,
                slot = 56f,
                lockW = 54f,
                edge = 9.1f,
                showSeekPair = true,
            )
            assertTrue("w=$w: lockEnd <= prevStart", g.lockEnd <= g.prevStart + 0.01f)
            assertTrue("w=$w: prevEnd <= playStart", g.prevEnd <= g.playStart + 0.01f)
            assertTrue("w=$w: playEnd <= nextStart", g.playEnd <= g.nextStart + 0.01f)
            assertTrue("w=$w: nextEnd <= rewStart", g.nextEnd <= g.rewStart + 0.01f)
            assertTrue("w=$w: rewEnd <= fwdStart", g.rewEnd <= g.fwdStart + 0.01f)
            assertTrue(
                "w=$w: fwdEnd (${g.fwdEnd}) must fit inside width (${w - 9.1f})",
                g.fwdEnd <= w - 9.1f + 0.05f,
            )
            assertTrue("w=$w: slotW (${g.slotW}) >= 48", g.slotW >= 48f - 0.01f)
            assertTrue("w=$w: seekBtnW (${g.seekBtnW}) >= 48", g.seekBtnW >= 48f - 0.01f)
            assertTrue("w=$w: lockBtnW (${g.lockBtnW}) >= 48", g.lockBtnW >= 48f - 0.01f)
        }
    }

    @Test
    fun seekBarAccessibilityResolvesMillisecondsAndRejectsUnknownDuration() {
        assertEquals(null, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(5000f, 0L))
        assertEquals(null, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(5000f, -1L))
        assertEquals(null, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(Float.NaN, 60_000L))
        assertEquals(0L, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(-500f, 60_000L))
        assertEquals(30_000L, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(30_000f, 60_000L))
        assertEquals(60_000L, com.skplayer.app.ui.player4.SeekBarAccessibility.resolveTargetMs(99_000f, 60_000L))
    }

    @Test
    fun notificationServicePolicyStopsWhenEngineMissingOrEmptyStickyRestart() {
        val policy = com.skplayer.app.ui.player4.NotificationServicePolicy
        // No live engine -> always stop regardless of intent/media
        assertTrue(policy.shouldStopWithoutWork(hasLiveEngine = false, hasIntent = false, hasMedia = false))
        assertTrue(policy.shouldStopWithoutWork(hasLiveEngine = false, hasIntent = true, hasMedia = false))
        assertTrue(policy.shouldStopWithoutWork(hasLiveEngine = false, hasIntent = true, hasMedia = true))
        // Live engine but null sticky restart with no media -> stop
        assertTrue(policy.shouldStopWithoutWork(hasLiveEngine = true, hasIntent = false, hasMedia = false))
        // Live engine with either explicit intent or active media -> keep running
        assertFalse(policy.shouldStopWithoutWork(hasLiveEngine = true, hasIntent = true, hasMedia = false))
        assertFalse(policy.shouldStopWithoutWork(hasLiveEngine = true, hasIntent = false, hasMedia = true))
        assertFalse(policy.shouldStopWithoutWork(hasLiveEngine = true, hasIntent = true, hasMedia = true))
    }

    @Test
    fun serializedStreamBoostIoPreservesSubmissionOrder() {
        val order = java.util.Collections.synchronizedList(mutableListOf<Int>())
        val f1 = com.skplayer.app.playback.StreamBoostRuntime.submitIo {
            Thread.sleep(20)
            order.add(16)
            16
        }
        val f2 = com.skplayer.app.playback.StreamBoostRuntime.submitIo {
            order.add(32)
            32
        }
        val f3 = com.skplayer.app.playback.StreamBoostRuntime.submitIo {
            order.add(64)
            64
        }
        assertEquals(16, f1.get())
        assertEquals(32, f2.get())
        assertEquals(64, f3.get())
        assertEquals(listOf(16, 32, 64), order)
    }

    @Test
    fun adoptNewIntentPreservesOriginalPlaybackIntent() {
        val policy = com.skplayer.app.ui.player4.Player4MediaPolicy
        assertFalse(policy.shouldReplaceIntentOnNewIntent(adoptRequested = true, adoptedLivePlayback = true))
        assertTrue(policy.shouldReplaceIntentOnNewIntent(adoptRequested = true, adoptedLivePlayback = false))
        assertTrue(policy.shouldReplaceIntentOnNewIntent(adoptRequested = false, adoptedLivePlayback = true))
        assertTrue(policy.shouldReplaceIntentOnNewIntent(adoptRequested = false, adoptedLivePlayback = false))
    }

    @Test
    fun cacheLeaseManagerDefersReleaseWhileBusyAndRebuildsReplacementCache() {
        val manager = com.skplayer.app.playback.CacheLeaseManager<String>()
        val released = mutableListOf<String>()
        val deferredEvicts = mutableListOf<Long>()
        var createdCount = 0

        val lease1 = manager.acquire(
            limitBytes = 64L * 1024 * 1024,
            onRelease = { released += it },
            onDeferredEvict = { deferredEvicts += it },
            open = { "cache-${++createdCount}-$it" },
        )
        assertTrue(lease1 != null)
        assertEquals(1, lease1!!.generation)
        assertEquals(1, manager.activeLeaseCount())

        // While lease1 is actively held, retiring the cache must NOT release it and must defer eviction.
        val retiredResult = manager.retireAndApply(
            limitBytes = 16L * 1024 * 1024,
            limitMiB = 16,
            onRelease = { released += it },
            onEvict = { throw AssertionError("Must not evict while a lease is held") },
        )
        assertEquals(com.skplayer.app.playback.CacheLimitStatus.DEFERRED_ACTIVE, retiredResult.status)
        assertEquals(emptyList<String>(), released)
        assertEquals(1, manager.activeLeaseCount())

        // Clearing while a lease is active must be rejected rather than racing reads/writes.
        assertFalse(
            manager.clearWhenIdle(
                limitBytes = 16L * 1024 * 1024,
                onRelease = { released += it },
                onDeferredEvict = { deferredEvicts += it },
                open = { "cache-${++createdCount}-$it" },
                clearAction = { true },
            ),
        )

        // Concurrent acquire while retired cache is still draining returns null (upstream fallback)
        // instead of opening a second conflicting SimpleCache on the same directory.
        val blockedAcquire = manager.acquire(
            limitBytes = 16L * 1024 * 1024,
            onRelease = { released += it },
            onDeferredEvict = { deferredEvicts += it },
            open = { "cache-${++createdCount}-$it" },
        )
        assertEquals(null, blockedAcquire)

        // Closing lease1 releases the retired cache once and runs the deferred 16 MiB eviction.
        manager.release(lease1, onRelease = { released += it }, onDeferredEvict = { deferredEvicts += it })
        assertEquals(listOf("cache-1-${64L * 1024 * 1024}"), released)
        assertEquals(listOf(16L * 1024 * 1024), deferredEvicts)
        assertEquals(0, manager.activeLeaseCount())

        // Next acquire on an existing runtime seamlessly builds a replacement live cache (gen 2).
        val lease2 = manager.acquire(
            limitBytes = 16L * 1024 * 1024,
            onRelease = { released += it },
            onDeferredEvict = { deferredEvicts += it },
            open = { "cache-${++createdCount}-$it" },
        )
        assertTrue(lease2 != null)
        assertEquals(2, lease2!!.generation)
        assertEquals("cache-2-${16L * 1024 * 1024}", lease2.value)

        // Once lease2 closes, clearWhenIdle succeeds cleanly.
        manager.release(lease2, onRelease = { released += it }, onDeferredEvict = { deferredEvicts += it })
        var clearedTarget: String? = null
        assertTrue(
            manager.clearWhenIdle(
                limitBytes = 16L * 1024 * 1024,
                onRelease = { released += it },
                onDeferredEvict = { deferredEvicts += it },
                open = { "cache-${++createdCount}-$it" },
                clearAction = { clearedTarget = it; true },
            ),
        )
        assertEquals("cache-2-${16L * 1024 * 1024}", clearedTarget)
    }

    @Test
    fun evictDirectoryDistinguishesAppliedPartialAndFailedFeedback() {
        val root = Files.createTempDirectory("sk-cache-feedback").toFile()
        try {
            val now = System.currentTimeMillis()
            val bucket = File(root, "0").apply { mkdirs() }
            val f1 = File(bucket, "a.exo").apply { writeBytes(ByteArray(4096)); setLastModified(now - 20_000L) }
            val f2 = File(bucket, "b.exo").apply { writeBytes(ByteArray(4096)); setLastModified(now - 10_000L) }

            // Partial eviction when deleting f1 fails -> remainingBytes still > limitBytes
            val partial = StreamBoostPolicy.evictDirectoryToLimit(
                root = root,
                limitBytes = 4096L,
                limitMiB = 16,
                deleteFile = { false },
            )
            assertEquals(com.skplayer.app.playback.CacheLimitStatus.PARTIAL_EVICTION, partial.status)
            assertEquals(0L, partial.freedBytes)
            assertTrue(partial.remainingBytes > 4096L)
            assertTrue(StreamBoostPolicy.formatCacheLimitFeedback(partial).contains("could not be evicted"))

            // Clean eviction succeeds
            val applied = StreamBoostPolicy.evictDirectoryToLimit(
                root = root,
                limitBytes = 4096L,
                limitMiB = 16,
                deleteFile = { it.delete() },
            )
            assertEquals(com.skplayer.app.playback.CacheLimitStatus.APPLIED, applied.status)
            assertEquals(4096L, applied.freedBytes)
            assertFalse(f1.exists())
            assertTrue(f2.exists())
            assertTrue(StreamBoostPolicy.formatCacheLimitFeedback(applied).contains("evicted"))

            // Non-directory path -> FAILED
            val failed = StreamBoostPolicy.evictDirectoryToLimit(
                root = f2,
                limitBytes = 4096L,
                limitMiB = 16,
            )
            assertEquals(com.skplayer.app.playback.CacheLimitStatus.FAILED, failed.status)
            assertTrue(StreamBoostPolicy.formatCacheLimitFeedback(failed).contains("Unable to apply"))

            // Deferred status formats distinctly
            val deferred = com.skplayer.app.playback.CacheLimitResult(
                com.skplayer.app.playback.CacheLimitStatus.DEFERRED_ACTIVE,
                limitMiB = 16,
            )
            assertTrue(StreamBoostPolicy.formatCacheLimitFeedback(deferred).contains("once active streaming stops"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun engineRebuildPlanPreservesExactPositionPausedStateAndDoesNotClearResume() {
        val policy = com.skplayer.app.ui.player4.Player4MediaPolicy
        val pausedRebuild = policy.planOpenQueue(
            startMs = 45_000L,
            isEngineRebuild = true,
            rebuildPlayWhenReady = false,
        )
        assertEquals(45_000L, pausedRebuild.startAtMs)
        assertFalse(pausedRebuild.startPlaying)
        assertFalse(pausedRebuild.shouldClearResume)
        assertFalse(pausedRebuild.shouldSeekSavedResume)

        // Rebuilding at 0ms must never wipe saved resume history like an explicit "Play from beginning".
        val zeroRebuild = policy.planOpenQueue(
            startMs = 0L,
            isEngineRebuild = true,
            rebuildPlayWhenReady = true,
        )
        assertEquals(0L, zeroRebuild.startAtMs)
        assertTrue(zeroRebuild.startPlaying)
        assertFalse(zeroRebuild.shouldClearResume)

        // Explicit non-rebuild launches preserve existing StartPolicy semantics.
        val fromBeginning = policy.planOpenQueue(
            startMs = 0L,
            isEngineRebuild = false,
            rebuildPlayWhenReady = false,
        )
        assertTrue(fromBeginning.shouldClearResume)
        assertTrue(fromBeginning.startPlaying)

        val resumeLaunch = policy.planOpenQueue(
            startMs = -1L,
            isEngineRebuild = false,
            rebuildPlayWhenReady = false,
        )
        assertTrue(resumeLaunch.shouldSeekSavedResume)
        assertTrue(resumeLaunch.startPlaying)
    }

    @Test
    fun playbackHistoryMigrationNeverDeletesLegacyWhenUnifiedCommitFails() {
        var cleanupCalled = false
        val failed = com.skplayer.app.data.ResumeMigration.runSafeMigration(
            hasPendingWrites = true,
            commitUnified = { false },
            commitLegacyCleanup = { cleanupCalled = true; true },
        )
        assertFalse(failed)
        assertFalse("Legacy keys must NEVER be deleted when unified commit fails", cleanupCalled)

        val retryable = com.skplayer.app.data.ResumeMigration.runSafeMigration(
            hasPendingWrites = true,
            commitUnified = { true },
            commitLegacyCleanup = { false },
        )
        assertFalse(retryable)

        val order = mutableListOf<String>()
        val succeeded = com.skplayer.app.data.ResumeMigration.runSafeMigration(
            hasPendingWrites = true,
            commitUnified = { order += "unified"; true },
            commitLegacyCleanup = { order += "legacy"; true },
        )
        assertTrue(succeeded)
        assertEquals(listOf("unified", "legacy"), order)
    }

    @Test
    fun seekStepPresentationMatchesIconKindAndLabelsForAllSupportedSteps() {
        val p = com.skplayer.app.ui.player4.SeekStepPresentation
        assertEquals(com.skplayer.app.ui.player4.SeekStepIconKind.STEP_5, p.iconKind(5))
        assertEquals("Rewind 5 seconds", p.rewindLabel(5))
        assertEquals("Forward 5 seconds", p.forwardLabel(5))

        assertEquals(com.skplayer.app.ui.player4.SeekStepIconKind.STEP_10, p.iconKind(10))
        assertEquals("Rewind 10 seconds", p.rewindLabel(10))
        assertEquals("Forward 10 seconds", p.forwardLabel(10))

        assertEquals(com.skplayer.app.ui.player4.SeekStepIconKind.GENERIC, p.iconKind(15))
        assertEquals("Rewind 15 seconds", p.rewindLabel(15))
        assertEquals("Forward 15 seconds", p.forwardLabel(15))

        assertEquals(com.skplayer.app.ui.player4.SeekStepIconKind.STEP_30, p.iconKind(30))
        assertEquals("Rewind 30 seconds", p.rewindLabel(30))
        assertEquals("Forward 30 seconds", p.forwardLabel(30))
    }
}
