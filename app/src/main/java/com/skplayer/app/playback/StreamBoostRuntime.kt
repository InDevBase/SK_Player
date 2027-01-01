@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.playback

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.PowerManager
import android.os.StatFs
import androidx.core.content.edit
import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.DefaultAllocator
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Local StreamBoost preferences (all opt-in, standard streaming stays the default). */
class StreamBoostPrefs(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sk_stream_boost", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) = prefs.edit { putBoolean("enabled", value) }

    var proExtended: Boolean
        get() = prefs.getBoolean("pro_extended", true)
        set(value) = prefs.edit { putBoolean("pro_extended", value) }

    var cacheMiB: Int
        get() = prefs.getInt("cache_mib", 64).takeIf { it in setOf(16, 32, 64) } ?: 64
        set(value) {
            if (value in setOf(16, 32, 64)) prefs.edit { putInt("cache_mib", value) }
        }

    var proDiskCache: Boolean
        get() = prefs.getBoolean("pro_disk_cache", true)
        set(value) = prefs.edit { putBoolean("pro_disk_cache", value) }
}

/** Shared ownership supplied by Play inventory or the sealed lifetime purchase cache. */
fun interface PremiumEntitlementSource {
    fun isActive(context: Context): Boolean
}

object PremiumEntitlement {
    @Volatile
    private var source: PremiumEntitlementSource = PremiumEntitlementSource { false }

    private val _revision = MutableStateFlow(0L)
    /** Monotonic revision counter emitted whenever entitlement initializes, grants, restores, or revokes. */
    val revisionFlow: StateFlow<Long> = _revision.asStateFlow()

    private val _active = MutableStateFlow(false)
    /** Reactive live mirror of the last resolved Premium state for active playback & UI observers. */
    val activeFlow: StateFlow<Boolean> = _active.asStateFlow()

    fun isActive(context: Context): Boolean {
        val app = context.applicationContext
        val result = if (runCatching { source.isActive(app) }.getOrDefault(false)) {
            true
        } else if (com.skplayer.app.BuildConfig.DEBUG) {
            // Authorized QA test entitlement: debug/preview builds only, toggled from an adb test
            // harness via app-private prefs. Release builds have BuildConfig.DEBUG=false and this
            // branch is compiled out by R8; there is no user-facing bypass.
            runCatching {
                app.getSharedPreferences("sk_test_entitlement", Context.MODE_PRIVATE)
                    .getBoolean("active", false)
            }.getOrDefault(false)
        } else {
            false
        }
        if (_active.value != result) _active.value = result
        return result
    }

    /** Single integration point for the existing entitlement architecture. */
    fun installSource(source: PremiumEntitlementSource) {
        this.source = source
        _revision.value = _revision.value + 1L
    }

    /**
     * Notifies all live observers (active player, B2 settings, Appearance) that Premium ownership
     * initialized or changed (purchase, restore, refund, revocation). Safe to call from any thread.
     */
    fun notifyChanged(context: Context? = null) {
        if (context != null) {
            _active.value = isActive(context)
        }
        _revision.value = _revision.value + 1L
    }

    /**
     * Debug/preview-only live test entitlement override for verifying mid-playback revocation and
     * grant without restarting the process. Strictly compiled out in release builds.
     */
    fun setDebugOverride(context: Context, active: Boolean?) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("sk_test_entitlement", Context.MODE_PRIVATE)
        prefs.edit {
            if (active == null) remove("active") else putBoolean("active", active)
        }
        notifyChanged(app)
    }

    /** True only in debug/preview builds when the preview-only test override is switched on. */
    fun isDebugOverrideActive(context: Context): Boolean {
        if (!com.skplayer.app.BuildConfig.DEBUG) return false
        return runCatching {
            context.applicationContext
                .getSharedPreferences("sk_test_entitlement", Context.MODE_PRIVATE)
                .getBoolean("active", false)
        }.getOrDefault(false)
    }
}

/** Sanitised numeric snapshot of the last stream session (no URLs, titles or tokens). */
data class StreamBoostDiagnostics(
    val mode: String,
    val streamKind: String,
    val peakBandwidthKbps: Long,
    val bufferTargetMs: Int,
    val rebufferCount: Int,
    val reconnectAttempts: Int,
    val recoveries: Int,
    val cacheActive: Boolean,
    val cacheBytes: Long,
    val outcome: String,
    val timestampMs: Long,
)

class StreamBoostDiagnosticsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("sk_stream_boost_diag", Context.MODE_PRIVATE)

    fun save(snapshot: StreamBoostDiagnostics) {
        prefs.edit {
            putString("mode", snapshot.mode)
            putString("kind", snapshot.streamKind)
            putLong("peak_kbps", snapshot.peakBandwidthKbps)
            putInt("buffer_target", snapshot.bufferTargetMs)
            putInt("rebuffers", snapshot.rebufferCount)
            putInt("reconnects", snapshot.reconnectAttempts)
            putInt("recoveries", snapshot.recoveries)
            putBoolean("cache", snapshot.cacheActive)
            putLong("cache_bytes", snapshot.cacheBytes)
            putString("outcome", snapshot.outcome)
            putLong("ts", snapshot.timestampMs)
        }
    }

    fun load(): StreamBoostDiagnostics? {
        if (!prefs.contains("ts")) return null
        return StreamBoostDiagnostics(
            mode = prefs.getString("mode", "STANDARD") ?: "STANDARD",
            streamKind = prefs.getString("kind", "VOD") ?: "VOD",
            peakBandwidthKbps = prefs.getLong("peak_kbps", 0L),
            bufferTargetMs = prefs.getInt("buffer_target", 0),
            rebufferCount = prefs.getInt("rebuffers", 0),
            reconnectAttempts = prefs.getInt("reconnects", 0),
            recoveries = prefs.getInt("recoveries", 0),
            cacheActive = prefs.getBoolean("cache", false),
            cacheBytes = prefs.getLong("cache_bytes", 0L),
            outcome = prefs.getString("outcome", "") ?: "",
            timestampMs = prefs.getLong("ts", 0L),
        )
    }

    fun clear() = prefs.edit { clear() }
}

data class StreamBoostEnvironment(
    val metered: Boolean,
    val batterySaver: Boolean,
    val ramLow: Boolean,
    val storageLow: Boolean,
)

object StreamBoostEnvironmentReader {
    fun read(context: Context): StreamBoostEnvironment {
        val app = context.applicationContext
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        val caps = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val metered = caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val power = app.getSystemService(PowerManager::class.java)
        val saver = power?.isPowerSaveMode ?: false
        val am = app.getSystemService(ActivityManager::class.java)
        val ramLow = am?.isLowRamDevice ?: false
        val freeBytes = runCatching { StatFs(app.cacheDir.path).availableBytes }.getOrDefault(0L)
        return StreamBoostEnvironment(
            metered = metered,
            batterySaver = saver,
            ramLow = ramLow,
            storageLow = freeBytes < StreamBoostPolicy.CACHE_FREE_RESERVE_BYTES,
        )
    }
}

/**
 * Dynamic Media3 LoadControl used only when StreamBoost is enabled.
 * Standard streaming keeps stock DefaultLoadControl untouched.
 */
class AdaptiveLoadControl : LoadControl {
    // Single allocator shared between AdaptiveLoadControl and stock DefaultLoadControl:
    // - stock.shouldContinueLoading() sees real allocated bytes in standard/local mode,
    // - stock.onPrepared()/onStopped()/onReleased() manage and reset this one allocator,
    // - no second unused allocator exists and no fixed-size blocks remain pinned on stop/release.
    private val allocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)

    // Standard mode delegates every call to Media3's stock control so free/local playback keeps
    // the exact stock buffer behavior when StreamBoost is merely enabled for streams.
    private val stock = DefaultLoadControl.Builder()
        .setAllocator(allocator)
        .build()

    @Volatile
    private var window: BufferWindow = StreamBoostPolicy.STANDARD_WINDOW

    @Volatile
    private var active: Boolean = false

    @Volatile
    private var bytesPerSecond: Int = 0

    fun update(window: BufferWindow, active: Boolean) {
        this.window = window
        this.active = active
        applyTargetBufferSize()
    }

    private fun recordTracks(trackSelections: Array<ExoTrackSelection>) {
        var bps = 0
        // Media3 may pass null elements in the selection array (renderers with no track
        // selection); ignoring them mirrors stock DefaultLoadControl.
        trackSelections.forEach { selection ->
            if (selection == null) return@forEach
            val format = selection.selectedFormat ?: return@forEach
            val bitrate = format.bitrate
            bps += (if (bitrate > 0) bitrate else DEFAULT_TRACK_BITRATE) / 8
        }
        if (bps > 0) bytesPerSecond = bps
        applyTargetBufferSize()
    }

    private fun applyTargetBufferSize() {
        if (!active) return
        val bps = bytesPerSecond
        if (bps <= 0) return
        val target = (bps.toLong() * window.maxBufferMs / 1_000L)
            .coerceIn(128L * 1024L, 512L * 1024L * 1024L)
            .toInt()
        allocator.setTargetBufferSize(target)
    }

    override fun getAllocator(): Allocator = allocator

    override fun onPrepared(playerId: PlayerId) = stock.onPrepared(playerId)
    override fun onPrepared() = stock.onPrepared()
    override fun onStopped(playerId: PlayerId) = stock.onStopped(playerId)
    override fun onStopped() = stock.onStopped()
    override fun onReleased(playerId: PlayerId) = stock.onReleased(playerId)
    override fun onReleased() = stock.onReleased()
    override fun onTracksSelected(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) {
        stock.onTracksSelected(playerId, timeline, mediaPeriodId, renderers, trackGroups, trackSelections)
        recordTracks(trackSelections)
    }

    override fun onTracksSelected(
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) {
        stock.onTracksSelected(timeline, mediaPeriodId, renderers, trackGroups, trackSelections)
        recordTracks(trackSelections)
    }

    override fun onTracksSelected(
        renderers: Array<Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<ExoTrackSelection>,
    ) {
        stock.onTracksSelected(renderers, trackGroups, trackSelections)
        recordTracks(trackSelections)
    }

    override fun getBackBufferDurationUs(playerId: PlayerId): Long =
        stock.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean =
        stock.retainBackBufferFromKeyframe(playerId)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!active) return stock.shouldContinueLoading(parameters)
        // Stock parity while paused: pausing does not stop forward buffering; stopping/releasing
        // or choosing standard mode does. StreamBoost Pro can pre-buffer while paused.
        val bufferedMs = parameters.bufferedDurationUs / 1_000L
        return bufferedMs < window.maxBufferMs
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        if (!active) return stock.shouldStartPlayback(parameters)
        val bufferedPlayoutMs = Util.getPlayoutDurationForMediaDuration(
            parameters.bufferedDurationUs,
            parameters.playbackSpeed,
        ) / 1_000L
        val required = if (parameters.rebuffering) window.afterRebufferMs else window.playbackBufferMs
        return bufferedPlayoutMs >= required
    }

    private companion object {
        const val DEFAULT_TRACK_BITRATE = 128_000
    }
}

internal suspend fun clearStreamCache(context: Context): Boolean {
    val app = context.applicationContext
    if (!PremiumEntitlement.isActive(app)) return false
    val future = StreamBoostRuntime.submitIo {
        StreamBoostCache.clear(app)
    }
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching { future.get() }.getOrDefault(false)
    }
}

/**
 * Applies the currently persisted Pro disk-cache limit on the serialized StreamBoost I/O executor:
 * retires any open SimpleCache without racing active data-source reads/writes, evicts the oldest
 * cached span files down to the latest persisted limit (or defers release/eviction until active
 * streams close), and allows subsequent opens on existing runtimes to acquire a fresh replacement
 * SimpleCache at the new limit.
 */
internal suspend fun applyStreamCacheLimit(context: Context): CacheLimitResult {
    val app = context.applicationContext
    val fallbackMiB = StreamBoostPrefs(app).cacheMiB.coerceIn(16, 64)
    if (!PremiumEntitlement.isActive(app)) {
        return CacheLimitResult(CacheLimitStatus.FAILED, fallbackMiB)
    }
    val future = StreamBoostRuntime.submitIo {
        val latestMiB = StreamBoostPrefs(app).cacheMiB.coerceIn(16, 64)
        StreamBoostCache.applyLimit(app, latestMiB * 1048576L, latestMiB)
    }
    return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching { future.get() }
            .getOrElse { CacheLimitResult(CacheLimitStatus.FAILED, fallbackMiB) }
    }
}

/**
 * Reference-counted lease manager for a single-directory cache (such as Media3 [SimpleCache]).
 *
 * Guarantees:
 * - No cache instance is released while any [Lease] is still open (active read/write/clear).
 * - Retiring a busy cache defers release + eviction until the final lease closes.
 * - After a retired cache drains, the next [acquire] transparently builds a replacement live cache
 *   at the latest configured limit so existing runtimes resume caching automatically.
 */
internal class CacheLeaseManager<T : Any> {
    internal class Managed<T : Any>(
        val value: T,
        val generation: Int,
        val limitBytes: Long,
    ) {
        var activeUsers: Int = 0
        var retired: Boolean = false
    }

    internal class Lease<T : Any>(internal val managed: Managed<T>) {
        val value: T get() = managed.value
        val generation: Int get() = managed.generation
        internal var released: Boolean = false
    }

    private var active: Managed<T>? = null
    private val retired = ArrayList<Managed<T>>()
    private var nextGeneration: Int = 0
    private var pendingEvictLimitBytes: Long = -1L

    fun activeGeneration(): Int = synchronized(this) { active?.generation ?: -1 }

    fun activeLeaseCount(): Int = synchronized(this) {
        (active?.activeUsers ?: 0) + retired.sumOf { it.activeUsers }
    }

    fun acquire(
        limitBytes: Long,
        onRelease: (T) -> Unit,
        onDeferredEvict: (Long) -> Unit,
        open: (Long) -> T?,
    ): Lease<T>? = synchronized(this) {
        val cur = active
        if (cur != null && !cur.retired && cur.limitBytes == limitBytes) {
            cur.activeUsers++
            return Lease(cur)
        }
        if (cur != null && !cur.retired && cur.limitBytes != limitBytes) {
            cur.retired = true
            active = null
            if (cur.activeUsers == 0) {
                runCatching { onRelease(cur.value) }
            } else {
                retired += cur
            }
        }
        drainIdleRetiredLocked(onRelease)
        // Media3 SimpleCache enforces a single active instance per directory: never open a second
        // cache while retired readers/writers are still draining. Callers fall back to upstream.
        if (retired.isNotEmpty()) return null
        if (pendingEvictLimitBytes > 0L) {
            val pending = pendingEvictLimitBytes
            pendingEvictLimitBytes = -1L
            runCatching { onDeferredEvict(pending) }
        }
        val opened = runCatching { open(limitBytes) }.getOrNull() ?: return null
        val managed = Managed(opened, ++nextGeneration, limitBytes).apply { activeUsers = 1 }
        active = managed
        return Lease(managed)
    }

    fun release(
        lease: Lease<T>,
        onRelease: (T) -> Unit,
        onDeferredEvict: (Long) -> Unit,
    ) = synchronized(this) {
        if (lease.released) return
        lease.released = true
        val managed = lease.managed
        managed.activeUsers = (managed.activeUsers - 1).coerceAtLeast(0)
        if (managed.retired && managed.activeUsers == 0) {
            retired.remove(managed)
            runCatching { onRelease(managed.value) }
            if (retired.isEmpty() && active == null && pendingEvictLimitBytes > 0L) {
                val pending = pendingEvictLimitBytes
                pendingEvictLimitBytes = -1L
                runCatching { onDeferredEvict(pending) }
            }
        }
    }

    fun retireAndApply(
        limitBytes: Long,
        limitMiB: Int,
        onRelease: (T) -> Unit,
        onEvict: (Long) -> CacheLimitResult,
    ): CacheLimitResult = synchronized(this) {
        active?.let { cur ->
            cur.retired = true
            active = null
            if (cur.activeUsers == 0) {
                runCatching { onRelease(cur.value) }
            } else {
                retired += cur
            }
        }
        drainIdleRetiredLocked(onRelease)
        if (retired.isNotEmpty()) {
            pendingEvictLimitBytes = limitBytes
            return CacheLimitResult(CacheLimitStatus.DEFERRED_ACTIVE, limitMiB)
        }
        pendingEvictLimitBytes = -1L
        return runCatching { onEvict(limitBytes) }
            .getOrElse { CacheLimitResult(CacheLimitStatus.FAILED, limitMiB) }
    }

    fun clearWhenIdle(
        limitBytes: Long,
        onRelease: (T) -> Unit,
        onDeferredEvict: (Long) -> Unit,
        open: (Long) -> T?,
        clearAction: (T) -> Boolean,
    ): Boolean = synchronized(this) {
        drainIdleRetiredLocked(onRelease)
        if ((active?.activeUsers ?: 0) > 0 || retired.isNotEmpty()) {
            // Do not race active reads/writes; let the UI ask the user to stop streaming first.
            return false
        }
        val lease = acquire(limitBytes, onRelease, onDeferredEvict, open) ?: return false
        return try {
            runCatching { clearAction(lease.value) }.getOrDefault(false)
        } finally {
            release(lease, onRelease, onDeferredEvict)
        }
    }

    private fun drainIdleRetiredLocked(onRelease: (T) -> Unit) {
        val it = retired.iterator()
        while (it.hasNext()) {
            val m = it.next()
            if (m.activeUsers == 0) {
                it.remove()
                runCatching { onRelease(m.value) }
            }
        }
    }
}

internal fun currentStreamCacheBytes(context: Context): Long =
    StreamBoostCache.sizeBytes(context.applicationContext)

internal fun currentStreamCacheGeneration(): Int =
    StreamBoostCache.activeGeneration()

private object StreamBoostCache {
    private val manager = CacheLeaseManager<SimpleCache>()

    fun activeGeneration(): Int = manager.activeGeneration()

    private fun dir(context: Context) = File(context.applicationContext.cacheDir, "stream_boost_cache")

    private fun desiredLimitBytes(context: Context): Long {
        val mib = StreamBoostPrefs(context.applicationContext).cacheMiB
        return effectiveLimit(mib * 1048576L)
    }

    private fun openCache(context: Context, limit: Long): SimpleCache? {
        evictTo(context, limit, (limit / 1048576L).toInt())
        return runCatching {
            SimpleCache(
                dir(context),
                LeastRecentlyUsedCacheEvictor(limit),
                StandaloneDatabaseProvider(context.applicationContext),
            )
        }.getOrNull()
    }

    fun warmUp(context: Context) {
        val lease = acquire(context)
        if (lease != null) releaseLease(context, lease)
    }

    fun acquire(context: Context): CacheLeaseManager.Lease<SimpleCache>? {
        val app = context.applicationContext
        val limit = desiredLimitBytes(app)
        return manager.acquire(
            limitBytes = limit,
            onRelease = { runCatching { it.release() } },
            onDeferredEvict = { pending -> evictTo(app, pending, (pending / 1048576L).toInt()) },
            open = { lim -> openCache(app, lim) },
        )
    }

    fun releaseLease(context: Context, lease: CacheLeaseManager.Lease<SimpleCache>) {
        val app = context.applicationContext
        manager.release(
            lease = lease,
            onRelease = { runCatching { it.release() } },
            onDeferredEvict = { pending -> evictTo(app, pending, (pending / 1048576L).toInt()) },
        )
    }

    fun applyLimit(context: Context, maxBytes: Long, limitMiB: Int): CacheLimitResult {
        val app = context.applicationContext
        val limit = effectiveLimit(maxBytes)
        return manager.retireAndApply(
            limitBytes = limit,
            limitMiB = limitMiB,
            onRelease = { runCatching { it.release() } },
            onEvict = { lim -> evictTo(app, lim, limitMiB) },
        )
    }

    fun clear(context: Context): Boolean {
        val app = context.applicationContext
        val limit = desiredLimitBytes(app)
        return manager.clearWhenIdle(
            limitBytes = limit,
            onRelease = { runCatching { it.release() } },
            onDeferredEvict = { pending -> evictTo(app, pending, (pending / 1048576L).toInt()) },
            open = { lim -> openCache(app, lim) },
            clearAction = { cache ->
                cache.keys.toList().forEach { cache.removeResource(it) }
                cache.cacheSpace == 0L
            },
        )
    }

    fun evictTo(context: Context, limitBytes: Long, limitMiB: Int): CacheLimitResult =
        StreamBoostPolicy.evictDirectoryToLimit(dir(context), limitBytes, limitMiB)

    fun effectiveLimit(maxBytes: Long): Long =
        maxBytes.coerceIn(StreamBoostPolicy.CACHE_MIN_BYTES, StreamBoostPolicy.CACHE_MAX_BYTES)

    fun sizeBytes(context: Context): Long = runCatching {
        var total = 0L
        dir(context).walkTopDown()
            .filter { it.isFile }
            .forEach { total += it.length() }
        total
    }.getOrDefault(0L)
}

/**
 * Enforces the DataSource + cache-lease lifecycle invariant: if [open] throws, [close] MUST
 * execute BEFORE [releaseLease] so any partially initialized CacheDataSource / CacheSpan lock is
 * closed before a retired SimpleCache can be released. Always invokes [releaseLease] even if
 * [close] itself throws.
 */
internal object LeaseOpenGuard {
    fun <R> openOrCloseBeforeRelease(
        open: () -> R,
        close: () -> Unit,
        releaseLease: () -> Unit,
    ): R = try {
        open()
    } catch (t: Throwable) {
        try {
            close()
        } catch (_: Throwable) {
            // Preserve the original open() failure while still releasing the lease below.
        } finally {
            releaseLease()
        }
        throw t
    }
}

/**
 * Routes HTTP(S) reads through the bounded Pro cache only when the gate currently allows caching
 * (StreamBoost + Pro + VOD + resource guard). Local files, RTSP and live streams stay on the
 * default upstream path.
 */
private class CacheRoutingDataSource(
    context: Context,
    private val cacheHolder: AsyncCacheHolder,
    private val gate: AtomicBoolean,
) : DataSource {
    private val appContext = context.applicationContext
    // SEC-04: Explicitly forbid silent HTTPS -> HTTP cleartext downgrade redirects.
    private val upstreamFactory = DefaultDataSource.Factory(
        appContext,
        androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(false),
    )
    private val upstream = upstreamFactory.createDataSource()
    private val listeners = ArrayList<TransferListener>(2)
    private var cacheSource: DataSource? = null
    private var cacheSourceGen: Int = -1
    private var activeLease: CacheLeaseManager.Lease<SimpleCache>? = null
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        upstream.addTransferListener(transferListener)
        cacheSource?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        releaseActiveLease()
        val scheme = dataSpec.uri.scheme?.lowercase()
        val network = scheme == "http" || scheme == "https"
        // G26-07 follow-up: only network loads that may cache wait for the initial async warm-up;
        // local playback never blocks on cache initialization. Acquiring a lease from
        // StreamBoostCache ensures existing runtimes seamlessly pick up replacement caches after
        // a limit change without ever racing SimpleCache.release().
        var lease: CacheLeaseManager.Lease<SimpleCache>? = null
        if (network && gate.get()) {
            cacheHolder.awaitReady(700L)
            lease = StreamBoostCache.acquire(appContext)
            if (lease != null && (cacheSource == null || cacheSourceGen != lease.generation)) {
                val created = CacheDataSource.Factory()
                    .setCache(lease.value)
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
                listeners.forEach { created.addTransferListener(it) }
                cacheSource = created
                cacheSourceGen = lease.generation
            } else if (lease == null) {
                cacheSource = null
                cacheSourceGen = -1
            }
        }
        val chosen = if (network && gate.get() && lease != null && cacheSource != null) {
            activeLease = lease
            cacheSource!!
        } else {
            lease?.let { StreamBoostCache.releaseLease(appContext, it) }
            upstream
        }
        active = chosen
        return LeaseOpenGuard.openOrCloseBeforeRelease(
            open = { chosen.open(dataSpec) },
            close = {
                chosen.close()
                active = null
            },
            releaseLease = {
                active = null
                releaseActiveLease()
            },
        )
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val source = active ?: throw IllegalStateException("open() must be called before read()")
        return source.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = active?.uri

    override fun close() {
        runCatching { active?.close() }
        active = null
        releaseActiveLease()
    }

    private fun releaseActiveLease() {
        val held = activeLease ?: return
        activeLease = null
        StreamBoostCache.releaseLease(appContext, held)
    }
}

/** Coordinates initial off-main-thread cache warm-up so loader threads wait briefly once. */
private class AsyncCacheHolder {
    private val readyLatch = java.util.concurrent.CountDownLatch(1)

    fun markReady() {
        readyLatch.countDown()
    }

    /**
     * Called from ExoPlayer's loading thread when a DataSource opens a network stream. A short
     * bounded wait lets the first load use the cache once SQLite initialization finishes; the
     * UI/main thread never blocks on cache I/O.
     */
    fun awaitReady(timeoutMs: Long = 700L) {
        if (readyLatch.count > 0L) {
            runCatching { readyLatch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
    }
}

private class CacheRoutingDataSourceFactory(
    private val context: Context,
    private val cacheHolder: AsyncCacheHolder,
    private val gate: AtomicBoolean,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        CacheRoutingDataSource(context, cacheHolder, gate)
}

/**
 * Per-engine StreamBoost runtime: reads prefs + device policy, updates adaptive load control and
 * exposes the bounded cache gate. All methods are called from the player's main thread.
 */
class StreamBoostRuntime(context: Context) {
    private val appContext = context.applicationContext
    val prefs = StreamBoostPrefs(appContext)
    private val ownedAtStart = PremiumEntitlement.isActive(appContext)
    val premiumActive: Boolean get() = ownedAtStart && PremiumEntitlement.isActive(appContext)
    val enabledAtStart: Boolean = prefs.enabled
    // G24-05: engine construction snapshot; toggles in the Network page apply to the next
    // playback session, and diagnostics reflect the engine that is actually running.
    private val enabledForEngine: Boolean = enabledAtStart
    private val proExtendedForEngine: Boolean = prefs.proExtended
    private val proDiskForEngine: Boolean = prefs.proDiskCache
    val adaptiveLoadControl = AdaptiveLoadControl()
    private val cacheGate = AtomicBoolean(false)
    private val cacheRequested = enabledForEngine && premiumActive && proDiskForEngine
    private val cacheHolder = AsyncCacheHolder()

    // G26-07: never open SimpleCache SQLite on the main thread. The holder is filled by the
    // existing single background executor; the media loader awaits it briefly off the main thread.
    val dataSourceFactory: DataSource.Factory? =
        if (cacheRequested) CacheRoutingDataSourceFactory(appContext, cacheHolder, cacheGate) else null

    @Volatile
    private var lastEnvAtMs: Long = 0L

    @Volatile
    private var cachedEnv: StreamBoostEnvironment = StreamBoostEnvironment(true, false, false, false)
    private val envRefreshInFlight = AtomicBoolean(false)

    @Volatile
    var currentPlan: StreamBoostPlan = StreamBoostPolicy.decide(
        StreamBoostInputs(
            enabled = enabledAtStart,
            premiumActive = premiumActive,
            proExtendedEnabled = proExtendedForEngine,
            proDiskCacheEnabled = proDiskForEngine,
            kind = StreamKind.VOD,
            health = StreamHealth.HEALTHY,
            metered = false,
            batterySaver = false,
            ramLow = false,
            storageLow = false,
        )
    )
        private set

    init {
        // Seed the gate from the construction-time policy so the first network open does not
        // race the 1 Hz sampler and bypass Pro caching.
        cacheGate.set(cacheRequested && currentPlan.cacheAllowed)
        if (cacheRequested) {
            ioExecutor.execute {
                runCatching { StreamBoostCache.warmUp(appContext) }
                cacheHolder.markReady()
            }
        } else {
            cacheHolder.markReady()
        }
        // Initial environment/cache probe runs off the main thread.
        ioExecutor.execute {
            runCatching {
                cachedEnv = StreamBoostEnvironmentReader.read(appContext)
                lastEnvAtMs = android.os.SystemClock.elapsedRealtime()
                cachedCacheBytes = if (cacheRequested) StreamBoostCache.sizeBytes(appContext) else 0L
            }
        }
    }

    fun update(
        kind: StreamKind,
        bandwidthBps: Long,
        buffering: Boolean,
        rebufferRecent: Boolean,
    ): StreamBoostPlan {
        // G25-10: probes and cache directory walks run on a worker thread; playback reads the
        // last published snapshot and never blocks its frame loop on filesystem/OS calls.
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastEnvAtMs > 5_000L && envRefreshInFlight.compareAndSet(false, true)) {
            ioExecutor.execute {
                runCatching {
                    cachedEnv = StreamBoostEnvironmentReader.read(appContext)
                    lastEnvAtMs = android.os.SystemClock.elapsedRealtime()
                    if (cacheRequested) {
                        cachedCacheBytes = StreamBoostCache.sizeBytes(appContext)
                            }
                }
                envRefreshInFlight.set(false)
            }
        }
        val env = cachedEnv
        val health = StreamBoostPolicy.healthFor(bandwidthBps, rebufferRecent, buffering)
        val plan = StreamBoostPolicy.decide(
            StreamBoostInputs(
                enabled = enabledForEngine,
                premiumActive = premiumActive,
                proExtendedEnabled = proExtendedForEngine,
                proDiskCacheEnabled = proDiskForEngine,
                kind = kind,
                health = health,
                metered = env.metered,
                batterySaver = env.batterySaver,
                ramLow = env.ramLow,
                storageLow = env.storageLow,
            )
        )
        currentPlan = plan
        adaptiveLoadControl.update(plan.buffer, plan.mode != StreamBoostMode.STANDARD)
        cacheGate.set(plan.cacheAllowed)
        return plan
    }

    @Volatile
    private var cachedCacheBytes: Long = 0L

    /** G24-06: cache size walks the directory at most once per 5 s, not once per sample tick. */
    fun cacheBytes(): Long = if (cacheRequested) cachedCacheBytes else 0L

    internal companion object {
        val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "sk-streamboost-io").apply { isDaemon = true }
        }

        fun <T> submitIo(task: () -> T): java.util.concurrent.Future<T> =
            ioExecutor.submit(java.util.concurrent.Callable { task() })
    }
}
