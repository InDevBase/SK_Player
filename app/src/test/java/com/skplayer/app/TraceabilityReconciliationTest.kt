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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

    @Test
    fun cacheRoutingOpenFailureClosesDataSourceBeforeReleasingLease() {
        val manager = com.skplayer.app.playback.CacheLeaseManager<String>()
        val events = mutableListOf<String>()

        val lease = manager.acquire(
            limitBytes = 64L * 1024 * 1024,
            onRelease = { events += "cache-release:$it" },
            onDeferredEvict = { events += "evict:$it" },
            open = { "cache-1" },
        )!!
        // Retire while lease is held so releasing the lease immediately triggers cache release.
        val retire = manager.retireAndApply(
            limitBytes = 16L * 1024 * 1024,
            limitMiB = 16,
            onRelease = { events += "cache-release:$it" },
            onEvict = { throw AssertionError("Deferred while lease held") },
        )
        assertEquals(com.skplayer.app.playback.CacheLimitStatus.DEFERRED_ACTIVE, retire.status)

        // 1. open() throws -> close() MUST run strictly before lease release & cache release.
        var caught: java.io.IOException? = null
        try {
            com.skplayer.app.playback.LeaseOpenGuard.openOrCloseBeforeRelease<Long>(
                open = {
                    events += "open-fail"
                    throw java.io.IOException("injected open failure")
                },
                close = { events += "datasource-close" },
                releaseLease = {
                    events += "lease-release"
                    manager.release(
                        lease,
                        onRelease = { events += "cache-release:$it" },
                        onDeferredEvict = { events += "evict:$it" },
                    )
                },
            )
        } catch (e: java.io.IOException) {
            caught = e
        }
        assertEquals("injected open failure", caught?.message)
        assertEquals(0, manager.activeLeaseCount())
        assertEquals(
            listOf("open-fail", "datasource-close", "lease-release", "cache-release:cache-1", "evict:${16L * 1024 * 1024}"),
            events,
        )

        // 2. open() throws AND close() ALSO throws -> lease STILL releases and original error wins.
        events.clear()
        val lease2 = manager.acquire(
            limitBytes = 16L * 1024 * 1024,
            onRelease = { events += "cache-release:$it" },
            onDeferredEvict = { events += "evict:$it" },
            open = { "cache-2" },
        )!!
        manager.retireAndApply(
            limitBytes = 16L * 1024 * 1024,
            limitMiB = 16,
            onRelease = { events += "cache-release:$it" },
            onEvict = { throw AssertionError("Deferred while lease2 held") },
        )
        var caught2: java.io.IOException? = null
        try {
            com.skplayer.app.playback.LeaseOpenGuard.openOrCloseBeforeRelease<Long>(
                open = {
                    events += "open-fail-2"
                    throw java.io.IOException("primary open failure")
                },
                close = {
                    events += "datasource-close-throws"
                    throw IllegalStateException("secondary close failure")
                },
                releaseLease = {
                    events += "lease-release-2"
                    manager.release(
                        lease2,
                        onRelease = { events += "cache-release:$it" },
                        onDeferredEvict = { events += "evict:$it" },
                    )
                },
            )
        } catch (e: java.io.IOException) {
            caught2 = e
        }
        assertEquals("primary open failure", caught2?.message)
        assertEquals(0, manager.activeLeaseCount())
        assertEquals(
            listOf("open-fail-2", "datasource-close-throws", "lease-release-2", "cache-release:cache-2", "evict:${16L * 1024 * 1024}"),
            events,
        )
    }

    /**
     * Faithful model of AOSP SharedPreferencesImpl:
     * - `commit()` mutates `memMap` immediately even when disk write fails (`failNextDiskWrite`).
     * - If a subsequent `commit()` writes only values already equal to `memMap`, AOSP sets
     *   `changesMade = false` and skips writing to disk while still returning `true`.
     * - `simulateRestart()` discards `memMap` and reloads from durable `diskMap`.
     */
    private class FakeAospSharedPreferences : android.content.SharedPreferences {
        val diskMap = LinkedHashMap<String, Any?>()
        var memMap = LinkedHashMap<String, Any?>()
        var failNextDiskWrite: Boolean = false
        var diskWriteCount: Int = 0

        fun simulateRestart() {
            memMap = LinkedHashMap(diskMap)
        }

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(memMap)
        override fun getString(key: String?, defValue: String?): String? = (memMap[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (memMap[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (memMap[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (memMap[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (memMap[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (memMap[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = memMap.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private var clearRequested = false
            private val removed = LinkedHashSet<String>()

            override fun putString(key: String?, value: String?) = apply { if (key != null) { removed.remove(key); pending[key] = value } }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { if (key != null) { removed.remove(key); pending[key] = values } }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) { removed.remove(key); pending[key] = value } }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) { removed.remove(key); pending[key] = value } }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) { removed.remove(key); pending[key] = value } }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) { removed.remove(key); pending[key] = value } }
            override fun remove(key: String?) = apply { if (key != null) { pending.remove(key); removed.add(key) } }
            override fun clear() = apply { clearRequested = true; pending.clear(); removed.clear() }

            override fun commit(): Boolean {
                var changesMade = false
                if (clearRequested && memMap.isNotEmpty()) {
                    memMap.clear()
                    changesMade = true
                }
                for (k in removed) {
                    if (memMap.containsKey(k)) {
                        memMap.remove(k)
                        changesMade = true
                    }
                }
                for ((k, v) in pending) {
                    if (!memMap.containsKey(k) || memMap[k] != v) {
                        memMap[k] = v
                        changesMade = true
                    }
                }
                if (!changesMade) return true
                if (failNextDiskWrite) {
                    failNextDiskWrite = false
                    return false
                }
                diskWriteCount++
                diskMap.clear()
                diskMap.putAll(memMap)
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }

    @Test
    fun playbackHistoryFailedCommitRetryAndProcessRestartPreservesRecords() {
        val unified = FakeAospSharedPreferences()
        val legacy = FakeAospSharedPreferences()
        val dirtyKeys = HashSet<String>()
        var txSeq = 0L

        val uri1 = "content://media/external/video/media/101"
        val uri2 = "content://media/external/video/media/202"
        legacy.edit()
            .putLong(com.skplayer.app.data.ResumeMigration.LEGACY_POS_PREFIX + uri1, 42_000L)
            .putLong(com.skplayer.app.data.ResumeMigration.LEGACY_DUR_PREFIX + uri1, 120_000L)
            .putLong(com.skplayer.app.data.ResumeMigration.LEGACY_DUR_PREFIX + uri2, 95_000L)
            .commit()

        // Attempt 1: unified disk write fails, leaving dirty in-memory values in unified.memMap.
        unified.failNextDiskWrite = true
        val attempt1 = com.skplayer.app.data.PlaybackHistory.migrateBetween(unified, legacy, dirtyKeys) { ++txSeq }
        assertFalse("Attempt 1 must report failure", attempt1)
        assertEquals(42_000L, unified.memMap[com.skplayer.app.data.HistoryKeys.key(uri1)])
        assertTrue("Disk must still be empty after failed commit", unified.diskMap.isEmpty())
        assertFalse("Legacy MIGRATED_FLAG must remain false", legacy.getBoolean(com.skplayer.app.data.ResumeMigration.MIGRATED_FLAG, false))
        assertEquals(42_000L, legacy.getLong(com.skplayer.app.data.ResumeMigration.LEGACY_POS_PREFIX + uri1, 0L))

        // Attempt 2: retry in the SAME process (disk now healthy). Must ignore dirty in-memory
        // values, force a real disk flush despite matching memMap values, and only then clean legacy.
        val attempt2 = com.skplayer.app.data.PlaybackHistory.migrateBetween(unified, legacy, dirtyKeys) { ++txSeq }
        assertTrue("Attempt 2 must succeed", attempt2)
        assertTrue("Retry must perform a real disk write", unified.diskWriteCount >= 1)
        assertTrue("Legacy MIGRATED_FLAG should now be true", legacy.getBoolean(com.skplayer.app.data.ResumeMigration.MIGRATED_FLAG, false))
        assertFalse("Legacy raw pos key should now be removed", legacy.contains(com.skplayer.app.data.ResumeMigration.LEGACY_POS_PREFIX + uri1))

        // Process restart: discard all in-memory maps and reload exclusively from durable disk.
        unified.simulateRestart()
        legacy.simulateRestart()
        assertEquals(42_000L, unified.getLong(com.skplayer.app.data.HistoryKeys.key(uri1), 0L))
        assertEquals(120_000L, unified.getLong(com.skplayer.app.data.HistoryKeys.durationKey(uri1), 0L))
        assertEquals(95_000L, unified.getLong(com.skplayer.app.data.HistoryKeys.durationKey(uri2), 0L))
    }

    @Test
    fun evictDirectoryExceeding16MiBReducesBelowLimitAndPreservesMetadata() {
        val root = Files.createTempDirectory("sk-evict-over-16m").toFile()
        try {
            val now = System.currentTimeMillis()
            val uid = File(root, "uid").apply { writeBytes(ByteArray(32)); setLastModified(now - 900_000L) }
            val index = File(root, "cached_content_index.exi").apply { writeBytes(ByteArray(128)); setLastModified(now - 800_000L) }
            val chunkBytes = 5 * 1024 * 1024 // 5 MiB fragments matching Media3 CacheDataSink
            val chunks = (0 until 4).map { i ->
                val bucket = File(root, i.toString()).apply { mkdirs() }
                File(bucket, "$i.0.$chunkBytes.v3.exo").apply {
                    writeBytes(ByteArray(chunkBytes))
                    setLastModified(now - (4 - i) * 60_000L)
                }
            }
            val limit16 = 16L * 1024 * 1024
            val result = StreamBoostPolicy.evictDirectoryToLimit(root, limit16, limitMiB = 16)
            assertEquals(com.skplayer.app.playback.CacheLimitStatus.APPLIED, result.status)
            assertTrue("Expected >= 5 MiB freed, got ${result.freedBytes}", result.freedBytes >= chunkBytes.toLong())
            assertTrue("Expected remaining <= 16 MiB, got ${result.remainingBytes}", result.remainingBytes <= limit16)
            assertTrue("uid metadata must survive", uid.exists())
            assertTrue("index metadata must survive", index.exists())
            assertFalse("oldest 5 MiB span must be evicted", chunks[0].exists())
            assertTrue("newest 5 MiB span must survive", chunks[3].exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun orientationPolicyAdaptsToVideoAspectRespectsManualRotateAndSettingsLock() {
        val policy = com.skplayer.app.ui.player4.Player4MediaPolicy
        val land = com.skplayer.app.ui.player4.Player4MediaPolicy.OrientationDecision.SENSOR_LANDSCAPE
        val port = com.skplayer.app.ui.player4.Player4MediaPolicy.OrientationDecision.SENSOR_PORTRAIT
        val auto = com.skplayer.app.ui.player4.Player4MediaPolicy.OrientationDecision.SENSOR_AUTO

        // Auto mode (0): landscape video -> SENSOR_LANDSCAPE, portrait video -> SENSOR_PORTRAIT
        assertEquals(land, policy.resolveOrientation(0, null, 1920, 1080))
        assertEquals(port, policy.resolveOrientation(0, null, 1080, 1920))
        assertEquals(auto, policy.resolveOrientation(0, null, 1080, 1080))
        assertEquals(auto, policy.resolveOrientation(0, null, 0, 0))

        // Manual rotate override flips reliably regardless of video aspect
        assertEquals(port, policy.resolveOrientation(0, false, 1920, 1080))
        assertEquals(land, policy.resolveOrientation(0, true, 1080, 1920))

        // Explicit settings lock (1=Portrait, 2=Landscape) takes precedence
        assertEquals(port, policy.resolveOrientation(1, true, 1920, 1080))
        assertEquals(land, policy.resolveOrientation(2, false, 1080, 1920))
    }

    @Test
    fun gestureClassifierEnforcesSlopEdgeExclusionHysteresisAndZones() {
        val c = com.skplayer.app.ui.player4.GestureClassifier
        val w = 1080f
        val h = 1920f
        val slop = 36f
        val edge = 72f

        // Below touch slop -> NONE (prevents accidental drags on tap jitter)
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(500f, 900f, 20f, 15f, w, h, slop, edge, false, false, false))

        // Top & bottom system-bar edge exclusion -> NONE
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(200f, 30f, 0f, 120f, w, h, slop, edge, false, false, false))
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(900f, h - 30f, 0f, -120f, w, h, slop, edge, false, false, false))

        // Non-seek chrome -> NONE; Seek row horizontal -> SEEK_ABS
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(500f, 100f, 100f, 0f, w, h, slop, edge, true, false, false))
        assertEquals(com.skplayer.app.ui.player4.Mode.SEEK_ABS, c.classifyDrag(500f, 1700f, 80f, 10f, w, h, slop, edge, false, true, false))

        // Dominant horizontal -> SEEK; Left vertical -> BRIGHTNESS; Right vertical -> VOLUME; Center vertical -> NONE
        assertEquals(com.skplayer.app.ui.player4.Mode.SEEK, c.classifyDrag(540f, 900f, 120f, 20f, w, h, slop, edge, false, false, false))
        assertEquals(com.skplayer.app.ui.player4.Mode.BRIGHTNESS, c.classifyDrag(200f, 900f, 10f, -120f, w, h, slop, edge, false, false, false))
        assertEquals(com.skplayer.app.ui.player4.Mode.VOLUME, c.classifyDrag(900f, 900f, -10f, -120f, w, h, slop, edge, false, false, false))
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(540f, 900f, 0f, -120f, w, h, slop, edge, false, false, false))

        // Ambiguous 45-degree diagonal -> NONE (hysteresis prevents mis-triggers)
        assertEquals(com.skplayer.app.ui.player4.Mode.NONE, c.classifyDrag(200f, 900f, 80f, 80f, w, h, slop, edge, false, false, false))

        // Zoomed video drag -> PAN
        assertEquals(com.skplayer.app.ui.player4.Mode.PAN, c.classifyDrag(540f, 900f, 80f, 20f, w, h, slop, edge, false, false, true))
    }

    @Test
    fun panBoundsAndFitFillZoomCycleStayConsistent() {
        val policy = com.skplayer.app.ui.player4.Player4MediaPolicy
        assertEquals(0f, policy.clampPan(500f, 1080f, 1.0f), 0.01f)
        assertEquals(540f, policy.clampPan(900f, 1080f, 2.0f), 0.01f)
        assertEquals(-540f, policy.clampPan(-900f, 1080f, 2.0f), 0.01f)
        assertEquals(0f, policy.clampPan(Float.NaN, 1080f, 2.0f), 0.01f)

        assertEquals(com.skplayer.app.ui.player4.ZoomMode.CROP, policy.nextFitFillMode(com.skplayer.app.ui.player4.ZoomMode.FIT, 1f))
        assertEquals(com.skplayer.app.ui.player4.ZoomMode.STRETCH, policy.nextFitFillMode(com.skplayer.app.ui.player4.ZoomMode.CROP, 1f))
        assertEquals(com.skplayer.app.ui.player4.ZoomMode.FIT, policy.nextFitFillMode(com.skplayer.app.ui.player4.ZoomMode.STRETCH, 1f))
        assertEquals(com.skplayer.app.ui.player4.ZoomMode.FIT, policy.nextFitFillMode(com.skplayer.app.ui.player4.ZoomMode.CUSTOM, 2.2f))

        // Portrait & landscape top bar both expose quick Fit/Fill and Rotate actions
        val portActions = com.skplayer.app.ui.player4.TopBarPolicy.actionsFor(landscape = false)
        val landActions = com.skplayer.app.ui.player4.TopBarPolicy.actionsFor(landscape = true)
        assertTrue(portActions.contains(com.skplayer.app.ui.player4.TopBarAction.ROTATE))
        assertTrue(portActions.contains(com.skplayer.app.ui.player4.TopBarAction.FIT_FILL))
        assertTrue(landActions.contains(com.skplayer.app.ui.player4.TopBarAction.ROTATE))
        assertTrue(landActions.contains(com.skplayer.app.ui.player4.TopBarAction.FIT_FILL))
    }

    @Test
    fun multilingualAudioAndSubtitlePersistenceHandlesDuplicatesUnavailableAndDisabled() {
        val p = com.skplayer.app.ui.player4.Player4MediaPolicy

        // Stable SHA-256 identity key normalizes whitespace and never collides across different URIs.
        val k1 = p.stableMediaKey(" content://media/external/video/media/42 ")
        val k2 = p.stableMediaKey("content://media/external/video/media/42")
        val k3 = p.stableMediaKey("content://media/external/video/media/43")
        assertEquals(64, k1.length)
        assertEquals(k1, k2)
        assertNotEquals(k1, k3)

        // Display labels expand ISO-639 codes and add channel hints for duplicate languages.
        assertEquals("Tamil", p.formatTrackLabel(null, "ta", 2, 0, isSubtitle = false, includeChannelHint = false))
        assertEquals("Tamil · Stereo", p.formatTrackLabel(null, "ta", 2, 0, isSubtitle = false, includeChannelHint = true))
        assertEquals("Tamil · 5.1", p.formatTrackLabel(null, "ta", 6, 1, isSubtitle = false, includeChannelHint = true))

        // Multilingual candidates: English, Tamil Stereo, Tamil 5.1, Hindi.
        val candidates = listOf(
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(0, "2", "en", "English", 2, 0, "audio/mp4a-latm"),
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(1, "3", "ta", "Tamil", 2, 0, "audio/mp4a-latm"),
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(2, "4", "ta", "Tamil", 6, 0, "audio/ac3"),
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(3, "5", "hi", "Hindi | Stereo", 2, 0, "audio/mp4a-latm"),
        )

        // Selecting Tamil 5.1 encodes/decodes losslessly and restores Tamil 5.1 (not English, not Tamil Stereo).
        val savedTa51 = p.buildSavedSelection(candidates, 2)!!
        val decodedTa51 = com.skplayer.app.ui.player4.Player4MediaPolicy.SavedTrackSelection.decode(savedTa51.encode())!!
        assertEquals(2, p.matchSavedTrack(decodedTa51, candidates))

        // Even if trackIds shift after remuxing, Tamil 5.1 still matches by (lang, label, channels, mime).
        val remuxed = candidates.mapIndexed { idx, c -> c.copy(trackId = "remux_${idx + 10}") }
        assertEquals(2, p.matchSavedTrack(decodedTa51, remuxed))

        // Pipe characters in track labels survive encode/decode without corrupting fields.
        val savedHi = p.buildSavedSelection(candidates, 3)!!
        val decodedHi = com.skplayer.app.ui.player4.Player4MediaPolicy.SavedTrackSelection.decode(savedHi.encode())!!
        assertEquals("Hindi | Stereo", decodedHi.label)
        assertEquals(3, p.matchSavedTrack(decodedHi, candidates))

        // Duplicate identical-metadata Tamil tracks disambiguate via occurrenceIndex.
        val identicalDupes = listOf(
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(0, null, "en", "English", 2, 0, "audio/mp4a-latm"),
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(1, null, "ta", "Tamil", 2, 0, "audio/mp4a-latm"),
            com.skplayer.app.ui.player4.Player4MediaPolicy.TrackCandidate(2, null, "ta", "Tamil", 2, 0, "audio/mp4a-latm"),
        )
        val savedSecondTa = p.buildSavedSelection(identicalDupes, 2)!!
        assertEquals(1, savedSecondTa.occurrenceIndex)
        assertEquals(2, p.matchSavedTrack(savedSecondTa, identicalDupes))

        // Unavailable language gracefully returns null so Media3 keeps default audio instead of muting.
        val unavailable = com.skplayer.app.ui.player4.Player4MediaPolicy.SavedTrackSelection(
            mode = com.skplayer.app.ui.player4.Player4MediaPolicy.TrackSelectionMode.TRACK,
            trackId = "99",
            language = "ja",
            label = "Japanese",
        )
        assertNull(p.matchSavedTrack(unavailable, candidates))

        // Explicit DISABLED state (e.g. subtitles off) round-trips cleanly.
        val subOff = com.skplayer.app.ui.player4.Player4MediaPolicy.SavedTrackSelection(
            mode = com.skplayer.app.ui.player4.Player4MediaPolicy.TrackSelectionMode.DISABLED,
        )
        val decodedOff = com.skplayer.app.ui.player4.Player4MediaPolicy.SavedTrackSelection.decode(subOff.encode())!!
        assertEquals(com.skplayer.app.ui.player4.Player4MediaPolicy.TrackSelectionMode.DISABLED, decodedOff.mode)
        assertNull(p.matchSavedTrack(decodedOff, candidates))
    }

    @Test
    fun redesignedPlayerChromePolicyAndHitRegistryExposePipAndAllCoreControls() {
        val policy = com.skplayer.app.ui.player4.PlayerChromePolicy
        val portWithPip = policy.topActions(landscape = false, pipSupported = true)
        val portNoPip = policy.topActions(landscape = false, pipSupported = false)
        val landWithPip = policy.topActions(landscape = true, pipSupported = true)

        assertTrue(portWithPip.contains(com.skplayer.app.ui.player4.ChromeActionId.PIP))
        assertTrue(portWithPip.contains(com.skplayer.app.ui.player4.ChromeActionId.DECODER))
        assertFalse("PiP must not appear as a fake control when unsupported", portNoPip.contains(com.skplayer.app.ui.player4.ChromeActionId.PIP))
        assertTrue(landWithPip.contains(com.skplayer.app.ui.player4.ChromeActionId.ASPECT_RATIO))
        assertTrue(landWithPip.contains(com.skplayer.app.ui.player4.ChromeActionId.PIP))

        val util = policy.utilityActions()
        assertEquals(7, util.size)
        assertTrue(util.containsAll(listOf(
            com.skplayer.app.ui.player4.ChromeActionId.LOCK,
            com.skplayer.app.ui.player4.ChromeActionId.SPEED,
            com.skplayer.app.ui.player4.ChromeActionId.AUDIO,
            com.skplayer.app.ui.player4.ChromeActionId.SUBTITLE,
            com.skplayer.app.ui.player4.ChromeActionId.PLAYLIST,
            com.skplayer.app.ui.player4.ChromeActionId.FIT_FILL,
            com.skplayer.app.ui.player4.ChromeActionId.ROTATE,
        )))

        val center = policy.centerTransportActions()
        assertEquals(5, center.size)
        assertTrue(center.contains(com.skplayer.app.ui.player4.ChromeActionId.PLAY_PAUSE))

        val reg = com.skplayer.app.ui.player4.ChromeHitRegistry()
        reg.register(com.skplayer.app.ui.player4.ChromeActionId.PLAY_PAUSE, 450f, 870f, 630f, 1050f)
        reg.register(com.skplayer.app.ui.player4.ChromeActionId.PIP, 820f, 40f, 950f, 170f)
        assertEquals(com.skplayer.app.ui.player4.ChromeActionId.PLAY_PAUSE, reg.hitTest(540f, 960f))
        assertEquals(com.skplayer.app.ui.player4.ChromeActionId.PIP, reg.hitTest(880f, 100f))
        assertNull(reg.hitTest(100f, 500f))
        reg.clear()
        assertNull(reg.hitTest(540f, 960f))

        // Compact utility labels never exceed 5 chars (prevents "Subtit..." / "Audio ·..." clipping on 640 dp landscape).
        assertEquals("Audio", policy.audioUtilityLabel(null, 1))
        assertEquals("Audio", policy.audioUtilityLabel("EN", 1))
        assertEquals("TA", policy.audioUtilityLabel("TA", 2))
        assertEquals("EN", policy.audioUtilityLabel("EN", 2))
        assertEquals("Subs", policy.subtitleUtilityLabel())
        assertEquals("Queue", policy.queueUtilityLabel())
    }

    @Test
    fun subtitleBottomPaddingFallbackAndRaiseDirectionStayAboveChrome() {
        val m = com.skplayer.app.ui.player4.PlayerMath
        // 720p landscape: bottom=720, measured chromeTop=504 (216px dock), clearance=16px, raise=48px
        val normalChrome = m.subtitleBottomPaddingFraction(
            chromeShowing = true,
            videoBottomPx = 720f,
            measuredChromeTopPx = 504f,
            fallbackChromeHeightPx = 216f,
            screenHeightPx = 720f,
            navInsetPx = 0f,
            clearancePx = 16f,
            raisePx = 0f,
            videoHeightPx = 720f,
        )
        val raisedChrome = m.subtitleBottomPaddingFraction(
            chromeShowing = true,
            videoBottomPx = 720f,
            measuredChromeTopPx = 504f,
            fallbackChromeHeightPx = 216f,
            screenHeightPx = 720f,
            navInsetPx = 0f,
            clearancePx = 16f,
            raisePx = 48f,
            videoHeightPx = 720f,
        )
        assertTrue("Subtitle with chrome must sit above 216px dock (> 0.30)", normalChrome > 0.30f)
        assertTrue("Lift above chrome must strictly increase bottom padding ($raisedChrome > $normalChrome)", raisedChrome > normalChrome + 0.05f)

        // First-frame unmeasured (0f) and stale portrait (>= 720f) chromeTopPx must NOT drop under seek bar
        val unmeasured = m.subtitleBottomPaddingFraction(
            chromeShowing = true,
            videoBottomPx = 720f,
            measuredChromeTopPx = 0f,
            fallbackChromeHeightPx = 216f,
            screenHeightPx = 720f,
            navInsetPx = 0f,
            clearancePx = 16f,
            raisePx = 0f,
            videoHeightPx = 720f,
        )
        val stalePortrait = m.subtitleBottomPaddingFraction(
            chromeShowing = true,
            videoBottomPx = 720f,
            measuredChromeTopPx = 1040f,
            fallbackChromeHeightPx = 216f,
            screenHeightPx = 720f,
            navInsetPx = 0f,
            clearancePx = 16f,
            raisePx = 0f,
            videoHeightPx = 720f,
        )
        assertEquals(normalChrome, unmeasured, 0.001f)
        assertEquals(normalChrome, stalePortrait, 0.001f)

        // Hidden chrome drops cleanly toward the bottom edge
        val hidden = m.subtitleBottomPaddingFraction(
            chromeShowing = false,
            videoBottomPx = 720f,
            measuredChromeTopPx = 504f,
            fallbackChromeHeightPx = 216f,
            screenHeightPx = 720f,
            navInsetPx = 0f,
            clearancePx = 16f,
            raisePx = 0f,
            videoHeightPx = 720f,
        )
        assertEquals(0f, hidden, 0.001f)
    }
}
