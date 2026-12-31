package com.skplayer.app.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * The single playback engine owner (P3).
 *
 * Audit P3-01 fixes:
 * - [release] is **idempotent** and **clears the singleton**, so a later [get]
 *   builds a fresh engine instead of handing out a released player.
 * - [get] never returns a closed holder: a stale reference that lost the race is
 *   reported through [isClosed] and the callers re-create.
 * - The holder is created exactly once under a lock, so two threads cannot build two
 *   engines.
 *
 * Audit P3-04 fixes: ExoPlayer getters must only be read on the app's thread. The
 * renderer threads (subtitle decoder, audio processor) need the media id and the sync
 * offsets, so both are **cached in volatile fields** updated from the app thread:
 * - [mediaId] is refreshed in `onMediaItemTransition` (an app-thread callback),
 * - the offsets are refreshed by [refreshOffsets] whenever the UI changes them.
 * No engine call is made from a renderer thread.
 */
@UnstableApi
class PlaybackEngineHolder private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val syncPrefs = appContext.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)

    @Volatile
    private var closed = false

    /**
     * Owners currently displaying this engine, keyed by identity (audit R8-01).
     *
     * A plain counter was attached only from `Activity.onStart`, which runs *before* the player
     * screen creates the engine: a holder created later was never attached, so the service could
     * treat it as unowned and pause or release a player the activity was still showing. Keys make
     * attach/detach idempotent and let a caller detach the exact instance it attached.
     */
    private val owners = OwnerRegistry()

    /** Media id of the current item, cached for the renderer threads (P3-04). */
    @Volatile
    var mediaId: String? = null
        private set

    @Volatile
    private var subtitleOffsetMs: Long = 0L

    @Volatile
    private var audioOffsetMs: Long = 0L

    /**
     * Services currently serving this engine, keyed by service instance (audit R13-01).
     *
     * A single boolean could not tell two service instances apart: when an old instance was
     * destroyed late, its `setServiceActive(false)` cleared the flag of the instance that had
     * already replaced it, and the policy then treated a live service as gone.
     */
    private val serviceOwners = OwnerRegistry()

    /** True while any MediaSessionService instance holds this engine. */
    val serviceActive: Boolean
        get() = !serviceOwners.isEmpty()

    /** @return true when this call attached [key]. */
    fun attach(key: Any): Boolean = owners.attach(key)

    /** @return true when [key] really was an owner and is now removed. */
    fun detach(key: Any): Boolean = owners.detach(key)

    fun ownerCount(): Int = owners.size

    fun isOwner(key: Any): Boolean = owners.contains(key)

    /** @return true when this call was the one that registered [key] as a service owner. */
    fun attachService(key: Any): Boolean = serviceOwners.attach(key)

    /** @return true when [key] really was a service owner and is now removed. */
    fun detachService(key: Any): Boolean = serviceOwners.detach(key)

    fun isServiceOwner(key: Any): Boolean = serviceOwners.contains(key)

    val equalizer = PlatformEqualizer(appContext)

    /**
     * Single process-owned Volume Boost effect pipeline for background playback (`P2-04`).
     * `attachEqualizer = false` ensures zero competing `Equalizer` instances alongside [equalizer].
     */
    val audioEnhance = com.skplayer.app.ui.player4.AudioEnhance(attachEqualizer = false)

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null
    private var noisyReceiver: android.content.BroadcastReceiver? = null

    val backend: Media3Backend = Media3Backend(
        appContext,
        subtitleOffsetMs = { subtitleOffsetMs },
        audioOffsetMs = { audioOffsetMs },
        // Read once at construction: Media3 fixes its renderers here. The player's Settings row
        // rebuilds this holder when the preference changes, so the choice is real.
        preferSoftwareDecoder = com.skplayer.app.ui.player4.Player4Prefs(appContext).preferSoftwareDecoder,
    )

    /** Queue shared by the player, the library and the service (P3 queue milestone). */
    val queue = PlaybackQueueManager(appContext, backend.exoPlayer)

    init {
        val initialSession = runCatching { backend.exoPlayer.audioSessionId }.getOrDefault(0)
        if (initialSession > 0) {
            equalizer.attachAudioSession(initialSession)
            audioEnhance.attach(initialSession)
        }
        registerAudioRouteGuards()
        backend.exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                equalizer.attachAudioSession(audioSessionId)
                audioEnhance.attach(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // App thread: safe to cache and to re-read the persisted offsets.
                mediaId = mediaItem?.mediaId
                refreshOffsets(mediaItem?.mediaId)
            }
        })
    }

    /**
     * Enforces fail-closed audio route safety (`P1-03` / `P2-04`) for the entire lifetime of the
     * process-owned engine — including background audio and PiP when `Player4Activity` is stopped.
     */
    private fun registerAudioRouteGuards() {
        val mgr = audioManager ?: return
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                enforceSafeBoostRoute()
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                enforceSafeBoostRoute()
            }
        }
        audioDeviceCallback = cb
        runCatching { mgr.registerAudioDeviceCallback(cb, null) }

        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                if (intent?.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    audioEnhance.applyBoostDb(0f)
                }
            }
        }
        noisyReceiver = receiver
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                appContext,
                receiver,
                android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    /** Immediately disables Volume Boost whenever the live route is not positively built-in speaker. */
    fun enforceSafeBoostRoute(): com.skplayer.app.ui.player4.AudioRouteSafety {
        val mgr = audioManager
        val safety = if (mgr != null) {
            com.skplayer.app.ui.player4.VolumeBoostPolicy.evaluateOutputRoute(mgr)
        } else {
            com.skplayer.app.ui.player4.AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE
        }
        if (!safety.boostPermitted && audioEnhance.boostDb > 0f) {
            audioEnhance.applyBoostDb(0f)
        }
        return safety
    }

    fun isClosed(): Boolean = closed

    /** True while the engine is actually playing; read on the app thread only. */
    fun isPlaying(): Boolean =
        !closed && runCatching { backend.exoPlayer.isPlaying }.getOrDefault(false)


    /** The offsets the renderer is currently using: subtitle, then audio. */
    fun currentOffsets(): Pair<Long, Long> = subtitleOffsetMs to audioOffsetMs

    /** Re-reads the persisted sync offsets for [id]; called on the app thread only. */
    fun refreshOffsets(id: String? = mediaId) {
        if (id == null) {
            subtitleOffsetMs = 0L
            audioOffsetMs = 0L
            return
        }
        subtitleOffsetMs = syncPrefs.getLong(SyncOffsetPolicy.key(id, SyncTarget.SUBTITLE), 0L)
        audioOffsetMs = syncPrefs.getLong(SyncOffsetPolicy.key(id, SyncTarget.AUDIO), 0L)
    }

    /**
     * Writes new sync offsets for the current item.
     *
     * The renderer reads the volatile fields on its own threads, and the values are persisted under
     * the same per-media keys [refreshOffsets] reads, so the offset comes back with the video.
     * Called on the app thread only.
     */
    fun setOffsets(subtitleMs: Long, audioMs: Long) {
        subtitleOffsetMs = subtitleMs
        audioOffsetMs = audioMs
        val id = mediaId ?: return
        syncPrefs.edit()
            .putLong(SyncOffsetPolicy.key(id, SyncTarget.SUBTITLE), subtitleMs)
            .putLong(SyncOffsetPolicy.key(id, SyncTarget.AUDIO), audioMs)
            .apply()
    }

    /**
     * Releases the engine and every effect exactly once, then clears the singleton so
     * the next [get] starts clean.
     */
    fun release() {
        synchronized(LOCK) {
            // G5-16: clearing the registries before taking the lock let a concurrent attach()
            // believe it owned an engine that was already going away.
            if (closed) return
            owners.clear()
            serviceOwners.clear()
            closed = true
            mediaId = null
            runCatching { queue.saveNow() }
            audioDeviceCallback?.let { cb -> runCatching { audioManager?.unregisterAudioDeviceCallback(cb) } }
            audioDeviceCallback = null
            noisyReceiver?.let { r -> runCatching { appContext.unregisterReceiver(r) } }
            noisyReceiver = null
            runCatching { audioEnhance.release() }
            runCatching { equalizer.release() }
            runCatching { backend.release() }
            if (instance === this) instance = null
        }
    }

    companion object {
        private val LOCK = Any()

        @Volatile
        private var instance: PlaybackEngineHolder? = null

        /** The live engine, or null when none exists. Never a released player (P3-01). */
        fun peek(): PlaybackEngineHolder? = instance?.takeIf { !it.closed }

        fun isCreated(): Boolean = peek() != null

        /** The engine, creating it if needed. Never returns a closed holder. */
        fun get(context: Context): PlaybackEngineHolder = synchronized(LOCK) {
            val live = instance?.takeIf { !it.closed }
            live ?: PlaybackEngineHolder(context.applicationContext).also { instance = it }
        }

        /** Releases the engine if it exists. Safe when nothing was created. */
        fun releaseIfCreated() {
            synchronized(LOCK) { instance?.takeIf { !it.closed } }?.release()
        }
    }
}
