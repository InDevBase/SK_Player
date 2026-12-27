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

    var proDiskCache: Boolean
        get() = prefs.getBoolean("pro_disk_cache", true)
        set(value) = prefs.edit { putBoolean("pro_disk_cache", value) }
}

/**
 * Entitlement seam for StreamBoost Pro.
 *
 * `develop/4.2` intentionally does not carry the billing module (it lives on the untouched
 * `feat/4.1-monetization` branch). The default source is closed, so Pro can never be unlocked
 * without a real entitlement source. Integrating monetization later installs a source that maps
 * `MonetizationBridge.state.entitlement == Entitlement.ACTIVE` here.
 */
fun interface PremiumEntitlementSource {
    fun isActive(context: Context): Boolean
}

object PremiumEntitlement {
    @Volatile
    private var source: PremiumEntitlementSource = PremiumEntitlementSource { false }

    fun isActive(context: Context): Boolean {
        val app = context.applicationContext
        if (runCatching { source.isActive(app) }.getOrDefault(false)) return true
        // Unified Premium entitlement. Read from the process-wide manager state instead of
        // opening the Android Keystore seal on every call: this getter runs from UI composition
        // and engine construction, so it must stay cheap on low-end devices.
        if (runCatching {
                com.skplayer.app.monetization.PremiumManager.get(app).state.value.premium
            }.getOrDefault(false)
        ) return true
        // Authorized QA test entitlement: debug/preview builds only, toggled from an adb test
        // harness via app-private prefs before the player/engine is built. The value is read
        // once per engine (construction-time snapshot, like every StreamBoost preference).
        // Release builds have BuildConfig.DEBUG=false and this branch is compiled out by R8;
        // there is no user-facing bypass.
        if (com.skplayer.app.BuildConfig.DEBUG) {
            return runCatching {
                app.getSharedPreferences("sk_test_entitlement", Context.MODE_PRIVATE)
                    .getBoolean("active", false)
            }.getOrDefault(false)
        }
        return false
    }

    /** Single integration point for the existing entitlement architecture. */
    fun installSource(source: PremiumEntitlementSource) {
        this.source = source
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

    // Memory safety: stock owns the shared allocator and resets it on stop/release when no
    // players remain active.
    override fun onReleased(playerId: PlayerId) {
        stock.onReleased(playerId)
    }

    override fun onReleased() {
        stock.onReleased()
    }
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

private object StreamBoostCache {
    @Volatile
    private var cache: SimpleCache? = null

    /** Limit the currently open cache was configured with (-1 until one is created). */
    private var activeLimitBytes: Long = -1L

    private fun dir(context: Context) = File(context.applicationContext.cacheDir, "stream_boost_cache")

    fun get(context: Context, maxBytes: Long): SimpleCache? = synchronized(this) {
        val limit = effectiveLimit(maxBytes)
        // The evictor keeps its limit for the lifetime of a SimpleCache: when the requested
        // limit changed, drop the current instance and rebuild with the new limit so writes
        // honour the choice and the smaller limit is not silently ignored.
        if (cache != null && activeLimitBytes != limit) {
            runCatching { cache?.release() }
            cache = null
        }
        if (cache != null) return cache
        activeLimitBytes = limit
        // Evict down before opening SimpleCache so a lowered limit is enforced immediately on
        // disk while no SimpleCache instance holds the directory open.
        evictTo(context, limit)
        return runCatching {
            SimpleCache(
                dir(context),
                LeastRecentlyUsedCacheEvictor(limit),
                StandaloneDatabaseProvider(context.applicationContext),
            )
        }.getOrNull().also { cache = it }
    }

    fun release() = synchronized(this) {
        runCatching { cache?.release() }
        cache = null
        activeLimitBytes = -1L
    }

    fun clear(context: Context): Long = synchronized(this) {
        val before = sizeBytes(context)
        runCatching { cache?.release() }
        cache = null
        activeLimitBytes = -1L
        runCatching { dir(context).deleteRecursively() }
        before
    }

    fun sizeBytes(context: Context): Long = runCatching {
        var total = 0L
        dir(context).walkTopDown().filter { it.isFile }.forEach { total += it.length() }
        total
    }.getOrDefault(0L)

    /**
     * Applies [maxBytes] right now: the open cache is released (so a new session recreates it
     * with the new LRU limit) and the oldest files are evicted until the directory fits.
     *
     * @return bytes freed by the eviction step.
     */
    fun applyLimit(context: Context, maxBytes: Long): Long = synchronized(this) {
        val limit = effectiveLimit(maxBytes)
        runCatching { cache?.release() }
        cache = null
        activeLimitBytes = limit
        evictTo(context, limit)
    }

    /**
     * Deletes the oldest cached data files (including inside SimpleCache's 0..9 subdirectories)
     * until the directory holds at most [limitBytes], without deleting SimpleCache metadata files.
     */
    fun evictTo(context: Context, limitBytes: Long): Long {
        val root = dir(context)
        val total = sizeBytes(context)
        if (total <= limitBytes) return 0L
        val files = runCatching {
            root.walkTopDown()
                .filter { it.isFile && !StreamBoostPolicy.isCacheMetadataFile(it.name) }
                .toList()
        }.getOrNull().orEmpty()
        val doomed = StreamBoostPolicy.evictionOrder(files, total, limitBytes)
        var freed = 0L
        for (file in doomed) {
            val length = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) freed += length
        }
        return freed
    }

    fun effectiveLimit(maxBytes: Long): Long =
        maxBytes.coerceIn(StreamBoostPolicy.CACHE_MIN_BYTES, StreamBoostPolicy.CACHE_HARD_MAX_BYTES)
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
    private val upstreamFactory = DefaultDataSource.Factory(appContext)
    private val upstream = upstreamFactory.createDataSource()
    private val listeners = ArrayList<TransferListener>(2)
    private var cacheSource: DataSource? = null
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        upstream.addTransferListener(transferListener)
        cacheSource?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val network = scheme == "http" || scheme == "https"
        // G26-07 follow-up: only network loads that may cache wait for the async cache; local
        // playback never blocks on cache initialization (fixes the Pro-cache startup regression).
        if (network && gate.get() && cacheSource == null) {
            val cache = cacheHolder.await(700L)
            if (cache != null) {
                val created = CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(upstreamFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()
                listeners.forEach { created.addTransferListener(it) }
                cacheSource = created
            }
        }
        val chosen = if (network && gate.get() && cacheSource != null) {
            cacheSource!!
        } else {
            upstream
        }
        active = chosen
        return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val source = active ?: throw IllegalStateException("open() must be called before read()")
        return source.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = active?.uri

    override fun close() {
        runCatching { active?.close() }
        active = null
    }
}

/** Holds the asynchronously initialised cache; waits on the loader thread, never the main thread. */
private class AsyncCacheHolder {
    @Volatile
    private var value: SimpleCache? = null
    private val latch = java.util.concurrent.CountDownLatch(1)

    fun publish(cache: SimpleCache?) {
        value = cache
        latch.countDown()
    }

    fun peek(): SimpleCache? = value

    /**
     * Called from ExoPlayer's loading thread when a DataSource is created. A short bounded wait
     * lets the first load use the cache once SQLite initialisation finishes; the UI/main thread
     * never blocks on cache I/O.
     */
    fun await(timeoutMs: Long = 700L): SimpleCache? {
        if (latch.count > 0L) {
            runCatching { latch.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
        return value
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
    val premiumActive: Boolean = PremiumEntitlement.isActive(appContext)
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
                val limitBytes = com.skplayer.app.monetization.PremiumFeaturePrefs(appContext)
                    .cacheLimitMb.coerceIn(32, 256) * 1024L * 1024L
                val built = runCatching {
                    StreamBoostCache.get(appContext, limitBytes)
                }.getOrNull()
                cacheHolder.publish(built)
            }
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

    companion object {
        val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "sk-streamboost-io").apply { isDaemon = true }
        }

        /** Current bytes held in the StreamBoost Pro disk cache. */
        fun cacheSizeBytes(context: Context): Long = StreamBoostCache.sizeBytes(context)

        /**
         * Applies a new disk-cache limit immediately: evicts the oldest files down to the new
         * bound and releases the open cache so the next session rebuilds its LRU evictor with
         * the new limit.
         *
         * @return the number of bytes freed.
         */
        fun applyCacheLimit(context: Context, limitMb: Int): Long {
            val limitBytes = limitMb.coerceIn(32, 256) * 1024L * 1024L
            return StreamBoostCache.applyLimit(context, limitBytes)
        }

        /**
         * Clears the bounded Pro disk cache. The active cache reference is released before
         * deleting the files; a running stream ignores cache errors (FLAG_IGNORE_CACHE_ON_ERROR)
         * and keeps playing from its upstream source.
         *
         * @return the number of bytes the cache held before clearing.
         */
        fun clearCacheBytes(context: Context): Long = StreamBoostCache.clear(context)
    }
}
