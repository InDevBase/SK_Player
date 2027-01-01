package com.skplayer.app.ui.player4

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A row of the overflow drawer. */
data class DrawerRow(val label: String, val action: PlayerAction)

sealed interface PlayerAction {
    data class OpenSection(val section: DrawerSection) : PlayerAction
    data class Row(val key: String) : PlayerAction
}

enum class DrawerSection(val title: String, val rows: List<String>) {
    PLAY("Play", listOf("Speed", "Loop one", "Loop All", "Shuffle", "A - B Repeat")),
    DISPLAY("Display", listOf("Video zoom", "Aspect Ratio", "Video information", "Settings")),
    AUDIO("Audio", listOf("Sound Boost", "Equalizer", "Audio Track", "Stereo mode", "AV sync", "Synchronization")),
    SUBTITLE("Subtitle", listOf("Open", "Online subtitles", "Style", "Synchronization", "Panel", "Settings")),
    TOOLS("Tools", listOf("Share", "Delete", "Rename", "Sleep Timer", "Properties", "Settings", "Premium tools")),
}

/** Dialogs and sheets the player can show. Exactly one at a time, like the reference. */
sealed interface PlayerDialog {
    data object Speed : PlayerDialog
    data object AspectRatio : PlayerDialog
    data object VideoZoom : PlayerDialog
    data object AudioTrack : PlayerDialog
    data object AdvancedAudio : PlayerDialog
    data object PremiumTools : PlayerDialog
    data object Stereo : PlayerDialog
    data object Decoder : PlayerDialog
    data object SoundBoost : PlayerDialog
    data object Equalizer : PlayerDialog
    data object SubtitleStyle : PlayerDialog
    data object SubtitleSync : PlayerDialog
    data object AvSync : PlayerDialog
    data object VideoInfo : PlayerDialog
    data object SubtitleTrack : PlayerDialog
    data object SubtitlePanel : PlayerDialog
    data object SleepTimer : PlayerDialog
    data object Properties : PlayerDialog
    data object Settings : PlayerDialog
    data object SettingsPlayback : PlayerDialog
    data object SettingsGestures : PlayerDialog
    data object SettingsCustomization : PlayerDialog
    data object SettingsAdvanced : PlayerDialog
    data class SpecOnly(val title: String, val detail: String) : PlayerDialog
    data object Queue : PlayerDialog
    data object AbRepeat : PlayerDialog
    data object Rename : PlayerDialog
    data object ConfirmDelete : PlayerDialog
}

enum class AspectOption(val label: String) {
    DEFAULT("Default"), R1_1("1:1"), R4_3("4:3"), R16_9("16:9"), R16_10("16:10"),
    R21_9("21:9 (2.33:1)"), R64_27("64:27 (2.37:1)"), R2_21("2.21:1"), R2_35("2.35:1"),
    R2_39("2.39:1"), R5_4("5:4"), CUSTOM("Custom");

    val ratio: Float?
        get() = when (this) {
            DEFAULT, CUSTOM -> null
            R1_1 -> 1f; R4_3 -> 4f / 3f; R16_9 -> 16f / 9f; R16_10 -> 16f / 10f
            R21_9 -> 2.33f; R64_27 -> 2.370f; R2_21 -> 2.21f; R2_35 -> 2.35f
            R2_39 -> 2.39f; R5_4 -> 5f / 4f
        }
}

enum class ZoomMode(val label: String) {
    FIT("Fit to screen"), STRETCH("Stretch"), CROP("Crop"), FULL("100%"), CUSTOM("Custom")
}

enum class LoopMode { OFF, ONE, ALL }

/**
 * Player controller: the Media3 engine plus every piece of playback state the UI shows.
 *
 * One class owns the state so a rotation, a lock or a dialog cannot desynchronise the
 * chrome from the player.
 */
@UnstableApi
class Player4State(
    private val context: Context,
    private val scope: CoroutineScope,
    private val backend: com.skplayer.app.playback.Media3Backend,
    /** True when the engine outlives this screen (background audio). */
    val processOwned: Boolean = false,
    /** Live sync offsets shared with the renderer (see playback.SyncOffsets). */
    private val offsets: com.skplayer.app.playback.SyncOffsets = com.skplayer.app.playback.SyncOffsets(),
    /** What this screen can play: the real library queue, an external file, or the demo set. */
    entries: List<MediaEntry> = MediaEntry.demoEntries(),
    startIndex: Int = 0,
    startPositionMs: Long = 0L,
    /** True when the launch named exactly what to play, so re-attaching would ignore the user. */
    private val explicitSelection: Boolean = false,
    /** True when recreating for an engine-ownership/decoder change: preserve exact pos & pause. */
    private val engineRebuild: Boolean = false,
    private val initialPlayWhenReady: Boolean = true,
    private val initialSubtitlesDisabled: Boolean = false,
    private val initialManualOrientationLandscape: Boolean? = null,
    private val initialSpeed: Float = 1f,
    private val initialZoomMode: ZoomMode = ZoomMode.FIT,
    private val initialZoomScale: Float = 1f,
    private val initialPanX: Float = 0f,
    private val initialPanY: Float = 0f,
    private val initialLocked: Boolean = false,
    /**
     * True during an isolated Settings → Appearance demo style preview.
     * Guarantees zero mutations to real playback queues, history, resume points, or global prefs.
     */
    val ephemeralSession: Boolean = false,
    /**
     * Shared process-owned [AudioEnhance] when [processOwned] is true (`P2-04`), ensuring strictly
     * ONE `LoudnessEnhancer` per audio session across Foreground, PiP, and Background playback.
     */
    private val sharedAudioFx: AudioEnhance? = null,
) {
    /**
     * The queue this screen plays.
     *
     * With background audio the process engine owns the queue, so the service and the screen
     * agree on the order; otherwise this screen owns one over its own engine. Either way the
     * engine timeline *is* the queue, so next/previous, shuffle and repeat are the engine's own
     * behaviour instead of a second bookkeeping layer over a one-item timeline.
     */
    private val queue: com.skplayer.app.playback.PlaybackQueueManager =
        if (processOwned && !ephemeralSession) {
            com.skplayer.app.playback.PlaybackEngineHolder.get(context).queue
        } else {
            com.skplayer.app.playback.PlaybackQueueManager(
                context = context,
                player = backend.exoPlayer,
                persistQueue = !ephemeralSession,
            )
        }

    /** Everything this screen can play, in queue order. */
    var entries: List<MediaEntry> by mutableStateOf(entries)
        private set

    /** Where the first item starts (an external open at 0, a library tap at its history). */
    private val initialStartMs = startPositionMs
    /** Top edge of the bottom chrome band in root coordinates, measured at layout. */
    var chromeTopPx by mutableFloatStateOf(0f)

    /** Single measured hit registry shared across all three player styles. */
    val hitRegistry = ChromeHitRegistry()

    /** Bottom edge and height of the video surface in root coordinates. */
    var videoBottomPx by mutableFloatStateOf(0f)
    var videoHeightPx by mutableFloatStateOf(0f)

    /** Bottom padding applied to the subtitle view, as a fraction of the view height. */
    var subtitlePadFraction by mutableFloatStateOf(0f)

    /** Debug-only handle on the media view so the harness can read the subtitle box. */
    var debugPlayerView: androidx.media3.ui.PlayerView? = null

    /**
     * Component name of the decoder actually in use, e.g. "OMX.google.h264.decoder".
     *
     * Read from the production engine's own decoder probe (`Media3Backend.activeDecoder()`), not
     * from a second selector, so the chrome can never claim a decoder the engine is not using.
     */
    // G7-05: plain getters over a StateFlow never recomposed the dialogs; these are snapshot
    // state, refreshed when the engine reports a decoder.
    var decoderName by mutableStateOf<String?>(null)
        private set

    var decoderKind by mutableStateOf(DecoderInfo.Kind.UNKNOWN)
        private set

    var audioDecoderName by mutableStateOf<String?>(null)
        private set

    /** True when the device supports Picture-in-Picture (controls PiP UI discoverability). */
    var pipSupported by mutableStateOf(false)

    /** Installed by Player4Activity to enter PiP mode directly from player chrome / menu. */
    var onEnterPip: (() -> Unit)? = null

    fun enterPip() {
        if (!pipSupported) return
        closeDrawer()
        dismissDialog()
        onEnterPip?.invoke()
    }

    /** Short truthful badge for the top bar ("HW", "SW", or "DEC" while initializing). */
    fun decoderBadgeText(): String = when (decoderKind) {
        DecoderInfo.Kind.HARDWARE -> "HW"
        DecoderInfo.Kind.SOFTWARE -> "SW"
        DecoderInfo.Kind.UNKNOWN -> "DEC"
    }

    /** Short active audio language badge (e.g. "TA", "EN") when known. */
    fun activeAudioLangShort(): String? =
        selectedAudio?.let { audioGroups.getOrNull(it)?.language }
            ?.let { Player4MediaPolicy.normalizeLanguage(it)?.uppercase() }

    /** Concise active audio chip text for Concept 1/2/3 (e.g. "Tamil", "TA · 5.1", "Audio"). */
    fun activeAudioDisplayName(): String {
        val choice = selectedAudio?.let { audioGroups.getOrNull(it) } ?: return "Off"
        return choice.label
    }

    /** Technical audio telemetry badge for Concept 3 Power Player (e.g. "TA · 5.1" or "EN · 2.0"). */
    /** True when the user explicitly disabled audio tracks in ExoPlayer. */
    fun isAudioExplicitlyDisabled(): Boolean = runCatching {
        exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO)
    }.getOrDefault(false)

    /** True when the file has container audio track(s) that lack a decoder on this device (`R2-02`). */
    val hasUnsupportedAudioTracks: Boolean
        get() = audioGroups.any { !it.supported }

    /** Concise compatibility summary for unsupported audio codec(s) in the current file (`R2-02`). */
    fun unsupportedAudioNotice(): String? {
        val unsup = audioGroups.filter { !it.supported }
        if (unsup.isEmpty()) return null
        val codecs = unsup.map { Player4MediaPolicy.audioCodecDisplayName(it.mimeType) }.distinct().joinToString(", ")
        return if (audioGroups.all { !it.supported }) {
            "This clip contains $codecs audio, which is not supported by this device's built-in decoders."
        } else {
            "Some tracks ($codecs) are not supported by this device's built-in decoders."
        }
    }

    fun activeAudioTelemetry(): String {
        val choice = selectedAudio?.let { audioGroups.getOrNull(it) }
        val firstUnsup = audioGroups.firstOrNull { !it.supported }
        return Player4MediaPolicy.audioTelemetryBadge(
            selectedLanguage = choice?.language,
            selectedChannels = choice?.channelCount ?: -1,
            hasSelectedTrack = choice != null,
            audioExplicitlyDisabled = isAudioExplicitlyDisabled(),
            firstUnsupportedLanguage = firstUnsup?.language,
            firstUnsupportedMimeType = firstUnsup?.mimeType,
        )
    }

    /** Concise video metadata subtitle (e.g. "1080p · H.264 · HW") for Concept 1 & 3 top bars. */
    fun videoMetadataSubtitle(): String {
        val parts = buildList {
            val h = minOf(videoWidth, videoHeight).takeIf { it > 0 }
                ?: exo.videoFormat?.let { minOf(it.width, it.height) }?.takeIf { it > 0 }
            if (h != null) {
                add(
                    when {
                        h >= 2160 -> "4K"
                        h >= 1440 -> "1440p"
                        h >= 1080 -> "1080p"
                        h >= 720 -> "720p"
                        else -> "${h}p"
                    }
                )
            }
            val mime = exo.videoFormat?.sampleMimeType?.lowercase()
            when {
                mime == null -> Unit
                mime.contains("hevc") || mime.contains("h265") -> add("HEVC")
                mime.contains("avc") || mime.contains("h264") -> add("H.264")
                mime.contains("vp9") -> add("VP9")
                mime.contains("av01") -> add("AV1")
            }
            add(decoderBadgeText())
        }
        return parts.joinToString(" · ")
    }

    /** True when the current clip has a persisted user-selected audio track in [Player4Prefs]. */
    fun isAudioTrackSavedForClip(): Boolean =
        prefs.audioSelection(clip.key)?.mode == Player4MediaPolicy.TrackSelectionMode.TRACK

    private fun refreshDecoder() {
        val status = backend.activeDecoder()
        val name = status.codecName
        val kind = when {
            name.isNullOrBlank() -> DecoderInfo.Kind.UNKNOWN
            status.isHardware == true -> DecoderInfo.Kind.HARDWARE
            status.isHardware == false -> DecoderInfo.Kind.SOFTWARE
            else -> DecoderInfo.classify(name)
        }
        if (name != decoderName) decoderName = name
        if (kind != decoderKind) decoderKind = kind
        val aud = backend.activeAudioDecoder()
        if (aud != audioDecoderName) audioDecoderName = aud
    }

    /**
     * The production engine for this screen.
     *
     * The integration build hands in the engine built by `playback.Media3Backend`, so the 4.2
     * chrome runs on exactly the same Media3 stack as the shipped player (same renderers, same
     * decoder fallback, same subtitle/sync path). No second decoder stack is created here.
     */
    val exo: ExoPlayer = backend.exoPlayer
    var stereoMode by backend::stereoMode

    /**
     * The one listener this screen registers (G6-02). detach() removes it, so an engine that
     * outlives the screen does not accumulate listeners from every visit.
     */
    private lateinit var playerListener: Player.Listener


    /** Persistent resume positions, history and player preferences. */
    val prefs = Player4Prefs(context)
    internal val premiumTools = PremiumTools(context)
    private var priorSettings: VideoProfile? = null
    private var profiledItem: String? = null

    private fun snapshotProfile() = VideoProfile(speed, aspect, stereoMode)

    internal fun saveProfile(save: Boolean) {
        if (ephemeralSession) {
            showToast("Preview mode — video profiles are not saved")
            return
        }
        if (!premiumTools.active) return
        premiumTools.save(clip.key, if (save) snapshotProfile() else null)
        if (save && priorSettings == null) {
            priorSettings = VideoProfile(1f, AspectOption.entries.firstOrNull { it.name == prefs.aspectForAll }
                ?: AspectOption.DEFAULT, com.skplayer.app.playback.StereoMode.ORIGINAL)
        }
        profiledItem = clip.key
        showToast(if (save) "Video profile saved" else "Video profile removed")
    }

    private fun applyVideoProfile() {
        if (ephemeralSession) return
        if (profiledItem == clip.key) return
        profiledItem = clip.key
        val profile = premiumTools.profile(clip.key)
        val target = profile ?: priorSettings ?: return
        if (profile == null) priorSettings = null
        else if (priorSettings == null) priorSettings = snapshotProfile()
        applySpeed(target.speed)
        chooseAspect(target.aspect)
        stereoMode = target.stereo
    }

    /** Last position written to disk, so the ticker throttles its writes. */
    private var lastSavedMs = 0L

    /** Identity this screen uses for the process-scoped sleep timer callback. */
    private val sleepOwner = Any()

    init {
        // G6-05: only a screen that owns the engine may start it here. With background audio the
        // engine may be deliberately paused (e.g. from the notification), and opening the screen
        // must not override that.
        if (!processOwned) exo.playWhenReady = true
        // G13-04: the sleep timer must outlive this screen when background audio owns the engine.
        SleepTimer.attach(sleepOwner) { onSleepTimerFired() }
    }

    /**
     * Apply the persisted player preferences.
     *
     * Called once after construction (the properties below are declared later in the class, so an
     * `init` block cannot touch them): the Settings sheet writes these values, so they must come
     * back on the next visit instead of being claimed and forgotten (audit G1-08/G1-09).
     */
    fun applyPreferences() {
        val snap = prefs.snapshot()
        snap.aspectForAll?.let { name ->
            AspectOption.entries.firstOrNull { it.name == name }?.let { aspect = it }
        }
        resumeEnabledState = snap.resumeEnabled
        autoPlayNextState = snap.autoPlayNext
        preferSoftwareDecoderState = snap.preferSoftwareDecoder
        decoderModeState = snap.decoderMode
        volumeBoostEnabledState = snap.volumeBoostEnabled
        preferredAudioLanguageState = snap.preferredAudioLanguage
        customizationState = snap.customization
        autoHideMsState = snap.autoHideMs
        seekStepState = snap.seekStepS
        keepScreenOnState = snap.keepScreenOn
        // Restore the chip state without asking the window to rotate on every open: only an
        // explicit non-zero choice pins the orientation (G4-06 follow-up).
        orientationLockState = snap.orientationLock
        landscapeSeekButtonsState = snap.customization.showSeekButtons
        subtitleSize = snap.subtitleSize
        subtitleColorIndex = snap.subtitleColorIndex
        subtitleBackgroundIndex = snap.subtitleBackgroundIndex
        subtitleRaisedState = snap.subtitleRaised
        refreshAudioRouteSafety(notifyOnPause = false)
        recomputeAuthoritativeVolumePercent()
        if (snap.orientationLock != 0) orientationWriter?.invoke(snap.orientationLock)
        // Restore a sleep timer that was armed before a screen/process recreation.
        sleepTimerMinutes = if (ephemeralSession) 0 else SleepTimer.restore(context)
        applyAutoPlayNextPolicy()
    }

    /**
     * Synchronizes reactive player state with [Player4Prefs] when Main Settings modifies shared
     * preferences while the player is alive. No-op during isolated preview sessions.
     */
    fun syncPreferencesFromStore() {
        if (ephemeralSession) return
        val snap = prefs.snapshot()
        val orientationChanged = orientationLockState != snap.orientationLock
        val boostTurnedOff = volumeBoostEnabledState && !snap.volumeBoostEnabled
        resumeEnabledState = snap.resumeEnabled
        autoPlayNextState = snap.autoPlayNext
        preferSoftwareDecoderState = snap.preferSoftwareDecoder
        decoderModeState = snap.decoderMode
        volumeBoostEnabledState = snap.volumeBoostEnabled
        preferredAudioLanguageState = snap.preferredAudioLanguage
        customizationState = snap.customization
        autoHideMsState = snap.autoHideMs
        seekStepState = snap.seekStepS
        keepScreenOnState = snap.keepScreenOn
        orientationLockState = snap.orientationLock
        landscapeSeekButtonsState = snap.customization.showSeekButtons
        subtitleSize = snap.subtitleSize
        subtitleColorIndex = snap.subtitleColorIndex
        subtitleBackgroundIndex = snap.subtitleBackgroundIndex
        subtitleRaisedState = snap.subtitleRaised
        if (boostTurnedOff) {
            audioFx.applyBoostDb(0f)
            recomputeAuthoritativeVolumePercent()
        }
        applyAutoPlayNextPolicy()
        if (orientationChanged) {
            manualOrientationLandscape = null
            applyEffectiveOrientation()
            orientationWriter?.invoke(snap.orientationLock)
        }
        refreshDialog()
    }

    /**
     * Responds live to Premium entitlement changes (initialization, purchase, restore, refund,
     * revocation) during active playback WITHOUT interrupting video, position, tracks, speed, or queue.
     */
    fun onEntitlementChanged(premiumActive: Boolean, fellBackToDefault: Boolean) {
        if (!premiumActive) {
            if (holdSpeed) {
                runCatching { exo.setPlaybackSpeed(Behaviour.SPEED_HOLD) }
            }
            if (dialog == PlayerDialog.PremiumTools || dialog == PlayerDialog.Equalizer) {
                refreshDialog()
            }
            if (fellBackToDefault) {
                showToast("Premium inactive — switched to Professional Power")
            }
        } else if (dialog == PlayerDialog.PremiumTools || dialog == PlayerDialog.Equalizer) {
            refreshDialog()
        }
    }

    /** Last applied Media3 pause-at-end setting, so polling never repeats the setter. */
    private var appliedPauseAtEnd: Boolean? = null

    /**
     * B2 Playback setting: Auto Play Next off pauses at the end of the current clip when loop is
     * OFF. Media3 handles the pause natively; Loop One / Loop All keep their explicit behaviour.
     */
    private fun applyAutoPlayNextPolicy() {
        val pause = Player4MediaPolicy.pauseAtEndOfMediaItems(
            autoPlayNext = autoPlayNextState,
            loopOff = loopMode == LoopMode.OFF,
        )
        if (appliedPauseAtEnd == pause) return
        appliedPauseAtEnd = pause
        runCatching { exo.setPauseAtEndOfMediaItems(pause) }
    }

    /** Single authoritative audio post-processing pipeline (`P2-04`). */
    val audioFx: AudioEnhance = sharedAudioFx ?: AudioEnhance(attachEqualizer = true)
    private val ownsAudioFx: Boolean = sharedAudioFx == null

    val boostDb: Float get() = audioFx.boostDb
    val boostAvailable: Boolean get() = audioFx.boostAvailable
    val eqAvailable: Boolean get() = audioFx.eqAvailable

    /** Last audio session the renderer reported; 0 until playback starts. */
    var audioSessionId by mutableIntStateOf(0)
        private set

    fun audioFxError(): String? = audioFx.boostError ?: audioFx.eqError
    fun setBoostDb(db: Float) {
        refreshAudioRouteSafety(notifyOnPause = false)
        if (db > 0f && !audioRouteSafety.boostPermitted) {
            audioFx.applyBoostDb(0f)
            recomputeAuthoritativeVolumePercent()
            showToast(routeBlockedMessage())
            return
        }
        val confirmed = audioFx.applyBoostDb(db)
        if (confirmed > 0f && !volumeBoostEnabledState) {
            volumeBoostEnabledState = true
            if (!ephemeralSession) prefs.volumeBoostEnabled = true
        }
        recomputeAuthoritativeVolumePercent()
    }
    fun chooseEqPreset(index: Int) = audioFx.choosePreset(index)
    fun setEqBand(band: Int, level: Short) = audioFx.setBandLevel(band, level)

    // subtitle appearance chosen in the style sheet, persisted in Player4Prefs (UX-06) and applied by PlayerScreen
    var subtitleColorIndex by mutableIntStateOf(0)
        private set
    var subtitleBackgroundIndex by mutableIntStateOf(0)
        private set
    private var subtitleRaisedState by mutableStateOf(false)
    var subtitleRaised: Boolean
        get() = subtitleRaisedState
        set(value) {
            subtitleRaisedState = value
            if (!ephemeralSession) prefs.subtitleRaised = value
        }

    fun chooseSubtitleColor(index: Int) {
        val clamped = index.coerceIn(0, 2)
        subtitleColorIndex = clamped
        if (!ephemeralSession) prefs.subtitleColorIndex = clamped
    }
    fun chooseSubtitleBackground(index: Int) {
        val clamped = index.coerceIn(0, 1)
        subtitleBackgroundIndex = clamped
        if (!ephemeralSession) prefs.subtitleBackgroundIndex = clamped
    }

    /** Playlist the queue dialog and next/previous act on. */
    // G14-01: seeded from the intent, otherwise every library tap played the first item while the
    // resume position of the tapped item was applied to it.
    var queueIndex by mutableIntStateOf(Player4MediaPolicy.clampIndex(entries.size, startIndex))
        private set

    fun nextClip() {
        // The engine timeline is the real queue now, so Media3's own shuffle/repeat/next apply.
        if (exo.mediaItemCount == 0) return
        queue.next()
        syncQueueState()
    }

    fun previousClip() {
        if (exo.mediaItemCount == 0) return
        queue.previous()
        syncQueueState()
    }

    /** Mirrors the engine's current item back into this screen's state. */
    private fun syncQueueState() {
        val index = runCatching { exo.currentMediaItemIndex }.getOrDefault(0)
        val uri = runCatching { exo.currentMediaItem?.mediaId }.getOrNull()
        val engineCount = runCatching { exo.mediaItemCount }.getOrDefault(0)
        // G20-08: the index fallback is only authoritative when the engine timeline is this
        // screen's list. A restored background timeline with a different length must not
        // overwrite the displayed title with an unrelated entry.
        val entry = Player4MediaPolicy.resolveQueueEntry(entries, uri, index, engineCount)
        if (entry != null) {
            val entryIndex = entries.indexOfFirst { it.key == entry.key }.takeIf { it >= 0 } ?: index
            if (entry.key != clip.key) {
                clip = entry
                loadOffsets(entry.key)
            }
            queueIndex = entryIndex
        }
        durationMs = runCatching { exo.duration }.getOrDefault(0L).coerceAtLeast(0L)
        positionMs = runCatching { exo.currentPosition }.getOrDefault(0L)
        isPlaying = runCatching { exo.isPlaying }.getOrDefault(false)
        // G12-04: speed, shuffle and repeat are restored by the engine from the persisted queue, so
        // the chrome has to read them back instead of showing its own one-way defaults.
        // G13-03: never overwrite the hold-to-2x UI speed with the engine's own value.
        if (!holdSpeed) {
            runCatching { exo.playbackParameters.speed }.getOrNull()?.let { if (it != speed) speed = it }
        }
        if (entry != null) applyVideoProfile()
        runCatching { exo.shuffleModeEnabled }.getOrNull()?.let { if (it != shuffle) shuffle = it }
        runCatching { exo.repeatMode }.getOrNull()?.let { mode ->
            val ui = when (mode) {
                Player.REPEAT_MODE_ONE -> LoopMode.ONE
                Player.REPEAT_MODE_ALL -> LoopMode.ALL
                else -> LoopMode.OFF
            }
            if (ui != loopMode) loopMode = ui
        }
        applyAutoPlayNextPolicy()
        refreshTracks()
        refreshDecoder()
    }

    /** Real share sheet for the current item (the media itself when it is a shareable URI). */
    /** Validates then renames the current file through MediaStore off the main thread. */
    fun renameCurrent(newTitle: String): Boolean {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            showToast("Name cannot be empty")
            return false
        }
        val uri = android.net.Uri.parse(clip.uri)
        val targetKey = clip.key
        val targetTitle = clip.title
        if (!Player4MediaPolicy.canModify(clip.uri)) {
            showToast("Bundled demo clip cannot be renamed")
            return false
        }
        scope.launch {
            val io = withContext(Dispatchers.IO) {
                val app = context.applicationContext
                try {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, trimmed)
                    }
                    val rows = app.contentResolver.update(uri, values, null, null)
                    if (rows > 0) {
                        Pair(true, null)
                    } else {
                        val sender = if (android.os.Build.VERSION.SDK_INT >= 30) {
                            runCatching {
                                android.provider.MediaStore.createWriteRequest(
                                    app.contentResolver, listOf(uri),
                                ).intentSender
                            }.getOrNull()
                        } else null
                        Pair(false, sender)
                    }
                } catch (error: Exception) {
                    val recoverable = if (android.os.Build.VERSION.SDK_INT >= 29) {
                        (error as? android.app.RecoverableSecurityException)?.userAction?.actionIntent?.intentSender
                    } else null
                    val sender = recoverable ?: if (android.os.Build.VERSION.SDK_INT >= 30) {
                            runCatching {
                                android.provider.MediaStore.createWriteRequest(
                                    app.contentResolver, listOf(uri),
                                ).intentSender
                            }.getOrNull()
                        } else null
                    Pair(false, sender)
                }
            }
            val (done, sender) = io
            if (done) {
                val renamed = clip.copy(title = trimmed)
                clip = renamed
                entries = entries.map { if (it.key == targetKey) it.copy(title = trimmed) else it }
                showToast("Renamed to $trimmed")
            } else if (sender != null) {
                pendingRename = trimmed
                pendingTargetUri = uri.toString()
                pendingTargetTitle = targetTitle
                pendingSystemAction = sender
            } else {
                showToast("This file could not be renamed")
            }
        }
        return true
    }

    /** A pending system delete/write confirmation, launched by the activity. */
    var pendingSystemAction by mutableStateOf<android.content.IntentSender?>(null)
        private set

    /** Name waiting for the system write consent, when Android asks for it. */
    var pendingRename by mutableStateOf<String?>(null)
        private set

    /**
     * The item a pending consent belongs to (G12-02).
     *
     * The user can switch videos while the system dialog is up, so applying the consent to
     * "whatever is playing now" renamed or deleted the wrong file.
     */
    private var pendingTargetUri: String? = null
    private var pendingTargetTitle: String? = null

    fun clearPendingSystemAction() {
        pendingSystemAction = null
        pendingRename = null
        pendingTargetUri = null
        pendingTargetTitle = null
    }

    /** Re-applies a rename after the user granted the system write consent (off-main). */
    fun applyPendingRename() {
        val name = pendingRename ?: return
        val target = pendingTargetUri ?: clip.uri
        pendingRename = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                    }
                    val rows = context.applicationContext.contentResolver.update(
                        android.net.Uri.parse(target), values, null, null,
                    )
                    if (rows > 0) null else "rename refused (0 rows)"
                } catch (error: Exception) {
                    "rename failed: " + error::class.java.simpleName
                }
            }
            if (result == null) {
                entries = entries.map { if (it.key == target) it.copy(title = name) else it }
                if (clip.key == target) clip = clip.copy(title = name)
                showToast("Renamed to $name")
                lastError = null
            } else {
                lastError = result
                showToast("The system did not allow renaming this file")
            }
        }
    }

    /**
     * Deletes the current file.
     *
     * Android 10+ hands back a confirmation `IntentSender` for files the app did not create; the
     * activity launches it, so this is a real user-confirmed system delete rather than an app-level
     * hide.
     */
    fun deleteCurrent() {
        val uri = android.net.Uri.parse(clip.uri)
        val title = clip.title
        if (!Player4MediaPolicy.canModify(clip.uri)) {
            showToast("Bundled demo clip cannot be deleted")
            return
        }
        scope.launch {
            val io = withContext(Dispatchers.IO) {
                val app = context.applicationContext
                try {
                    val rows = app.contentResolver.delete(uri, null, null)
                    if (rows > 0) Pair(true, null)
                    else {
                        val sender = if (android.os.Build.VERSION.SDK_INT >= 30) {
                            runCatching {
                                android.provider.MediaStore.createDeleteRequest(
                                    app.contentResolver, listOf(uri),
                                ).intentSender
                            }.getOrNull()
                        } else null
                        Pair(false, sender)
                    }
                } catch (error: Exception) {
                    val recoverable = if (android.os.Build.VERSION.SDK_INT >= 29) {
                        (error as? android.app.RecoverableSecurityException)?.userAction?.actionIntent?.intentSender
                    } else null
                    val sender = recoverable ?: if (android.os.Build.VERSION.SDK_INT >= 30) {
                            runCatching {
                                android.provider.MediaStore.createDeleteRequest(
                                    app.contentResolver, listOf(uri),
                                ).intentSender
                            }.getOrNull()
                        } else null
                    Pair(false, sender)
                }
            }
            val (done, sender) = io
            if (done) {
                showToast("Deleted $title")
                afterDelete(uri.toString())
            } else if (sender != null) {
                pendingTargetUri = uri.toString()
                pendingTargetTitle = title
                pendingSystemAction = sender
            } else {
                showToast("This file could not be deleted")
            }
        }
    }

    /** Re-runs the delete after the user granted the system consent (off-main). */
    fun applyPendingDelete() {
        val target = pendingTargetUri ?: clip.uri
        val title = pendingTargetTitle ?: clip.title
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val rows = context.applicationContext.contentResolver.delete(
                        android.net.Uri.parse(target), null, null,
                    )
                    if (rows > 0) null else "delete refused (0 rows)"
                } catch (error: Exception) {
                    "delete failed: " + error::class.java.simpleName
                }
            }
            if (result == null) {
                showToast("Deleted $title")
                afterDelete(target)
            } else {
                lastError = result
                showToast("This file could not be deleted")
            }
        }
    }

    /** After a confirmed delete: drop the item from the queue and move on. */
    fun afterDelete(deletedUri: String = clip.uri) {
        val index = entries.indexOfFirst { it.key == deletedUri }
        val remaining = entries.filterNot { it.key == deletedUri }
        com.skplayer.app.data.VideoRepository.invalidate()
        if (remaining.isEmpty()) {
            entries = emptyList()
            // The deleted item could be the one on screen: drop the timeline as well instead of
            // leaving the engine playing a file that no longer exists.
            runCatching { queue.setAll(emptyList(), 0) }
            runCatching { exo.stop() }
            return
        }
        // G20-05: deleting a non-current item must not re-prepare (and visibly re-buffer) the
        // video that is playing. Only the timeline shrinks; removing the current item rebuilds
        // and starts the next one.
        val deletingCurrent = deletedUri == clip.key
        val engineCount = runCatching { exo.mediaItemCount }.getOrDefault(0)
        if (Player4MediaPolicy.shouldRemoveInPlace(deletingCurrent, index, entries.size, engineCount)) {
            entries = remaining
            runCatching { queue.removeAt(index) }
            queueIndex = queueIndex.coerceIn(0, remaining.lastIndex)
            syncQueueState()
            return
        }
        entries = remaining
        setQueue(remaining, index.coerceIn(0, remaining.lastIndex), 0L)
    }

    fun shareCurrent() {
        val uri = android.net.Uri.parse(clip.uri)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            // G20-06: an http(s)/rtsp source is shared as a URL, not as a fake EXTRA_STREAM.
            if (Player4MediaPolicy.shareKind(clip.uri) == Player4MediaPolicy.ShareKind.VIDEO) {
                type = "video/*"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                val text = if (uriIsNetwork(uri)) {
                    "${clip.title}\n${clip.uri}"
                } else {
                    "SK Player 4.2 · ${clip.title} (${clip.description})"
                }
                putExtra(android.content.Intent.EXTRA_TEXT, text)
            }
            putExtra(android.content.Intent.EXTRA_SUBJECT, clip.title)
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(
                android.content.Intent.createChooser(send, "Share ${clip.title}")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { showToast("No app can share this file") }
    }

    private fun uriIsNetwork(uri: android.net.Uri): Boolean =
        uri.scheme?.lowercase() in setOf("http", "https", "rtsp", "rtmp", "udp")

    fun playQueueItem(index: Int) {
        if (index !in entries.indices) return
        queueIndex = index
        queue.playAt(index)
        clip = entries[index]
        prefs.markWatched(entries[index].key)
        loadOffsets(entries[index].key)
    }

    /**
     * Replaces the queue (a different library folder or an external open).
     *
     * [startPlaying] is true for an explicit user open (library tap, external VIEW, picker): the
     * user asked to play this, so a paused restored engine must not make it start paused. `null`
     * keeps the previous play/pause state (e.g. rebuilding the queue after deleting the current
     * item), and the notification's pause is still preserved by the adopt path.
     */
    fun setQueue(
        newEntries: List<MediaEntry>,
        index: Int,
        startMs: Long = 0L,
        startPlaying: Boolean? = null,
        preserveManualOrientation: Boolean = false,
    ) {
        entries = newEntries
        val safeIndex = index.coerceIn(0, (newEntries.size - 1).coerceAtLeast(0))
        val items = newEntries.map {
            com.skplayer.app.playback.QueueItem(
                uri = it.uri,
                title = it.title,
                subtitleUri = it.subtitleUri,
                subtitleMime = it.subtitleMime,
            )
        }
        val hadMedia = runCatching { exo.mediaItemCount > 0 }.getOrDefault(false)
        val wasPlaying = when {
            startPlaying != null -> startPlaying
            hadMedia -> runCatching { exo.playWhenReady }.getOrDefault(true)
            else -> true
        }
        newEntries.getOrNull(safeIndex)?.let {
            clip = it
            videoWidth = it.width
            videoHeight = it.height
        }
        backend.noteMediaId(clip.key)
        queue.setAll(items, safeIndex, startMs)
        queueIndex = safeIndex
        if (!preserveManualOrientation) {
            manualOrientationLandscape = null
        }
        applyEffectiveOrientation()
        prepareTrackRestoreForClip(clip.key)
        exo.prepare()
        exo.playWhenReady = wasPlaying
        syncQueueState()
    }

    /**
     * Opens an explicit queue request (a library tap, an external open or a new intent).
     *
     * Applies the [Player4MediaPolicy.StartPolicy] convention and always starts playback: in
     * background-audio mode the shared process engine can have a paused timeline restored by a
     * previous session, and an explicit open must not inherit that pause.
     */
    fun openQueue(
        newEntries: List<MediaEntry>,
        index: Int,
        startMs: Long,
        isEngineRebuild: Boolean = false,
        rebuildPlayWhenReady: Boolean = true,
    ) {
        val plan = Player4MediaPolicy.planOpenQueue(
            startMs = startMs,
            isEngineRebuild = isEngineRebuild,
            rebuildPlayWhenReady = rebuildPlayWhenReady,
        )
        val safeIndex = index.coerceIn(0, (newEntries.size - 1).coerceAtLeast(0))
        val selected = newEntries.getOrNull(safeIndex)
        // "Play from beginning" / Replay must discard the old resume record immediately: if the
        // user exits before the first 2 s checkpoint, the previous position must not return.
        if (!ephemeralSession && plan.shouldClearResume && selected != null) {
            prefs.clearPosition(selected.key)
        }
        // SEC-01 / S-10 / S-11: Warn inside the 4.2 player on external or pasted cleartext HTTP
        // and inline-credential links without blocking playback.
        if (!isEngineRebuild && selected != null) {
            when {
                com.skplayer.app.data.UriSafety.hasCredentials(selected.uri) ->
                    showToast("Link contains inline credentials — avoid sharing")
                com.skplayer.app.StreamLinks.isInsecure(selected.uri) ->
                    showToast("Unencrypted HTTP link — stream is not encrypted")
            }
        }
        setQueue(
            newEntries = newEntries,
            index = index,
            startMs = plan.startAtMs,
            startPlaying = plan.startPlaying,
            preserveManualOrientation = isEngineRebuild,
        )
        if (!plan.startPlaying) {
            isPlaying = false
            positionMs = plan.startAtMs
        }
        if (!ephemeralSession && plan.shouldSeekSavedResume && selected != null) {
            val resume = prefs.resumeAt(selected.key)
            if (resume > 0L) exo.seekTo(resume)
        }
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // ---- navigation (so the debug bridge can open a clip deterministically) ----

    // ---- media ----
    var clip by mutableStateOf(
        entries.getOrNull(Player4MediaPolicy.clampIndex(entries.size, startIndex))
            ?: MediaEntry.demoEntries().first()
    )
        private set
    var isPlaying by mutableStateOf(true); private set
    var isBuffering by mutableStateOf(false); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var bufferedMs by mutableLongStateOf(0L); private set

    // ---- chrome ----
    var chromeVisible by mutableStateOf(true); private set
    /** Debug capture aid: while true the chrome never auto-hides (see DebugBridge). */
    var holdChrome by mutableStateOf(false)
    var locked by mutableStateOf(false); private set
    var drawerSection by mutableStateOf<DrawerSection?>(null); private set
    var drawerOpen by mutableStateOf(false); private set
    var dialog by mutableStateOf<PlayerDialog?>(null); private set
    var toast by mutableStateOf<String?>(null); private set

    // ---- gesture feedback ----
    var hudBrightness by mutableStateOf<Float?>(null); private set
    var hudVolume by mutableStateOf<Float?>(null); private set
    var hudVolumePercent by mutableStateOf<Int?>(null); private set
    var hudZoom by mutableStateOf<Float?>(null); private set
    var seekPreviewMs by mutableLongStateOf(-1L); private set
    var seekDeltaSeconds by mutableFloatStateOf(0f); private set
    var doubleTapFlash by mutableStateOf<DoubleTapFlash?>(null); private set
    var holdSpeed by mutableStateOf(false); private set
    var unlockChipVisible by mutableStateOf(false); private set

    // ---- video dimensions & video-aware orientation ----
    var videoWidth by mutableIntStateOf(clip.width); private set
    var videoHeight by mutableIntStateOf(clip.height); private set
    var manualOrientationLandscape by mutableStateOf<Boolean?>(null); private set

    // ---- playback options ----
    var speed by mutableFloatStateOf(1f); private set
    var loopMode by mutableStateOf(LoopMode.OFF); private set
    var shuffle by mutableStateOf(false); private set
    var aspect by mutableStateOf(AspectOption.DEFAULT); private set
    var zoomMode by mutableStateOf(ZoomMode.FIT); private set
    var zoomScale by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f); private set
    var panY by mutableFloatStateOf(0f); private set
    var brightness by mutableFloatStateOf(0.5f); private set

    /** True once a brightness gesture set the level; before that the system value wins (G6-04). */
    var brightnessTouched = false
        private set
    var volume by mutableFloatStateOf(0.5f); private set
    /** Single authoritative 0..200% UI volume derived strictly from live system volume + confirmed gain (`P1-02`). */
    var volumePercent by mutableIntStateOf(50); private set
    /** Fail-closed audio output route classification (`P1-03`). Defaults unsafe until verified. */
    var audioRouteSafety by mutableStateOf(AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE); private set
    /** True whenever boost must be blocked (external ear-worn/BT/USB device OR unknown route). */
    val externalHearingDevice: Boolean get() = !audioRouteSafety.boostPermitted
    private var hudClearJob: Job? = null
    var abStartMs by mutableLongStateOf(-1L); private set
    var abEndMs by mutableLongStateOf(-1L); private set
    var sleepTimerMinutes by mutableIntStateOf(0); private set
    var subtitleSize by mutableFloatStateOf(1f); private set
    /** Subtitle timing offset, applied by the renderer on the next cue. */
    var subtitleOffsetMs by mutableLongStateOf(0L); private set

    /** Audio timing offset; positive delays audio. */
    var audioOffsetMs by mutableLongStateOf(0L); private set

    /**
     * Where offset changes go when the engine is not this screen's (GLM G4-04).
     *
     * The screen-owned backend reads the shared SyncOffsets object directly, but a process-owned
     * engine was built with the holder's own fields, so the dialog would otherwise only move its
     * own labels. The activity installs a writer in that case.
     */
    var syncWriter: ((subtitleMs: Long, audioMs: Long) -> Unit)? = null

    fun nudgeSubtitleOffset(deltaMs: Long) {
        subtitleOffsetMs = Player4MediaPolicy.clampOffset(SyncKind.SUBTITLE, subtitleOffsetMs + deltaMs)
        offsets.subtitleMs = subtitleOffsetMs
        syncWriter?.invoke(subtitleOffsetMs, audioOffsetMs)
        // Persist per item as well: the process engine already stores its own copy, but a
        // screen-owned engine had no memory of the choice after leaving the player.
        if (!processOwned && !ephemeralSession) prefs.subtitleOffsetMs(clip.key, subtitleOffsetMs)
        showToast("Subtitle " + (if (subtitleOffsetMs >= 0) "+" else "") + subtitleOffsetMs / 1000.0 + "s")
    }

    fun nudgeAudioOffset(deltaMs: Long) {
        val requested = audioOffsetMs + deltaMs
        audioOffsetMs = Player4MediaPolicy.clampOffset(SyncKind.AUDIO, requested).coerceAtLeast(0L)
        offsets.audioMs = audioOffsetMs
        syncWriter?.invoke(subtitleOffsetMs, audioOffsetMs)
        if (!processOwned && !ephemeralSession) prefs.audioOffsetMs(clip.key, audioOffsetMs)
        showToast(
            if (requested < 0L) "Audio delay can't be negative — using 0 ms"
            else "Audio +${audioOffsetMs}ms"
        )
    }

    /** Restores this item's saved offsets when it is opened. */
    private fun loadOffsets(key: String) {
        if (ephemeralSession) {
            subtitleOffsetMs = 0L
            audioOffsetMs = 0L
            offsets.subtitleMs = 0L
            offsets.audioMs = 0L
            return
        }
        // G12-03: the process engine keeps its own copy of the offsets (same SHA-256 keys, its own
        // file). Reading it when it owns the engine keeps the two stores from disagreeing after a
        // mode switch.
        val fromHolder = if (processOwned) {
            runCatching {
                val holder = com.skplayer.app.playback.PlaybackEngineHolder.get(context)
                holder.refreshOffsets(holder.backend.exoPlayer.currentMediaItem?.mediaId)
                holder.currentOffsets()
            }.getOrNull()
        } else {
            null
        }
        val sub = fromHolder?.first ?: prefs.subtitleOffsetMs(key)
        val av = fromHolder?.second ?: prefs.audioOffsetMs(key)
        subtitleOffsetMs = sub
        audioOffsetMs = av.coerceAtLeast(0L)
        offsets.subtitleMs = sub
        offsets.audioMs = av
        syncWriter?.invoke(sub, av)
    }
    var showRemaining by mutableStateOf(false); private set

    // Geometry of the seek row, measured by the chrome so a drag that starts on the bar can map the
    // finger to an absolute position (GLM G4-09). Zero until the chrome has been laid out once.
    var seekRowTopPx by mutableFloatStateOf(0f)
    var seekRowHeightPx by mutableFloatStateOf(0f)
    var seekBarLeftPx by mutableFloatStateOf(0f)
    var seekBarRightPx by mutableFloatStateOf(0f)

    /** Bottom edge of the toolbar band in root coordinates (G9-04). */
    var topBandBottomPx by mutableFloatStateOf(0f)

    /** True when [y] is over the visible chrome rather than the video surface. */
    fun isOnChrome(y: Float): Boolean =
        chromeVisible &&
            ((topBandBottomPx > 0f && y <= topBandBottomPx) ||
                (seekRowTopPx > 0f && y >= seekRowTopPx))

    /** True when a touch at [y] is inside the seek row of the visible chrome. */
    fun isOnSeekRow(y: Float): Boolean =
        chromeVisible && seekRowHeightPx > 0f &&
            y >= seekRowTopPx && y <= seekRowTopPx + seekRowHeightPx

    // Settings that change behaviour (Settings screen). G4-06: each write is persisted here, so the
    // sheet and Player4Prefs cannot drift apart, and the activity applies what it must enforce.
    private var resumeEnabledState by mutableStateOf(true)
    var resumeEnabled: Boolean
        get() = resumeEnabledState
        set(value) {
            resumeEnabledState = value
            if (!ephemeralSession) prefs.resumeEnabled = value
        }

    private var autoPlayNextState by mutableStateOf(true)
    var autoPlayNext: Boolean
        get() = autoPlayNextState
        set(value) {
            autoPlayNextState = value
            if (!ephemeralSession) prefs.autoPlayNext = value
            applyAutoPlayNextPolicy()
        }

    private var preferSoftwareDecoderState by mutableStateOf(false)
    val preferSoftwareDecoder: Boolean
        get() = preferSoftwareDecoderState

    private var decoderModeState by mutableStateOf(DecoderMode.AUTO)
    val decoderMode: DecoderMode
        get() = decoderModeState

    private var volumeBoostEnabledState by mutableStateOf(VolumeBoostPolicy.DEFAULT_ENABLED)
    val volumeBoostEnabled: Boolean
        get() = volumeBoostEnabledState

    private var preferredAudioLanguageState by mutableStateOf<String?>(null)
    val preferredAudioLanguage: String?
        get() = preferredAudioLanguageState

    private var customizationState by mutableStateOf(PlayerCustomization.DEFAULT)
    val customization: PlayerCustomization
        get() = customizationState

    fun updateCustomization(transform: (PlayerCustomization) -> PlayerCustomization) {
        val next = transform(customizationState)
        customizationState = next
        landscapeSeekButtonsState = next.showSeekButtons
        if (!ephemeralSession) prefs.playerCustomization = next
        showChrome()
    }

    fun resetCustomization() {
        customizationState = PlayerCustomization.DEFAULT
        landscapeSeekButtonsState = PlayerCustomization.DEFAULT.showSeekButtons
        if (!ephemeralSession) prefs.resetPlayerCustomization()
        showToast("Player controls reset to default")
        showChrome()
    }

    fun setPreferredAudioLanguage(langCode: String?) {
        val clean = langCode?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        preferredAudioLanguageState = clean
        if (!ephemeralSession) prefs.preferredAudioLanguage = clean
        showToast(
            if (clean == null) "Preferred audio: Video default"
            else "Preferred audio: ${Player4MediaPolicy.languageDisplayName(clean) ?: clean.uppercase()}"
        )
    }

    fun maxVolumePercent(): Int = VolumeBoostPolicy.maxPercent(
        boostEnabled = volumeBoostEnabledState,
        routeSafety = audioRouteSafety,
        boostEffectAvailable = boostAvailable,
    )

    private fun routeBlockedMessage(): String = when (audioRouteSafety) {
        AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE -> "Volume boost paused on headphones/Bluetooth"
        AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE -> "Volume boost paused — audio output route unverified"
        AudioRouteSafety.SAFE_BUILTIN_SPEAKER -> "Volume boost unavailable on this output"
    }

    fun setVolumeBoostEnabled(enabled: Boolean) {
        volumeBoostEnabledState = enabled
        if (!ephemeralSession) prefs.volumeBoostEnabled = enabled
        if (!enabled) {
            audioFx.applyBoostDb(0f)
            recomputeAuthoritativeVolumePercent()
            showToast("Volume boost off")
        } else {
            refreshAudioRouteSafety(notifyOnPause = false)
            if (!audioRouteSafety.boostPermitted) {
                audioFx.applyBoostDb(0f)
                recomputeAuthoritativeVolumePercent()
                showToast(routeBlockedMessage())
            } else if (!boostAvailable) {
                recomputeAuthoritativeVolumePercent()
                showToast("Volume boost unavailable on this audio output")
            } else {
                recomputeAuthoritativeVolumePercent()
                showToast("Volume boost up to 200% ready")
            }
        }
    }

    fun resetVolumeBoost() {
        audioFx.applyBoostDb(0f)
        recomputeAuthoritativeVolumePercent()
        showToast("Volume boost reset to 100%")
    }

    /** Fail-closed live audio route evaluation (`P1-03`). Immediately zeroes boost on unsafe/unknown route. */
    fun refreshAudioRouteSafety(notifyOnPause: Boolean = true) {
        val safety = VolumeBoostPolicy.evaluateOutputRoute(audioManager)
        audioRouteSafety = safety
        if (!safety.boostPermitted && audioFx.boostDb > 0f) {
            audioFx.applyBoostDb(0f)
            recomputeAuthoritativeVolumePercent()
            if (notifyOnPause) {
                showToast(routeBlockedMessage())
            }
        } else {
            recomputeAuthoritativeVolumePercent()
        }
    }

    fun refreshExternalAudioOutput(notifyOnPause: Boolean = true) =
        refreshAudioRouteSafety(notifyOnPause = notifyOnPause)

    /**
     * Single authoritative volume state computation (`P1-02`): derives [volume] and [volumePercent]
     * strictly from live `STREAM_MUSIC` system volume + confirmed [AudioEnhance.boostDb].
     */
    fun recomputeAuthoritativeVolumePercent() {
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
            val sysFraction = cur.toFloat() / max.toFloat()
            volume = sysFraction
            val boostAllowed = volumeBoostEnabledState && audioRouteSafety.boostPermitted && boostAvailable
            if ((!boostAllowed || cur < max) && audioFx.boostDb > 0f) {
                audioFx.applyBoostDb(0f)
            }
            volumePercent = VolumeBoostPolicy.toUiPercent(
                systemFraction = sysFraction,
                boostDb = audioFx.boostDb,
                boostAllowed = boostAllowed,
            )
        }
    }

    fun syncSystemVolume() = recomputeAuthoritativeVolumePercent()

    /**
     * Applies a requested 0..200% volume level safely across `STREAM_MUSIC` (0..100%) and
     * bounded `LoudnessEnhancer` amplification (101..200%).
     *
     * Truthfulness invariant (`P1-02`): [volumePercent] and the HUD are ALWAYS recomputed from
     * actual system volume + confirmed effect read-back — never set blindly to [requestedPercent].
     */
    fun setVolumePercent(requestedPercent: Int, showHud: Boolean = false) {
        refreshAudioRouteSafety(notifyOnPause = false)
        val cap = maxVolumePercent()
        val clamped = requestedPercent.coerceIn(0, cap)
        val sysFraction = VolumeBoostPolicy.percentToSystemFraction(clamped)
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetIdx = (sysFraction * max).roundToInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
        }
        val targetDb = if (clamped > VolumeBoostPolicy.NORMAL_MAX_PERCENT) {
            VolumeBoostPolicy.percentToBoostDb(clamped)
        } else {
            0f
        }
        val confirmedDb = audioFx.applyBoostDb(targetDb)
        recomputeAuthoritativeVolumePercent()
        if (requestedPercent > VolumeBoostPolicy.NORMAL_MAX_PERCENT && confirmedDb <= 0.05f) {
            if (!audioRouteSafety.boostPermitted) {
                showToast(routeBlockedMessage())
            } else if (!boostAvailable) {
                showToast("Volume boost unavailable on this output")
            }
        }
        if (showHud) flashVolumeHud(volumePercent)
    }

    private fun flashVolumeHud(percent: Int) {
        val authoritative = percent.coerceIn(0, VolumeBoostPolicy.BOOST_MAX_PERCENT)
        hudVolumePercent = authoritative
        hudVolume = (authoritative / 100f).coerceIn(0f, 1f)
        hudBrightness = null
        hudZoom = null
        hudClearJob?.cancel()
        hudClearJob = scope.launch {
            delay(1800)
            hudVolumePercent = null
            hudVolume = null
        }
    }

    /**
     * Keeps physical Volume Up / Volume Down buttons synchronized with the 0..200% boost range.
     * Returns `true` when this screen handled the step inside the 101..200% boost band, or `false`
     * so Android handles normal 0..100% system volume natively (followed by immediate sync).
     */
    fun onHardwareVolumeKey(isVolumeUp: Boolean): Boolean {
        refreshAudioRouteSafety(notifyOnPause = false)
        val max = runCatching { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
            .getOrDefault(15)
        val cur = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max) }
            .getOrDefault(0)
        val boostAllowed = volumeBoostEnabledState && audioRouteSafety.boostPermitted && boostAvailable
        if (!isVolumeUp && audioFx.boostDb > 0.05f) {
            val nextPct = (volumePercent - 15).coerceAtLeast(VolumeBoostPolicy.NORMAL_MAX_PERCENT)
            setVolumePercent(nextPct, showHud = true)
            return true
        }
        if (isVolumeUp && cur >= max && boostAllowed) {
            val nextPct = (volumePercent + 15).coerceAtMost(VolumeBoostPolicy.BOOST_MAX_PERCENT)
            setVolumePercent(nextPct, showHud = true)
            return true
        }
        // Let Android change STREAM_MUSIC, then resync our authoritative state immediately.
        scope.launch {
            delay(40)
            recomputeAuthoritativeVolumePercent()
        }
        return false
    }

    fun setAspectForAll(option: AspectOption?) {
        if (ephemeralSession) {
            showToast("Preview mode — global settings are not modified")
            return
        }
        prefs.aspectForAll = option?.name
        refreshDialog()
    }

    private var autoHideMsState by mutableLongStateOf(MX.AUTO_HIDE_MS)
    var autoHideMs: Long
        get() = autoHideMsState
        set(value) {
            autoHideMsState = value
            if (!ephemeralSession) prefs.autoHideMs = value
            showChrome(keep = true)
        }

    private var seekStepState by mutableIntStateOf(Behaviour.SEEK_STEP_S)
    var seekStepS: Int
        get() = seekStepState
        set(value) {
            seekStepState = value
            if (!ephemeralSession) prefs.seekStepS = value
        }

    private var keepScreenOnState by mutableStateOf(true)
    var keepScreenOn: Boolean
        get() = keepScreenOnState
        set(value) {
            keepScreenOnState = value
            if (!ephemeralSession) prefs.keepScreenOn = value
        }

    private var orientationLockState by mutableIntStateOf(0)   // 0 auto, 1 portrait, 2 landscape
    var orientationLock: Int
        get() = orientationLockState
        set(value) {
            orientationLockState = value
            manualOrientationLandscape = null
            if (!ephemeralSession) prefs.orientationLock = value
            applyEffectiveOrientation()
            orientationWriter?.invoke(value)
        }

    /** Installed by the activity: translates resolved OrientationDecision to requestedOrientation. */
    var orientationDecisionWriter: ((Player4MediaPolicy.OrientationDecision) -> Unit)? = null

    fun applyEffectiveOrientation() {
        val decision = Player4MediaPolicy.resolveOrientation(
            orientationLock = orientationLockState,
            manualOverrideLandscape = manualOrientationLandscape,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
        )
        orientationDecisionWriter?.invoke(decision)
    }

    /** Reliable 1-tap manual rotation between Landscape and Portrait (even if system Auto-Rotate is off). */
    fun toggleManualOrientation(currentlyLandscape: Boolean) {
        if (locked) {
            flashUnlockChip()
            return
        }
        val targetLandscape = !currentlyLandscape
        if (orientationLockState != 0) {
            orientationLockState = 0
            if (!ephemeralSession) prefs.orientationLock = 0
        }
        manualOrientationLandscape = targetLandscape
        applyEffectiveOrientation()
        showToast(if (targetLandscape) "Landscape" else "Portrait")
        showChrome()
    }

    /** Seeds the displayed offsets from the engine that really applies them (G5-09). */
    fun restoreOffsets(subtitleMs: Long, audioMs: Long) {
        subtitleOffsetMs = subtitleMs
        audioOffsetMs = audioMs.coerceAtLeast(0L)
        offsets.subtitleMs = subtitleMs
        offsets.audioMs = audioMs
    }

    /** Installed by the activity: 0 auto, 1 portrait, 2 landscape (GLM G4-06). */
    var orientationWriter: ((Int) -> Unit)? = null
    var landscapeSeekButtons: Boolean
        get() = customizationState.showSeekButtons
        set(value) {
            updateCustomization { it.copy(showSeekButtons = value) }
        }
    private var landscapeSeekButtonsState by mutableStateOf(true)

    fun chooseAspect(option: AspectOption) { aspect = option }
    fun chooseSubtitleSize(size: Float) {
        val clamped = size.coerceIn(0.6f, 2f)
        subtitleSize = clamped
        if (!ephemeralSession) prefs.subtitleSize = clamped
    }
    fun chooseZoomMode(mode: ZoomMode) {
        zoomMode = mode
        if (mode != ZoomMode.CUSTOM) {
            zoomScale = 1f
            panX = 0f
            panY = 0f
        }
    }

    /** Quick 1-tap toggle across Fit -> Fill (Crop) -> Stretch -> Fit (resets pinch zoom). */
    fun cycleFitFillZoom() {
        val next = Player4MediaPolicy.nextFitFillMode(zoomMode, zoomScale)
        aspect = AspectOption.DEFAULT
        chooseZoomMode(next)
        val label = when (next) {
            ZoomMode.FIT -> "Fit"
            ZoomMode.CROP -> "Fill"
            ZoomMode.STRETCH -> "Stretch"
            else -> next.label
        }
        showToast(label)
        showChrome()
    }

    // ---- tracks ----
    var audioGroups by mutableStateOf<List<TrackChoice>>(emptyList()); private set
    var subtitleGroups by mutableStateOf<List<TrackChoice>>(emptyList()); private set
    var selectedAudio by mutableStateOf<Int?>(null); private set
    var selectedSubtitle by mutableStateOf<Int?>(null); private set
    /** Live active subtitle cues fed into the dedicated un-zoomed safe-area SubtitleView (`R2-03`). */
    var activeCues by mutableStateOf<List<androidx.media3.common.text.Cue>>(emptyList()); private set

    data class TrackChoice(
        val groupIndex: Int,
        val trackIndex: Int,
        val label: String,
        val language: String?,
        /** Stable format identity so a queue transition cannot redirect the choice by index. */
        val groupId: String? = null,
        val trackId: String? = null,
        val channelCount: Int = -1,
        val roleFlags: Int = 0,
        val mimeType: String? = null,
        val rawLabel: String? = null,
        /** False when the container has this track but no device decoder supports it (`R2-02`). */
        val supported: Boolean = true,
        val unsupportedReason: String? = null,
    )

    private var audioRestoredForKey: String? = null
    private var subtitleRestoredForKey: String? = null
    private var decoderObserverJob: Job? = null

    data class DoubleTapFlash(val zone: Zone, val text: String, val id: Long)

    private var ticker: Job? = null
    private val tickerWakeup = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var sleepJob: Job? = null
    private var flashJob: Job? = null
    private var toastJob: Job? = null
    private var hideJob: Job? = null
    private var unlockChipJob: Job? = null
    private var cumulativeTapZone: Zone? = null
    private var cumulativeTapSeconds: Int = 0
    private var lastDoubleTapAtMs: Long = 0L

    init {
        audioFx.onStateChanged = { recomputeAuthoritativeVolumePercent() }
        backend.onSeekPositionReconciled = { renderedMs ->
            if (seekPreviewMs < 0L) {
                positionMs = renderedMs
                pendingSeekTargetMs = -1L
                seekHoldUntilMs = 0L
            }
        }
        refreshAudioRouteSafety(notifyOnPause = false)
        recomputeAuthoritativeVolumePercent()
        playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                syncClockNow(force = true)
                wakeTicker()
                if (playing) {
                    scheduleHide()
                } else {
                    // Transient buffering (e.g. during a horizontal seek) briefly reports
                    // isPlaying=false while playWhenReady is still true; never pop chrome open
                    // over the video on a seek or rebuffer. Only keep chrome open when paused
                    // or ended.
                    val showForPauseOrEnd = runCatching {
                        !exo.playWhenReady || exo.playbackState == Player.STATE_ENDED
                    }.getOrDefault(true)
                    if (showForPauseOrEnd) showChrome(keep = true)
                }
                // G14-02: PiP auto-enter follows the real play state; without this call the flag
                // stayed true after the user paused, and leaving the app opened a paused PiP window.
                onPlayStateChanged?.invoke(playing)
            }
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                // Immediately synchronize displayed timeline after seeks, loop wraps, or clip changes.
                syncClockNow(force = true)
                wakeTicker()
            }
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY || state == Player.STATE_ENDED) {
                    onPlayStateChanged?.invoke(runCatching { exo.isPlaying }.getOrDefault(false))
                }
                if (state == Player.STATE_READY) {
                    // Background audio: the media service is only promoted once there is something
                    // to play. Starting it earlier tripped Android's startForeground deadline.
                    onReady?.invoke()
                    durationMs = exo.duration.coerceAtLeast(0L)
                    syncClockNow(force = true)
                    wakeTicker()
                    refreshTracks()
                    refreshDecoder()
                    // The renderer may have created its audio session before this listener
                    // existed, so take it from the player as soon as it is ready.
                    val sid = runCatching { exo.audioSessionId }.getOrDefault(0)
                    if (sid != 0 && sid != audioSessionId) {
                        audioSessionId = sid
                        // Single authoritative audioFx owner (`P2-04`): screen-owned mode attaches
                        // here; process-owned mode shares PlaybackEngineHolder.audioEnhance.
                        if (ownsAudioFx) audioFx.attach(sid)
                        refreshAudioRouteSafety(notifyOnPause = false)
                    }
                }
                if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    syncClockNow(force = true)
                    // R03: keep a durable watched record in the unified history store so the
                    // Library shows Watched after the player closes (never during demo previews).
                    if (!ephemeralSession && durationMs > 0L) prefs.markCompleted(clip.key, durationMs)
                    showChrome(keep = true)
                    // The engine timeline is the real queue, so REPEAT_MODE_ALL advances by
                    // itself; only the OFF case needs the end message.
                    if (loopMode != LoopMode.ALL) showToast("End of ${clip.title}")
                }
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = videoSize.pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
                    val displayW = (videoSize.width * ratio).roundToInt().coerceAtLeast(1)
                    val displayH = videoSize.height
                    if (displayW != videoWidth || displayH != videoHeight) {
                        videoWidth = displayW
                        videoHeight = displayH
                        applyEffectiveOrientation()
                    }
                }
            }

            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                activeCues = cueGroup.cues
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks()
                refreshDecoder()
                // G20-07: a duration that becomes known after the first READY (live/DASH) must
                // also refresh the seek range while paused.
                runCatching { exo.duration }.getOrNull()?.takeIf { it > 0L }?.let { durationMs = it }
            }

            /**
             * The decoder read-back keys on the item's media id, so the backend has to be told
             * which id each transition belongs to. Without this the queue path (real media) would
             * report `decoder=none` while the single-item path worked.
             */
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previousKey = clip.key
                mediaItem?.mediaId?.takeIf { it.isNotEmpty() }?.let {
                    backend.noteMediaId(it)
                }
                val switchedToDifferentClip = mediaItem?.mediaId != null && mediaItem.mediaId != previousKey
                // G11-13: A-B marks belong to the item they were set on; a queue transition must
                // not carry them onto the next video.
                abStartMs = -1
                abEndMs = -1
                activeCues = emptyList()
                // R2-04: Preserve manual landscape orientation across decoder rebuilds for the
                // same clip; reset only when transitioning to a different video in the queue.
                if (switchedToDifferentClip) {
                    manualOrientationLandscape = null
                }
                syncQueueState()
                if (clip.width > 0 && clip.height > 0) {
                    videoWidth = clip.width
                    videoHeight = clip.height
                }
                applyEffectiveOrientation()
                prepareTrackRestoreForClip(clip.key)
                pendingSeekTargetMs = -1L
                seekHoldUntilMs = 0L
                syncClockNow(force = true)
                wakeTicker()
            }
            override fun onAudioSessionIdChanged(sessionId: Int) {
                audioSessionId = sessionId
                if (ownsAudioFx) audioFx.attach(sessionId)
                refreshAudioRouteSafety(notifyOnPause = false)
            }
        }
        exo.addListener(playerListener)
        decoderObserverJob = scope.launch {
            launch {
                backend.decoderStatus.collect { refreshDecoder() }
            }
            launch {
                backend.audioDecoderStatus.collect { refreshDecoder() }
            }
        }
        ticker = scope.launch {
            while (true) {
                // Visible chrome (or an armed A-B loop / HUD) polls at 160 ms (6.25 Hz -> <= 250 ms
                // SLA). Hidden chrome sleeps up to 1000 ms for low background CPU, but wakes
                // immediately via [tickerWakeup] the instant controls reappear (P1-TIMELINE-01).
                val pollMs = TimelineSyncPolicy.pollIntervalMs(
                    chromeVisible = chromeVisible,
                    seekPreviewActive = seekPreviewMs >= 0,
                    holdSpeed = holdSpeed,
                    doubleTapFlashActive = doubleTapFlash != null,
                    abLoopArmed = abStartMs >= 0 && abEndMs > abStartMs,
                )
                kotlinx.coroutines.withTimeoutOrNull(pollMs) { tickerWakeup.receive() }
                // G17-01: releasing the process engine (decoder preference, background audio off)
                // happened while this ticker was still running, and ExoPlayer throws once released.
                val p = runCatching { exo.currentPosition }.getOrNull() ?: return@launch
                if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs) {
                    runCatching { exo.seekTo(abStartMs) }
                }
                // G9-01: the resume position must follow the engine even when the chrome is
                // hidden (never write demo preview playback to real user history).
                if (!ephemeralSession && (p - lastSavedMs > 2_000L || lastSavedMs - p > 2_000L)) {
                    lastSavedMs = p
                    prefs.savePosition(clip.key, p, durationMs)
                }
                val visible = chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null
                if (!visible) continue
                syncClockFromLive(p, force = false)
            }
        }
    }

    /** Wakes the timeline ticker immediately so hidden-chrome 1000 ms sleep never stalls UI updates. */
    fun wakeTicker() {
        tickerWakeup.trySend(Unit)
    }

    /**
     * Synchronizes displayed [positionMs], [bufferedMs], and [durationMs] directly from the live
     * Media3 player clock (`P1-TIMELINE-01`). Safe to invoke on any visibility, PiP, resume,
     * rotation, or discontinuity transition.
     */
    fun syncClockNow(force: Boolean = false) {
        val live = runCatching { exo.currentPosition }.getOrNull() ?: return
        syncClockFromLive(live, force = force)
    }

    private fun syncClockFromLive(livePositionMs: Long, force: Boolean) {
        val p = livePositionMs.coerceAtLeast(0L)
        val nowTick = android.os.SystemClock.elapsedRealtime()
        val liveDur = runCatching { exo.duration }.getOrNull()?.takeIf { it > 0L }
        if (liveDur != null && liveDur != durationMs) {
            durationMs = liveDur
        }
        if (!TimelineSyncPolicy.shouldAcceptEngineClock(
                livePositionMs = p,
                seekPreviewActive = seekPreviewMs >= 0,
                nowElapsedMs = nowTick,
                seekHoldUntilMs = seekHoldUntilMs,
                pendingSeekTargetMs = pendingSeekTargetMs,
                force = force,
            )
        ) {
            return
        }
        if (TimelineSyncPolicy.shouldClearSeekHold(p, nowTick, seekHoldUntilMs, pendingSeekTargetMs)) {
            pendingSeekTargetMs = -1L
            seekHoldUntilMs = 0L
        }
        if (p != positionMs) {
            positionMs = p
        }
        val liveBuf = runCatching { exo.bufferedPosition }.getOrDefault(bufferedMs).coerceAtLeast(0L)
        if (liveBuf != bufferedMs) {
            bufferedMs = liveBuf
        }
    }

    /** Called when returning from PiP to fullscreen: immediately syncs clock, play state, and tracks. */
    fun onExitedPipToFullscreen() {
        isPlaying = runCatching { exo.isPlaying }.getOrDefault(isPlaying)
        syncClockNow(force = true)
        wakeTicker()
        refreshTracks()
        refreshDecoder()
    }

    /** Called when the user explicitly dismisses the PiP window without background audio enabled. */
    fun pauseForPipDismiss() {
        if (!processOwned) {
            runCatching { exo.pause() }
            isPlaying = false
        }
        if (!ephemeralSession && durationMs > 0L) {
            prefs.savePosition(clip.key, livePosition(), durationMs)
        }
    }

    // ---------------------------------------------------------------- media
    /**
     * Entry point used by the screen when it is created.
     *
     * With a process-owned engine (background audio) the engine may already be playing something
     * the user chose before leaving; reopening the screen must re-attach to it instead of
     * resetting the media and overriding a pause the user set from the notification (G7-01).
     */
    /**
     * G17-02: re-attach to whatever the process engine is playing. Returns false when there is
     * nothing to adopt, so the caller can fall back to loading a queue.
     */
    fun adoptIfPlaying(): Boolean {
        val item = runCatching { exo.currentMediaItem }.getOrNull() ?: return false
        val id = item.mediaId
        val known = entries.firstOrNull { it.key == id || it.uri == id }
        // G18-05: the engine can be playing something this screen's list does not contain (it was
        // launched with a single file). Adopt from the engine's own item instead of refusing.
        val entry = known ?: run {
            val uri = item.localConfiguration?.uri?.toString() ?: return false
            val subtitle = item.localConfiguration?.subtitleConfigurations?.firstOrNull()
            val fresh = MediaEntry(
                key = id.ifBlank { uri },
                title = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: "Video",
                uri = id.ifBlank { uri },
                subtitleUri = subtitle?.uri?.toString(),
                subtitleMime = subtitle?.mimeType,
            )
            // G20-01: the shadowed `it` made this guard compare a key with itself, so the item was
            // never added and the next adopt found nothing.
            if (entries.none { e -> e.key == fresh.key }) entries = entries + fresh
            fresh
        }
        adopt(entry)
        return true
    }

    fun openRequested() {
        // G17-03: a launch that names a queue and an index (a library tap) means "play this", not
        // "re-attach to whatever was in the background". Only an index-less re-open adopts.
        if (processOwned && !explicitSelection) {
            val playing = exo.currentMediaItem?.mediaId
                ?.let { id -> entries.firstOrNull { it.key == id || it.uri == id } }
            if (playing != null) {
                adopt(playing)
                return
            }
            // G24-04: the engine may be playing an item not in this screen's list (URL/external).
            if (adoptIfPlaying()) return
        }
        if (entries.isEmpty()) return
        if (engineRebuild) {
            // R2-04: Restore manual orientation override, speed, zoom/pan, and lock state across
            // HW/SW decoder & background-audio recreations BEFORE preparing the rebuilt queue.
            manualOrientationLandscape = initialManualOrientationLandscape
            zoomMode = initialZoomMode
            zoomScale = initialZoomScale
            panX = initialPanX
            panY = initialPanY
            locked = initialLocked
            if (initialLocked) chromeVisible = false
            applySpeed(initialSpeed)
            if (initialSubtitlesDisabled) selectSubtitle(null)
            openQueue(
                newEntries = entries,
                index = queueIndex.coerceIn(0, entries.lastIndex),
                startMs = initialStartMs,
                isEngineRebuild = true,
                rebuildPlayWhenReady = initialPlayWhenReady,
            )
            applyEffectiveOrientation()
            return
        }
        // 0 = play from the beginning (library "Play from beginning"/replay), negative = resume
        // from the saved point, positive = explicit restore position. Before this split, both 0 and
        // -1 fell through to the resume branch, so "Play from beginning" silently resumed.
        openQueue(entries, queueIndex.coerceIn(0, entries.lastIndex), initialStartMs)
    }

    /** Re-attaches this screen to what the engine is already playing, without touching it. */
    private fun adopt(playing: MediaEntry) {
        isBuffering = runCatching { exo.playbackState == Player.STATE_BUFFERING }.getOrDefault(false)
        // The process engine restores its persisted timeline at construction, so the item is
        // already there but still IDLE: nothing was prepared, which left the adopted screen with
        // duration 0 and a paused player. Restore per-media audio/subtitle selections and start
        // the engine the same way a fresh queue does (P1-AUDIO-01).
        if (exo.playbackState == Player.STATE_IDLE) {
            prepareTrackRestoreForClip(playing.key)
            exo.prepare()
            exo.playWhenReady = true
        }
        // A restored timeline only keeps the URI, so its metadata title was the last path segment
        // ("53"). Replace the item with the entry's real title so the notification and the
        // Properties sheet name the file.
        val current = exo.currentMediaItem
        if (current != null && current.mediaMetadata.title != playing.title) {
            runCatching {
                exo.replaceMediaItem(
                    exo.currentMediaItemIndex,
                    current.buildUpon()
                        .setMediaMetadata(
                            androidx.media3.common.MediaMetadata.Builder()
                                .setTitle(playing.title)
                                .build(),
                        )
                        .build(),
                )
            }
        }
        this.clip = playing
        val liveSize = runCatching { exo.videoSize }.getOrNull()
        if (liveSize != null && liveSize.width > 0 && liveSize.height > 0) {
            videoWidth = liveSize.width
            videoHeight = liveSize.height
        } else if (playing.width > 0 && playing.height > 0) {
            videoWidth = playing.width
            videoHeight = playing.height
        }
        applyEffectiveOrientation()
        applyVideoProfile()
        entries.indexOfFirst { it.key == playing.key }
            .takeIf { it >= 0 }?.let { queueIndex = it }
        durationMs = exo.duration.coerceAtLeast(0L)
        positionMs = exo.currentPosition
        isPlaying = exo.isPlaying
        activeCues = runCatching { exo.currentCues.cues }.getOrDefault(emptyList())
        runCatching { exo.audioSessionId }.getOrDefault(0).takeIf { it != 0 }
            ?.let { audioSessionId = it }
        refreshTracks()
        refreshDecoder()
        // G10-04: re-attaching after background audio must also restart the chrome timer, or the
        // controls stay up forever (or never come back).
        showChrome()
    }

    /** Opens one queue item (debug bridge, queue dialog, next/previous from the session). */
    fun open(entry: MediaEntry, startMs: Long = 0L) {
        val index = entries.indexOfFirst { it.key == entry.key }.takeIf { it >= 0 }
            ?: entries.indexOfFirst { it.uri == entry.uri }
        if (index < 0) {
            entries = entries + entry
            setQueue(entries, entries.lastIndex, startMs)
            return
        }
        val resume = if (startMs > 0L) startMs else prefs.resumeAt(entry.key)
        queue.playAt(index, resume)
        queueIndex = index
        clip = entry
        prefs.markWatched(entry.key)
        exo.playWhenReady = true
        zoomScale = 1f; panX = 0f; panY = 0f
        abStartMs = -1; abEndMs = -1
        showChrome()
        syncQueueState()
    }

    /** Explicit play/pause for the PiP action and the media notification. */
    fun play() {
        exo.play()
    }

    fun pause() {
        exo.pause()
        isPlaying = false
        showChrome(keep = true)
    }


    fun showUnlockHint() = showToast("Unlock first")

    /** Last playback failure, kept for the debug report and for tests (null when healthy). */
    var lastError by mutableStateOf<String?>(null)
        private set

    /**
     * Surfaces a playback failure: the user gets the classified sentence, and the state keeps it
     * so a harness can assert the failure was reported instead of a silent black screen.
     */
    fun reportFailure(message: String) {
        lastError = message
        showToast(message)
    }

    /** Compact StreamBoost/Rescue diagnostics for the debug report and tests. */
    fun streamBoostDiagnostics(): String = runCatching { backend.diagnosticsSummary() }.getOrDefault("-")

    /** Debug-only QA fault injection for recovery tests (no-op in release). */
    fun debugInjectFailure(kind: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        runCatching { backend.debugInjectFailure(kind) }
    }

    /** Debug-only QA helper attaches a real SRT configuration for subtitle rescue tests. */
    fun debugAttachSubtitle(uri: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        if (queueIndex in entries.indices) {
            val updated = entries[queueIndex].copy(
                subtitleUri = uri,
                subtitleMime = androidx.media3.common.MimeTypes.APPLICATION_SUBRIP,
            )
            entries = entries.toMutableList().also { it[queueIndex] = updated }
            clip = updated
        }
        runCatching { backend.debugAttachSubtitle(uri) }
    }

    /** Debug-only QA helpers for emulator verification (never invoked in release builds). */
    fun debugSetResumeEnabled(enabled: Boolean) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        resumeEnabled = enabled
    }

    fun debugIsResumeEnabled(): Boolean = resumeEnabled

    fun debugSubtitlesDisabled(): Boolean = runCatching {
        exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
    }.getOrDefault(false)

    fun debugApplyCacheLimit(mib: Int) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        com.skplayer.app.playback.StreamBoostPrefs(context).cacheMiB = mib
        scope.launch {
            val res = com.skplayer.app.playback.applyStreamCacheLimit(context)
            android.util.Log.i(
                "SKCACHE",
                "op=limit mib=${res.limitMiB} status=${res.status.name} freed=${res.freedBytes} rem=${res.remainingBytes} gen=${com.skplayer.app.playback.currentStreamCacheGeneration()}",
            )
        }
    }

    fun debugClearStreamCache() {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        scope.launch {
            val ok = com.skplayer.app.playback.clearStreamCache(context)
            android.util.Log.i(
                "SKCACHE",
                "op=clear ok=$ok bytes=${com.skplayer.app.playback.currentStreamCacheBytes(context)} gen=${com.skplayer.app.playback.currentStreamCacheGeneration()}",
            )
        }
    }

    fun debugCacheReport(): String =
        "sbCacheBytes=${com.skplayer.app.playback.currentStreamCacheBytes(context)} sbCacheGen=${com.skplayer.app.playback.currentStreamCacheGeneration()}"

    /** Debug-only QA helper to toggle live Premium entitlement without restarting the process. */
    fun debugSetLiveEntitlement(arg: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        when (arg.trim().lowercase()) {
            "on", "true", "grant" ->
                com.skplayer.app.playback.PremiumEntitlement.setDebugOverride(context, true)
            "off", "false", "revoke" ->
                com.skplayer.app.playback.PremiumEntitlement.setDebugOverride(context, false)
            "clear", "reset" ->
                com.skplayer.app.playback.PremiumEntitlement.setDebugOverride(context, null)
        }
    }

    /** Debug-only QA helper to switch/preview a PlayerStyle cleanly without granting Premium. */
    fun debugApplyPlayerStyle(arg: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        val clean = arg.trim()
        if (clean.isEmpty() || clean.equals("reset", ignoreCase = true)) {
            Player4Palette.apply(context, previewStyleId = null, allowPreview = false)
        } else {
            val target = playerStyleById(clean)
            val premium = com.skplayer.app.playback.PremiumEntitlement.isActive(context)
            if (premium) {
                if (!ephemeralSession) {
                    com.skplayer.app.ui.b2.B2Prefs(context).savePlayerStyleIfAllowed(target, premiumActive = true)
                }
                Player4Palette.apply(context, previewStyleId = null, allowPreview = false)
            } else {
                // Free user: transient preview only, never persisted and never granting Premium.
                Player4Palette.apply(context, previewStyleId = target.id, allowPreview = true)
            }
        }
    }

    /** Called when the play state changes, so the activity can keep PiP auto-enter honest. */
    var onPlayStateChanged: ((Boolean) -> Unit)? = null

    /** Called once per prepared item; the activity uses it to promote the media service. */
    var onReady: (() -> Unit)? = null

    /** Who owns the engine: the process (background audio) or this screen. */
    fun engineOwner(): String = if (processOwned) "process" else "screen"

    /** Set when a preference needs the engine rebuilt; the activity recreates itself once. */
    var recreateForPrefs by mutableStateOf(false)
        private set

    private var pendingRebuildSnapshot: Player4MediaPolicy.EngineRebuildSnapshot? = null

    fun consumeRebuildSnapshot(): Player4MediaPolicy.EngineRebuildSnapshot {
        val snap = pendingRebuildSnapshot
        pendingRebuildSnapshot = null
        return snap ?: captureRebuildSnapshotNow()
    }

    private fun captureRebuildSnapshotNow(): Player4MediaPolicy.EngineRebuildSnapshot {
        val exactPos = livePosition().coerceAtLeast(0L)
        val wantPlaying = runCatching { exo.playWhenReady }.getOrDefault(isPlaying)
        val subOff = runCatching {
            exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        }.getOrDefault(false)
        return Player4MediaPolicy.EngineRebuildSnapshot(
            entries = entries,
            queueIndex = Player4MediaPolicy.clampIndex(entries.size, queueIndex),
            positionMs = exactPos,
            playWhenReady = wantPlaying,
            subtitlesDisabled = subOff,
            manualOrientationLandscape = manualOrientationLandscape,
            speed = speed,
            zoomMode = zoomMode,
            zoomScale = zoomScale,
            panX = panX,
            panY = panY,
            locked = locked,
        )
    }

    fun clearRecreateFlag() {
        recreateForPrefs = false
    }

    /** Asks the screen to rebuild the engine once, after the user has been told why. */
    fun requestEngineRebuild() {
        if (pendingRebuildSnapshot == null) {
            pendingRebuildSnapshot = captureRebuildSnapshotNow()
        }
        recreateForPrefs = true
    }

    /** Debug-only QA helper to configure Player Customization controls & position. */
    fun debugSetCustomization(arg: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        val clean = arg.trim().lowercase()
        if (clean == "reset" || clean == "default") {
            resetCustomization()
            return
        }
        val parts = clean.split("=", limit = 2)
        if (parts.size != 2) return
        val key = parts[0].trim()
        val rawVal = parts[1].trim()
        val on = rawVal == "1" || rawVal == "true" || rawVal == "on"
        updateCustomization { cur ->
            when (key) {
                "pos", "position" -> cur.copy(controlsPosition = PlaybackControlsPosition.fromId(rawVal))
                "rotate" -> cur.copy(showRotate = on)
                "fit" -> cur.copy(showFit = on)
                "pip" -> cur.copy(showPip = on)
                "speed" -> cur.copy(showSpeed = on)
                "prevnext", "prev_next" -> cur.copy(showPrevNext = on)
                "seek", "seekbuttons", "seek_buttons" -> cur.copy(showSeekButtons = on)
                "status", "indicators" -> cur.copy(showStatusIndicators = on)
                else -> cur
            }
        }
    }

    /** Debug-only QA helper for Volume Boost opt-in & level testing (0..200%). */
    fun debugSetVolumeBoost(arg: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        when (arg.trim().lowercase()) {
            "on", "true", "1" -> setVolumeBoostEnabled(true)
            "off", "false", "0" -> setVolumeBoostEnabled(false)
            "reset" -> resetVolumeBoost()
            else -> arg.trim().toIntOrNull()?.let { pct -> setVolumePercent(pct, showHud = true) }
        }
    }

    /** Debug-only QA helper for DecoderMode (auto / hardware / software). */
    fun debugSetDecoderMode(arg: String) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        setDecoderMode(DecoderMode.fromId(arg, preferSoftwareDecoder))
    }

    /** Applies Auto / Hardware / Software decoder mode; rebuilds engine only when renderer order changes. */
    fun setDecoderMode(mode: DecoderMode) {
        if (ephemeralSession) {
            showToast("Preview mode — global decoder setting is not modified")
            dismissDialog()
            return
        }
        val prevPreferSw = preferSoftwareDecoderState
        decoderModeState = mode
        prefs.decoderMode = mode
        if (mode.preferSoftware == prevPreferSw) {
            preferSoftwareDecoderState = mode.preferSoftware
            showToast("Decoder: ${mode.label}")
            dismissDialog()
            return
        }
        dismissDialog()
        setPreferSoftwareDecoder(mode.preferSoftware)
    }

    /**
     * Applies the hardware/software decoder preference.
     *
     * Media3 reads its `MediaCodecSelector` once, when the player is built, so a real switch has to
     * rebuild the engine. Live position, play/pause state, queue and subtitle state are snapshotted
     * before detaching/releasing the engine so the rebuild restores them even when resume is off.
     */
    fun setPreferSoftwareDecoder(enabled: Boolean) {
        if (ephemeralSession) {
            showToast("Preview mode — global decoder setting is not modified")
            return
        }
        pendingRebuildSnapshot = captureRebuildSnapshotNow()
        if (durationMs > 0) prefs.savePosition(clip.key, livePosition(), durationMs)
        preferSoftwareDecoderState = enabled
        val nextMode = if (enabled) DecoderMode.SOFTWARE
        else if (decoderModeState == DecoderMode.HARDWARE) DecoderMode.HARDWARE
        else DecoderMode.AUTO
        decoderModeState = nextMode
        prefs.decoderMode = nextMode
        if (processOwned) {
            // The process engine's renderers are fixed too; drop it so the next build reads the
            // preference. Background audio has to be re-armed from Settings afterwards.
            Player4NotificationService.hide(context)
            // G17-01: detach first; releasing under a live ticker crashed on the next tick.
            runCatching { detach() }
            runCatching { com.skplayer.app.playback.PlaybackEngineHolder.get(context).release() }
        }
        showToast(if (enabled) "Software decoder — reopening" else "${nextMode.label} — reopening")
        requestEngineRebuild()
    }

    fun backgroundAudioEnabled(): Boolean =
        com.skplayer.app.playback.BackgroundPlayback.isEnabled(context)

    /**
     * Background audio changes engine ownership (screen-owned vs process-owned), which cannot be
     * swapped under a running player, so the screen restarts and tells the user why.
     */
    /**
     * G16-01: on Android 13+ the notification (and therefore the foreground service) needs
     * POST_NOTIFICATIONS. The screen installs a requester; without it, turning background audio on
     * would silently do nothing.
     */
    var onRequestNotificationPermission: ((onResult: (Boolean) -> Unit) -> Unit)? = null

    /** The pending answer to that request, set by the screen before it shows the dialog. */
    var onNotificationPermissionResult: ((Boolean) -> Unit)? = null

    fun setBackgroundAudio(enabled: Boolean) {
        if (ephemeralSession) {
            showToast("Preview mode — background audio is disabled")
            return
        }
        if (enabled && !Player4NotificationService.canPost(context)) {
            val ask = onRequestNotificationPermission
            if (ask == null) {
                com.skplayer.app.playback.BackgroundPlayback.setEnabled(context, false)
                showToast("Background audio needs notification permission")
                lastError = "background audio: notification permission missing"
                return
            }
            ask { granted ->
                if (granted) {
                    setBackgroundAudio(true)
                } else {
                    com.skplayer.app.playback.BackgroundPlayback.setEnabled(context, false)
                    showToast("Background audio needs notification permission")
                    lastError = "background audio: notification permission denied"
                }
            }
            return
        }
        pendingRebuildSnapshot = captureRebuildSnapshotNow()
        if (durationMs > 0) prefs.savePosition(clip.key, livePosition(), durationMs)
        com.skplayer.app.playback.BackgroundPlayback.setEnabled(context, enabled)
        if (!enabled) {
            // G11-03: leaving background-audio mode must take the notification and the
            // process-owned engine down with it; otherwise audio keeps playing with no owner and
            // the next screen builds a second engine over the same item.
            Player4NotificationService.hide(context)
            if (processOwned) {
                // G17-01: stop using the engine before it is released, or the next tick crashes.
                runCatching { detach() }
                runCatching { com.skplayer.app.playback.PlaybackEngineHolder.get(context).release() }
            }
        }
        showToast(
            if (enabled) "Background audio on - reopening the player"
            else "Background audio off - reopening the player",
        )
        recreateForPrefs = true
    }

    fun togglePlay() {
        if (exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(0); exo.play()
        } else if (exo.playWhenReady) {
            pause()
        } else {
            exo.play()
        }
    }

    fun seekTo(ms: Long) {
        // G17-05: an unknown duration is C.TIME_UNSET, which used to clamp every seek to 0.
        val target = if (durationMs > 0L) ms.coerceIn(0L, durationMs) else ms.coerceAtLeast(0L)
        backend.seekToExact(target)
        pendingSeekTargetMs = target
        seekHoldUntilMs = android.os.SystemClock.elapsedRealtime() + MX.SEEK_HOLD_OFF_MS
        // The exposed position has to move immediately: `snapshotFlow(currentPosition)` is
        // not a snapshot state, so while paused the clock used to stay on the old value
        // until playback resumed (and a seek-by then computed from a stale position).
        positionMs = target
    }

    fun seekBy(seconds: Int = seekStepS) {
        val now = android.os.SystemClock.elapsedRealtime()
        val live = runCatching { exo.currentPosition }.getOrDefault(positionMs)
        val target = GestureMath.resolveCumulativeSeekTargetMs(
            livePositionMs = live,
            pendingTargetMs = pendingSeekTargetMs,
            durationMs = durationMs,
            deltaSeconds = seconds,
            usePendingAnchor = now < seekHoldUntilMs,
        )
        backend.seekToExact(target)
        pendingSeekTargetMs = target
        seekHoldUntilMs = now + MX.SEEK_HOLD_OFF_MS
        positionMs = target
        flashSeek(seconds, target)
    }

    fun applySpeed(value: Float) {
        speed = value.coerceIn(Behaviour.SPEED_MIN, Behaviour.SPEED_MAX)
        exo.setPlaybackSpeed(if (holdSpeed) premiumTools.hold else speed)
    }

    fun startHold() {
        holdSpeed = true
        exo.setPlaybackSpeed(premiumTools.hold)
    }

    fun endHold() {
        holdSpeed = false
        exo.setPlaybackSpeed(speed)
    }

    fun chooseLoop(mode: LoopMode) {
        loopMode = mode
        // G11-02: the engine timeline is the real queue now, so Media3's own repeat modes do the
        // right thing; the previous version switched ALL to OFF and relied on a manual advance it
        // never performed.
        val repeat = when (mode) {
            LoopMode.OFF -> Player.REPEAT_MODE_OFF
            LoopMode.ONE -> Player.REPEAT_MODE_ONE
            LoopMode.ALL -> Player.REPEAT_MODE_ALL
        }
        exo.repeatMode = repeat
        runCatching { queue.setRepeat(repeat) }
        applyAutoPlayNextPolicy()
        showToast(
            when (mode) {
                LoopMode.ALL -> "Loop all clips"
                LoopMode.ONE -> "Loop this clip"
                LoopMode.OFF -> "Loop off"
            },
        )
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        // G11-01: the queue (and therefore Media3) is the single owner of the order, so the toggle
        // has to go through it - setting only this field was a label with no effect.
        runCatching { queue.setShuffle(shuffle) }
        showToast(if (shuffle) "Shuffle on" else "Shuffle off")
    }

    fun setAbStart() {
        abStartMs = positionMs; abEndMs = -1
        showToast("A set at ${format(abStartMs)}")
    }

    fun setAbEnd() {
        if (abStartMs < 0) return showToast("Set A first")
        // G18-02: a B mark at or before A can never loop, so say so instead of claiming it armed.
        val here = livePosition()
        if (here <= abStartMs + 500L) {
            abEndMs = -1
            return showToast("B must be after A")
        }
        abEndMs = here
        showToast("A-B ${format(abStartMs)} - ${format(abEndMs)}")
    }

    fun clearAb() { abStartMs = -1; abEndMs = -1; showToast("A-B cleared") }

    /**
     * Arms the process-scoped sleep timer (G13-04 by completion). The deadline is persisted and
     * the pause is not tied to this screen's composition, so it still fires with background audio
     * after the screen is destroyed. [SleepTimer] pauses the process engine itself when no screen
     * is attached.
     */
    fun setSleepTimer(minutes: Int) {
        if (ephemeralSession) {
            showToast("Preview mode — sleep timer is disabled")
            return
        }
        sleepJob?.cancel()
        sleepJob = null
        if (minutes <= 0) {
            sleepTimerMinutes = 0
            SleepTimer.cancel(context)
            showToast("Sleep timer off")
            return
        }
        sleepTimerMinutes = minutes
        SleepTimer.schedule(context, minutes * 60_000L, minutes)
        showToast("Sleep in $minutes min")
    }

    /** Debug-only: seconds-resolution timer so the harness can prove the real pause quickly. */
    fun setSleepTimerSeconds(seconds: Long) {
        if (seconds <= 0L) { setSleepTimer(0); return }
        sleepTimerMinutes = 1
        SleepTimer.schedule(context, seconds * 1000L, 1)
        showToast("Sleep in ${seconds}s")
    }

    private fun onSleepTimerFired() {
        runCatching { exo.pause() }
        sleepTimerMinutes = 0
        showToast("Sleep timer: paused")
    }

    fun sleepRemainingMs(): Long = SleepTimer.remainingMs()

    // ---------------------------------------------------------------- chrome
    fun toggleChrome() {
        if (locked) return
        if (chromeVisible) hideChrome() else showChrome()
    }

    fun showChrome(keep: Boolean = false) {
        if (locked) return
        // P1-TIMELINE-01: synchronize live engine clock BEFORE flipping chrome visible so the
        // first rendered frame never flashes a stale pre-hide timestamp, and wake the ticker.
        syncClockNow(force = true)
        chromeVisible = true
        wakeTicker()
        // G20-02: the decoder is event-driven; this only fills the gap if it has never been read.
        if (decoderName == null) refreshDecoder()
        if (!keep) scheduleHide()
    }

    fun hideChrome() {
        chromeVisible = false
        drawerOpen = false
        hideJob?.cancel()
    }

    private fun scheduleHide() {
        hideJob?.cancel()
        if (!isPlaying) return
        if (holdChrome) return
        hideJob = scope.launch {
            delay(autoHideMs)
            if (isPlaying && dialog == null && !drawerOpen) chromeVisible = false
        }
    }

    fun openDrawer(section: DrawerSection? = null) {
        drawerSection = section
        drawerOpen = true
        hideJob?.cancel()
    }

    fun closeDrawer() { drawerOpen = false; drawerSection = null }

    fun showDialog(d: PlayerDialog) {
        dialog = d
        hideJob?.cancel()
        // Dialog sheets read the decoder name; refresh on open instead of polling it forever.
        when (d) {
            PlayerDialog.Decoder, PlayerDialog.VideoInfo, PlayerDialog.Properties,
            PlayerDialog.Settings -> refreshDecoder()
            else -> Unit
        }
    }

    fun dismissDialog() {
        dialog = null
        if (isPlaying) scheduleHide()
    }

    /** Revision counter that redraws the open dialog without a null frame (G20-04). */
    var dialogRevision by mutableIntStateOf(0)
        private set

    /** Asks the open dialog to recompose after a non-snapshot preference changed. */
    fun refreshDialog() {
        dialogRevision++
    }

    fun toggleLock() {
        locked = !locked
        if (locked) {
            chromeVisible = false
            drawerOpen = false
            dialog = null
            flashUnlockChip()
        } else {
            unlockChipJob?.cancel()
            unlockChipVisible = false
            showChrome()
        }
    }

    /** Reveals the Unlock chip briefly when the user taps a locked screen. */
    fun flashUnlockChip() {
        if (!locked) return
        unlockChipVisible = true
        unlockChipJob?.cancel()
        unlockChipJob = scope.launch {
            delay(3000)
            if (locked) unlockChipVisible = false
        }
    }

    fun toast(message: String) = showToast(message)

    /** "audio=2 text=1" from the real track groups; only used by the debug report. */
    fun tracksSummary(): String {
        val groups = exo.currentTracks.groups
        val audio = groups.count { it.type == C.TRACK_TYPE_AUDIO }
        val text = groups.count { it.type == C.TRACK_TYPE_TEXT }
        return "audio=$audio text=$text"
    }

    fun showToast(message: String) {
        toast = message
        toastJob?.cancel()
        toastJob = scope.launch { delay(2000); toast = null }
    }

    fun toggleRemaining() { showRemaining = !showRemaining }

    /** Debug-only: move the pan offset so the harness can prove pan handling. */
    fun debugPan(x: Float, y: Float) {
        if (!com.skplayer.app.BuildConfig.DEBUG) return
        panX = x
        panY = y
    }

    // ---------------------------------------------------------------- gestures
    var fineScrubActive by mutableStateOf(false)
        private set

    private var seekHoldUntilMs: Long = 0L
    private var pendingSeekTargetMs: Long = -1L
    private var seekBasePositionMs: Long = -1L
    private var livePreviewMovedPlayhead: Boolean = false
    private var lastPreviewSeekAtMs: Long = 0L
    private var lastPreviewTargetMs: Long = -1L

    fun onSeekStart(): Long {
        // Anchor on live engine position (or pending seek target if still flushing) and use
        // PREVIOUS_SYNC (never CLOSEST_SYNC, which can jump ahead to a future keyframe past the
        // user's finger on long-GOP files, R2-01) for throttled hardware drag previews.
        backend.cancelExactSeekReconciliation()
        val now = android.os.SystemClock.elapsedRealtime()
        val live = runCatching { exo.currentPosition }.getOrDefault(positionMs)
        val base = if (now < seekHoldUntilMs && pendingSeekTargetMs >= 0L) pendingSeekTargetMs else live
        seekBasePositionMs = base
        livePreviewMovedPlayhead = false
        positionMs = base
        seekPreviewMs = base
        fineScrubActive = false
        lastPreviewSeekAtMs = 0L
        lastPreviewTargetMs = base
        runCatching { exo.setSeekParameters(androidx.media3.exoplayer.SeekParameters.PREVIOUS_SYNC) }
        hideJob?.cancel()
        return base
    }

    fun onSeekMove(
        deltaSeconds: Float,
        targetMs: Long,
        fineScrub: Boolean = false,
        livePreview: Boolean = false,
    ) {
        this.seekDeltaSeconds = deltaSeconds
        this.fineScrubActive = fineScrub
        seekPreviewMs = targetMs
        // Hardware-only calm keyframe preview during SeekBar drag keeps fast horizontal swipes
        // and software-decoded playback 100% free of mid-drag codec flush stalls.
        if (livePreview && decoderKind == DecoderInfo.Kind.HARDWARE) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastPreviewSeekAtMs >= MX.SCRUB_PREVIEW_INTERVAL_MS &&
                kotlin.math.abs(targetMs - lastPreviewTargetMs) >= 500L
            ) {
                lastPreviewSeekAtMs = now
                lastPreviewTargetMs = targetMs
                livePreviewMovedPlayhead = true
                runCatching { exo.seekTo(targetMs) }
            }
        }
    }

    fun onSeekEnd(commit: Boolean) {
        val target = seekPreviewMs
        val base = seekBasePositionMs
        val movedPreview = livePreviewMovedPlayhead
        seekPreviewMs = -1L
        seekBasePositionMs = -1L
        livePreviewMovedPlayhead = false
        fineScrubActive = false
        runCatching { exo.setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT) }
        if (commit && target >= 0L) {
            backend.seekToExact(target)
            positionMs = target
            pendingSeekTargetMs = target
            seekHoldUntilMs = android.os.SystemClock.elapsedRealtime() + MX.SEEK_HOLD_OFF_MS
            wakeTicker()
        } else if (!commit && movedPreview && base >= 0L) {
            // Cancelled SeekBar drag after hardware live preview: restore original anchor cleanly.
            backend.seekToExact(base)
            positionMs = base
            pendingSeekTargetMs = base
            seekHoldUntilMs = android.os.SystemClock.elapsedRealtime() + MX.SEEK_HOLD_OFF_MS
            wakeTicker()
        }
        // Keep chrome hidden after a clean video-surface swipe seek; if chrome was already up
        // (e.g. SeekBar scrub), reset its auto-hide timer.
        if (chromeVisible) scheduleHide()
    }

    private var baseBrightness = 0.5f
    private var baseVolume = 0.5f
    private var baseVolumePercent = 50f
    private var cachedMaxStreamVol = 15
    private var lastAppliedStreamIdx = -1
    private var lastAppliedBoostDb = 0f
    private var wasInBoostDuringDrag = false

    /** Lazy brightness init called ONLY once a vertical left drag actually locks. */
    fun onBrightnessBegin() {
        if (!brightnessTouched) {
            runCatching {
                val sys = android.provider.Settings.System.getInt(
                    context.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                    128,
                )
                brightness = (sys / 255f).coerceIn(0.02f, 1f)
            }
        }
        baseBrightness = brightness
    }

    /** Lazy volume init called ONLY once a vertical right drag actually locks (zero IPC on taps). */
    fun onVolumeBegin() {
        refreshAudioRouteSafety(notifyOnPause = false)
        cachedMaxStreamVol = runCatching {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        }.getOrDefault(15)
        lastAppliedStreamIdx = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, cachedMaxStreamVol)
        }.getOrDefault(0)
        lastAppliedBoostDb = audioFx.boostDb
        baseVolume = volume
        baseVolumePercent = volumePercent.toFloat()
        wasInBoostDuringDrag = volumePercent > VolumeBoostPolicy.NORMAL_MAX_PERCENT
    }

    /** Backwards-compatible helper for callers expecting eager gesture init. */
    fun onGestureBegin() {
        onVolumeBegin()
        onBrightnessBegin()
    }

    fun onBrightness(delta: Float) {
        hudClearJob?.cancel()
        brightnessTouched = true
        brightness = (baseBrightness + delta).coerceIn(0.02f, 1f)
        hudBrightness = brightness
        hudVolume = null
        hudVolumePercent = null
        hudZoom = null
        if (isPlaying) hideJob?.cancel()
    }

    /**
     * Applies smooth drag-relative volume with minimal Binder IPCs (skips redundant platform calls
     * when the integer stream index and boost gain are unchanged) while keeping [volumePercent]
     * strictly authoritative (`P1-02`). Returns `true` on the frame volume crosses above `100%`
     * into boost so the gesture layer can fire a tactile detent cue.
     */
    fun onVolume(delta: Float): Boolean {
        hudClearJob?.cancel()
        val cap = maxVolumePercent()
        val scaleSpan = cap.toFloat()
        val targetPercent = (baseVolumePercent + delta * scaleSpan).roundToInt().coerceIn(0, cap)
        val sysFraction = VolumeBoostPolicy.percentToSystemFraction(targetPercent)
        val max = cachedMaxStreamVol.coerceAtLeast(1)
        val targetIdx = (sysFraction * max).roundToInt().coerceIn(0, max)
        val targetDb = if (targetPercent > VolumeBoostPolicy.NORMAL_MAX_PERCENT) {
            VolumeBoostPolicy.percentToBoostDb(targetPercent)
        } else {
            0f
        }
        var platformChanged = false
        if (targetIdx != lastAppliedStreamIdx) {
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0) }
            lastAppliedStreamIdx = targetIdx
            platformChanged = true
        }
        if (kotlin.math.abs(targetDb - lastAppliedBoostDb) >= 0.08f ||
            (targetDb == 0f && lastAppliedBoostDb > 0f)
        ) {
            val confirmed = audioFx.applyBoostDb(targetDb)
            lastAppliedBoostDb = confirmed
            platformChanged = true
        }
        if (platformChanged) {
            recomputeAuthoritativeVolumePercent()
        }
        val nowInBoost = volumePercent > VolumeBoostPolicy.NORMAL_MAX_PERCENT
        val crossedIntoBoost = nowInBoost && !wasInBoostDuringDrag
        wasInBoostDuringDrag = nowInBoost
        // Truthfulness invariant (`P1-02`): HUD strictly mirrors confirmed authoritative volumePercent.
        hudVolumePercent = volumePercent
        hudVolume = (volumePercent / 100f).coerceIn(0f, 1f)
        hudBrightness = null
        hudZoom = null
        if (isPlaying) hideJob?.cancel()
        return crossedIntoBoost
    }

    fun onGestureEnd() {
        hudClearJob?.cancel()
        hudClearJob = scope.launch {
            delay(MX.HUD_HOLD_MS)
            hudBrightness = null
            hudVolume = null
            hudVolumePercent = null
            hudZoom = null
        }
        if (chromeVisible) scheduleHide()
    }

    fun onZoom(scale: Float) {
        setZoom(zoomScale * scale)
    }

    fun onPan(dx: Float, dy: Float, viewportW: Float = 0f, viewportH: Float = 0f) {
        if (zoomScale <= 1.02f) return
        if (viewportW > 0f && viewportH > 0f) {
            panX = Player4MediaPolicy.clampPan(panX + dx, viewportW, zoomScale)
            panY = Player4MediaPolicy.clampPan(panY + dy, viewportH, zoomScale)
        } else {
            panX += dx
            panY += dy
        }
    }

    fun onTwoFingerEnd() {
        hudClearJob?.cancel()
        hudClearJob = scope.launch {
            delay(MX.HUD_HOLD_MS)
            hudZoom = null
        }
        if (zoomScale <= 1.05f) {
            zoomScale = 1f
            panX = 0f
            panY = 0f
            if (zoomMode == ZoomMode.CUSTOM) zoomMode = ZoomMode.FIT
        } else {
            zoomMode = ZoomMode.CUSTOM
        }
        if (chromeVisible) scheduleHide()
    }

    fun onDoubleTap(zone: Zone) {
        val now = android.os.SystemClock.elapsedRealtime()
        when (zone) {
            Zone.LEFT, Zone.RIGHT -> {
                val delta = if (zone == Zone.RIGHT) seekStepS else -seekStepS
                val inCumulative = cumulativeTapZone == zone && now - lastDoubleTapAtMs <= MX.MULTI_TAP_WINDOW_MS
                if (inCumulative) {
                    cumulativeTapSeconds += delta
                } else {
                    cumulativeTapZone = zone
                    cumulativeTapSeconds = delta
                }
                lastDoubleTapAtMs = now
                val live = runCatching { exo.currentPosition }.getOrDefault(positionMs)
                val target = GestureMath.resolveCumulativeSeekTargetMs(
                    livePositionMs = live,
                    pendingTargetMs = pendingSeekTargetMs,
                    durationMs = durationMs,
                    deltaSeconds = delta,
                    usePendingAnchor = inCumulative || now < seekHoldUntilMs,
                )
                backend.seekToExact(target)
                pendingSeekTargetMs = target
                seekHoldUntilMs = now + MX.SEEK_HOLD_OFF_MS
                positionMs = target
                flashSeek(cumulativeTapSeconds, target)
            }
            Zone.CENTRE -> {
                cumulativeTapZone = null
                cumulativeTapSeconds = 0
                togglePlay()
            }
        }
    }

    /** Absolute zoom, used by the pinch handler. */
    fun setZoom(value: Float) {
        zoomScale = value.coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
        if (zoomScale < 1.05f) {
            panX = 0f
            panY = 0f
            if (zoomMode == ZoomMode.CUSTOM) zoomMode = ZoomMode.FIT
            hudZoom = 1f
        } else {
            zoomMode = ZoomMode.CUSTOM
            hudZoom = zoomScale
        }
    }

    private fun flashSeek(seconds: Int, target: Long) {
        flashJob?.cancel()
        val sign = if (seconds >= 0) "+" else "-"
        doubleTapFlash = DoubleTapFlash(
            zone = if (seconds >= 0) Zone.RIGHT else Zone.LEFT,
            text = "$sign${kotlin.math.abs(seconds)} s  ·  ${format(target)}",
            id = System.nanoTime(),
        )
        flashJob = scope.launch {
            delay(650)
            doubleTapFlash = null
        }
    }

    fun resetZoom() {
        zoomScale = 1f; panX = 0f; panY = 0f
        showToast("Zoom reset")
    }

    // ---------------------------------------------------------------- tracks
    private fun prepareTrackRestoreForClip(itemKey: String) {
        if (ephemeralSession) {
            audioRestoredForKey = itemKey
            subtitleRestoredForKey = itemKey
            return
        }
        val savedAudio = prefs.audioSelection(itemKey)
        val savedSub = prefs.subtitleSelection(itemKey)
        audioRestoredForKey = if (savedAudio == null || savedAudio.mode == Player4MediaPolicy.TrackSelectionMode.DISABLED) itemKey else null
        subtitleRestoredForKey = if (savedSub == null || savedSub.mode == Player4MediaPolicy.TrackSelectionMode.DISABLED) itemKey else null

        val params = exo.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        when (savedAudio?.mode) {
            Player4MediaPolicy.TrackSelectionMode.DISABLED -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                params.setPreferredAudioLanguage(null)
            }
            Player4MediaPolicy.TrackSelectionMode.TRACK -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                params.setPreferredAudioLanguage(Player4MediaPolicy.normalizeLanguage(savedAudio.language))
            }
            else -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                params.setPreferredAudioLanguage(Player4MediaPolicy.normalizeLanguage(preferredAudioLanguageState))
            }
        }

        when (savedSub?.mode) {
            Player4MediaPolicy.TrackSelectionMode.DISABLED -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                params.setPreferredTextLanguage(null)
            }
            Player4MediaPolicy.TrackSelectionMode.TRACK -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                params.setPreferredTextLanguage(Player4MediaPolicy.normalizeLanguage(savedSub.language))
            }
            else -> {
                params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                params.setPreferredTextLanguage(null)
            }
        }

        runCatching { exo.trackSelectionParameters = params.build() }
    }

    private fun toCandidates(choices: List<TrackChoice>): List<Player4MediaPolicy.TrackCandidate> =
        choices.mapIndexed { idx, c ->
            Player4MediaPolicy.TrackCandidate(
                index = idx,
                trackId = c.trackId ?: c.groupId,
                language = c.language,
                label = c.rawLabel ?: c.label,
                channelCount = c.channelCount,
                roleFlags = c.roleFlags,
                mimeType = c.mimeType,
            )
        }

    private fun restoreSavedTracksIfNeeded(
        audio: List<TrackChoice>,
        subs: List<TrackChoice>,
    ) {
        if (ephemeralSession) return
        val key = clip.key
        var paramsBuilder: androidx.media3.common.TrackSelectionParameters.Builder? = null
        fun builder() = paramsBuilder ?: exo.trackSelectionParameters.buildUpon().also { paramsBuilder = it }

        val isReady = runCatching { exo.playbackState == Player.STATE_READY }.getOrDefault(false)

        if (audioRestoredForKey != key && audio.isNotEmpty()) {
            val saved = prefs.audioSelection(key)
            if (saved == null || saved.mode != Player4MediaPolicy.TrackSelectionMode.TRACK) {
                audioRestoredForKey = key
            } else {
                val matchedIdx = Player4MediaPolicy.matchSavedTrack(saved, toCandidates(audio))
                val target = matchedIdx?.let { audio.getOrNull(it) }
                if (target != null && target.supported) {
                    if (selectedAudio == matchedIdx) {
                        audioRestoredForKey = key
                    } else {
                        val group = resolveGroup(target, C.TRACK_TYPE_AUDIO)
                        if (group != null) {
                            audioRestoredForKey = key
                            builder()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .setOverrideForType(TrackSelectionOverride(group, target.trackIndex))
                        }
                    }
                } else if (isReady) {
                    // All container tracks have settled and saved track is genuinely absent or unsupported.
                    audioRestoredForKey = key
                }
            }
        }

        if (subtitleRestoredForKey != key) {
            val saved = prefs.subtitleSelection(key)
            if (saved?.mode == Player4MediaPolicy.TrackSelectionMode.DISABLED) {
                subtitleRestoredForKey = key
                if (!exo.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) {
                    builder()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                }
            } else if (subs.isNotEmpty()) {
                if (saved == null || saved.mode != Player4MediaPolicy.TrackSelectionMode.TRACK) {
                    subtitleRestoredForKey = key
                } else {
                    val matchedIdx = Player4MediaPolicy.matchSavedTrack(saved, toCandidates(subs))
                    val target = matchedIdx?.let { subs.getOrNull(it) }
                    if (target != null) {
                        if (selectedSubtitle == matchedIdx) {
                            subtitleRestoredForKey = key
                        } else {
                            val group = resolveGroup(target, C.TRACK_TYPE_TEXT)
                            if (group != null) {
                                subtitleRestoredForKey = key
                                builder()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .setOverrideForType(TrackSelectionOverride(group, target.trackIndex))
                            }
                        }
                    } else if (isReady) {
                        subtitleRestoredForKey = key
                    }
                }
            }
        }

        paramsBuilder?.let { b -> runCatching { exo.trackSelectionParameters = b.build() } }
    }

    private fun refreshTracks() {
        val tracks = exo.currentTracks
        data class RawTrack(val groupIndex: Int, val trackIndex: Int, val format: androidx.media3.common.Format, val supported: Boolean)
        val rawAudio = mutableListOf<RawTrack>()
        val rawSubs = mutableListOf<RawTrack>()
        var selectedAudioIdx: Int? = null
        var selectedSubIdx: Int? = null

        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until group.length) {
                    // R2-02: Never drop existing container audio tracks just because the device
                    // lacks a decoder (e.g., AC3/EAC3 on devices without Dolby decoders).
                    val supported = group.isTrackSupported(i)
                    rawAudio += RawTrack(groupIndex, i, group.getTrackFormat(i), supported)
                    if (supported && group.isTrackSelected(i)) selectedAudioIdx = rawAudio.lastIndex
                }
            } else if (group.type == C.TRACK_TYPE_TEXT) {
                for (i in 0 until group.length) {
                    val supported = group.isTrackSupported(i)
                    rawSubs += RawTrack(groupIndex, i, group.getTrackFormat(i), supported)
                    if (supported && group.isTrackSelected(i)) selectedSubIdx = rawSubs.lastIndex
                }
            }
        }

        val audioLangCounts = rawAudio.groupingBy { Player4MediaPolicy.normalizeLanguage(it.format.language) }.eachCount()
        val audio = rawAudio.mapIndexed { idx, raw ->
            val group = tracks.groups[raw.groupIndex]
            val f = raw.format
            val lang = Player4MediaPolicy.normalizeLanguage(f.language)
            val dupLang = (audioLangCounts[lang] ?: 0) > 1
            TrackChoice(
                groupIndex = raw.groupIndex,
                trackIndex = raw.trackIndex,
                label = Player4MediaPolicy.formatTrackLabel(
                    rawLabel = f.label,
                    rawLanguage = f.language,
                    channelCount = f.channelCount,
                    fallbackIndex = idx,
                    isSubtitle = false,
                    includeChannelHint = dupLang,
                ),
                language = f.language,
                groupId = runCatching { group.mediaTrackGroup.getFormat(0).id }.getOrNull(),
                trackId = f.id,
                channelCount = f.channelCount,
                roleFlags = f.roleFlags,
                mimeType = f.sampleMimeType,
                rawLabel = f.label,
                supported = raw.supported,
                unsupportedReason = if (raw.supported) null else Player4MediaPolicy.unsupportedAudioReason(f.sampleMimeType),
            )
        }
        val subs = rawSubs.mapIndexed { idx, raw ->
            val group = tracks.groups[raw.groupIndex]
            val f = raw.format
            TrackChoice(
                groupIndex = raw.groupIndex,
                trackIndex = raw.trackIndex,
                label = Player4MediaPolicy.formatTrackLabel(
                    rawLabel = f.label,
                    rawLanguage = f.language,
                    channelCount = -1,
                    fallbackIndex = idx,
                    isSubtitle = true,
                ),
                language = f.language,
                groupId = runCatching { group.mediaTrackGroup.getFormat(0).id }.getOrNull(),
                trackId = f.id,
                channelCount = -1,
                roleFlags = f.roleFlags,
                mimeType = f.sampleMimeType,
                rawLabel = f.label,
                supported = raw.supported,
                unsupportedReason = if (raw.supported) null else "Subtitle format not supported on this device",
            )
        }
        audioGroups = audio
        subtitleGroups = subs
        selectedAudio = selectedAudioIdx
        selectedSubtitle = selectedSubIdx
        restoreSavedTracksIfNeeded(audio, subs)
    }

    /** Resolves the current Media3 group for [choice] by stable identity, not a stale index. */
    private fun resolveGroup(choice: TrackChoice, type: Int): androidx.media3.common.TrackGroup? {
        val groups = exo.currentTracks.groups
        val refs = groups.map { group ->
            Player4MediaPolicy.TrackGroupRef(
                type = group.type,
                identity = runCatching { group.mediaTrackGroup.getFormat(0).id }.getOrNull(),
            )
        }
        val index = Player4MediaPolicy.resolveTrackGroupIndex(
            groups = refs,
            preferredIdentity = choice.groupId,
            fallbackIndex = choice.groupIndex,
            expectedType = type,
        ) ?: return null
        val group = groups.getOrNull(index) ?: return null
        if (choice.trackIndex !in 0 until group.length) return null
        if (!group.isTrackSupported(choice.trackIndex)) return null
        return group.mediaTrackGroup
    }

    fun selectAudio(choice: TrackChoice?) {
        val params = exo.trackSelectionParameters.buildUpon()
        params.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        if (choice == null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            params.setPreferredAudioLanguage(null)
            if (!ephemeralSession) {
                prefs.saveAudioSelection(
                    clip.key,
                    Player4MediaPolicy.SavedTrackSelection(Player4MediaPolicy.TrackSelectionMode.DISABLED),
                )
            }
            audioRestoredForKey = clip.key
        } else {
            if (!choice.supported) {
                showToast(choice.unsupportedReason ?: Player4MediaPolicy.unsupportedAudioReason(choice.mimeType))
                return
            }
            val group = resolveGroup(choice, C.TRACK_TYPE_AUDIO)
            if (group == null) {
                showToast("That audio track is no longer available")
                dismissDialog()
                return
            }
            params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            params.setPreferredAudioLanguage(Player4MediaPolicy.normalizeLanguage(choice.language))
            params.setOverrideForType(TrackSelectionOverride(group, choice.trackIndex))
            val idx = audioGroups.indexOfFirst {
                it.groupIndex == choice.groupIndex && it.trackIndex == choice.trackIndex
            }.takeIf { it >= 0 } ?: 0
            val saved = Player4MediaPolicy.buildSavedSelection(toCandidates(audioGroups), idx)
            if (!ephemeralSession) prefs.saveAudioSelection(clip.key, saved)
            audioRestoredForKey = clip.key
        }
        exo.trackSelectionParameters = params.build()
        showToast(choice?.let { "Audio: ${it.label}" } ?: "Audio disabled")
        dismissDialog()
    }

    fun selectSubtitle(choice: TrackChoice?) {
        val params = exo.trackSelectionParameters.buildUpon()
        params.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (choice == null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            params.setPreferredTextLanguage(null)
            activeCues = emptyList()
            if (!ephemeralSession) {
                prefs.saveSubtitleSelection(
                    clip.key,
                    Player4MediaPolicy.SavedTrackSelection(Player4MediaPolicy.TrackSelectionMode.DISABLED),
                )
            }
            subtitleRestoredForKey = clip.key
        } else {
            if (!choice.supported) {
                showToast(choice.unsupportedReason ?: "Subtitle format not supported on this device")
                return
            }
            val group = resolveGroup(choice, C.TRACK_TYPE_TEXT)
            if (group == null) {
                showToast("That subtitle track is no longer available")
                dismissDialog()
                return
            }
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            params.setPreferredTextLanguage(Player4MediaPolicy.normalizeLanguage(choice.language))
            params.setOverrideForType(TrackSelectionOverride(group, choice.trackIndex))
            val idx = subtitleGroups.indexOfFirst {
                it.groupIndex == choice.groupIndex && it.trackIndex == choice.trackIndex
            }.takeIf { it >= 0 } ?: 0
            val saved = Player4MediaPolicy.buildSavedSelection(toCandidates(subtitleGroups), idx)
            if (!ephemeralSession) prefs.saveSubtitleSelection(clip.key, saved)
            subtitleRestoredForKey = clip.key
        }
        exo.trackSelectionParameters = params.build()
        showToast(choice?.let { "Subtitle: ${it.label}" } ?: "Subtitles off")
        dismissDialog()
    }

    // ---------------------------------------------------------------- lifecycle
    /** G20-03: a screen that does not own the engine must not pause it. */
    fun onPause() { if (!processOwned) exo.pause() }
    /** The engine's position right now, safe to call during teardown (G9-01). */
    fun livePosition(): Long =
        runCatching { exo.currentPosition }.getOrDefault(positionMs)

    /** Authoritative presentation timestamp (ms) of the last rendered video frame (`R2-01`). */
    fun renderedVideoPtsMs(): Long = backend.lastRenderedVideoPtsMs

    /** Measured `|renderedPts - target|` accuracy delta (ms) for the last exact seek (`R2-01`). */
    fun frameAccuracyErrorMs(): Long = backend.lastFrameAccuracyErrorMs

    /**
     * Stops this screen's work without releasing the engine.
     *
     * Used when the engine is process-owned (background audio): releasing it here would kill the
     * playback the service is meant to keep alive.
     */
    fun detach() {
        // G8-03: the ticker runs in this screen's composition scope, so it cannot outlive the
        // screen. Playback continues in background-audio mode, but the A-B loop is screen-scoped
        // and stops with it (G23-07: removed the contradictory G7-04 comment).
        ticker?.cancel()
        decoderObserverJob?.cancel()
        sleepJob?.cancel(); flashJob?.cancel(); toastJob?.cancel(); hideJob?.cancel(); hudClearJob?.cancel()
        // The sleep timer itself stays armed: with no attached screen it pauses the process engine.
        SleepTimer.detach(sleepOwner)
        if (this::playerListener.isInitialized) runCatching { exo.removeListener(playerListener) }
        audioFx.onStateChanged = null
        backend.onSeekPositionReconciled = null
        // Single authoritative owner (`P2-04`): only release when screen-owned; PlaybackEngineHolder
        // owns and releases sharedAudioFx when background audio is active.
        if (ownsAudioFx) audioFx.release()
        if (!ephemeralSession && durationMs > 0) prefs.savePosition(clip.key, livePosition(), durationMs)
    }

    fun release() {
        ticker?.cancel(); decoderObserverJob?.cancel()
        sleepJob?.cancel(); flashJob?.cancel(); toastJob?.cancel(); hideJob?.cancel(); hudClearJob?.cancel()
        SleepTimer.detach(sleepOwner)
        if (!ephemeralSession && durationMs > 0) prefs.savePosition(clip.key, livePosition(), durationMs)
        audioFx.onStateChanged = null
        if (ownsAudioFx) audioFx.release()
        // G24-03: release through the backend so its sampler/rescue handler/diagnostics also stop.
        backend.release()
    }

    companion object {
        fun format(ms: Long): String {
            if (ms <= 0) return "0:00"
            val total = ms / 1000
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}

/** Which third of the screen a gesture touched. */
enum class Zone { LEFT, CENTRE, RIGHT }

/** Title for a drawer row, kept in one place so the UI and the spec cannot drift. */
fun rowKey(section: DrawerSection, row: String): String = "${section.name}:$row"
