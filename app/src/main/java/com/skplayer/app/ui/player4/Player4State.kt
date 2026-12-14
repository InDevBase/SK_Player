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
import kotlin.math.roundToInt

/** One of the three clips bundled with the prototype. */
data class DemoClip(
    val id: String,
    val title: String,
    val asset: String,
    val subtitle: String?,
    val description: String,
    val posterTop: Int,
    val posterBottom: Int,
)

val DEMO_CLIPS = listOf(
    DemoClip("16x9", "demo_16x9", "demo42/demo_16x9.mp4", "demo42/subs/demo.srt", "854 × 480 · 45 s · H.264 + AAC + SRT", 0xFF1B3A5C.toInt(), 0xFF0A1826.toInt()),
    DemoClip("multi", "demo_multitrack", "demo42/demo_multitrack.mkv", "demo42/subs/demo_multitrack.srt", "640 × 360 · 30 s · 2 audio tracks + embedded subtitle", 0xFF2C3E60.toInt(), 0xFF121A2E.toInt()),
    DemoClip("4x3", "demo_4x3", "demo42/demo_4x3.mp4", null, "640 × 480 · 20 s · 4:3 source, for the aspect ratios", 0xFF3A2A4A.toInt(), 0xFF16101F.toInt()),
)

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
    TOOLS("Tools", listOf("Share", "Delete", "Rename", "Sleep Timer", "Properties", "Settings")),
}

/** Dialogs and sheets the player can show. Exactly one at a time, like the reference. */
sealed interface PlayerDialog {
    data object Speed : PlayerDialog
    data object AspectRatio : PlayerDialog
    data object VideoZoom : PlayerDialog
    data object AudioTrack : PlayerDialog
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
    data class SpecOnly(val title: String, val detail: String) : PlayerDialog
    data object Queue : PlayerDialog
    data object AbRepeat : PlayerDialog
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
) {
    /** Top edge of the bottom chrome band in root coordinates, measured at layout. */
    var chromeTopPx by mutableFloatStateOf(0f)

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

    private fun refreshDecoder() {
        val name = backend.activeDecoder().codecName
        if (name != decoderName) {
            decoderName = name
            decoderKind = DecoderInfo.classify(name)
        }
    }

    /**
     * The production engine for this screen.
     *
     * The integration build hands in the engine built by `playback.Media3Backend`, so the 4.2
     * chrome runs on exactly the same Media3 stack as the shipped player (same renderers, same
     * decoder fallback, same subtitle/sync path). No second decoder stack is created here.
     */
    val exo: ExoPlayer = backend.exoPlayer

    /**
     * The one listener this screen registers (G6-02). detach() removes it, so an engine that
     * outlives the screen does not accumulate listeners from every visit.
     */
    private lateinit var playerListener: Player.Listener


    /** Persistent resume positions, history and player preferences. */
    val prefs = Player4Prefs(context)

    /** Last position written to disk, so the ticker throttles its writes. */
    private var lastSavedMs = 0L

    init {
        // G6-05: only a screen that owns the engine may start it here. With background audio the
        // engine may be deliberately paused (e.g. from the notification), and opening the screen
        // must not override that.
        if (!processOwned) exo.playWhenReady = true
    }

    /**
     * Apply the persisted player preferences.
     *
     * Called once after construction (the properties below are declared later in the class, so an
     * `init` block cannot touch them): the Settings sheet writes these values, so they must come
     * back on the next visit instead of being claimed and forgotten (audit G1-08/G1-09).
     */
    fun applyPreferences() {
        prefs.aspectForAll?.let { name ->
            AspectOption.entries.firstOrNull { it.name == name }?.let { aspect = it }
        }
        autoHideMs = prefs.autoHideMs
        seekStepS = prefs.seekStepS
        keepScreenOn = prefs.keepScreenOn
        // Restore the chip state without asking the window to rotate on every open: only an
        // explicit non-zero choice pins the orientation (G4-06 follow-up).
        orientationLockState = prefs.orientationLock
        landscapeSeekButtonsState = prefs.landscapeSeekButtons
        if (prefs.orientationLock != 0) orientationWriter?.invoke(prefs.orientationLock)
    }

    /** Real audio post-processing bound to the renderer's session (see AudioEnhance). */
    val audioFx = AudioEnhance()

    val boostDb: Float get() = audioFx.boostDb
    val boostAvailable: Boolean get() = audioFx.boostAvailable
    val eqAvailable: Boolean get() = audioFx.eqAvailable

    /** Last audio session the renderer reported; 0 until playback starts. */
    var audioSessionId by mutableIntStateOf(0)
        private set

    fun audioFxError(): String? = audioFx.boostError ?: audioFx.eqError
    fun setBoostDb(db: Float) = audioFx.applyBoostDb(db)
    fun chooseEqPreset(index: Int) = audioFx.choosePreset(index)
    fun setEqBand(band: Int, level: Short) = audioFx.setBandLevel(band, level)

    // subtitle appearance chosen in the style dialog, applied by PlayerScreen
    var subtitleColorIndex by mutableIntStateOf(0)
        private set
    var subtitleBackgroundIndex by mutableIntStateOf(0)
        private set
    var subtitleRaised by mutableStateOf(false)

    fun chooseSubtitleColor(index: Int) { subtitleColorIndex = index.coerceIn(0, 2) }
    fun chooseSubtitleBackground(index: Int) { subtitleBackgroundIndex = index.coerceIn(0, 1) }

    /** Playlist the queue dialog and next/previous act on. */
    var queueIndex by mutableIntStateOf(0)
        private set

    fun nextClip() {
        if (DEMO_CLIPS.isEmpty()) return
        // G7-02: the timeline holds one item, so Media3's own shuffle/repeat had nothing to
        // order. The queue arithmetic lives here and honours the user's shuffle choice.
        val next = if (shuffle && DEMO_CLIPS.size > 1) {
            var candidate = queueIndex
            while (candidate == queueIndex) candidate = (0 until DEMO_CLIPS.size).random()
            candidate
        } else {
            (queueIndex + 1) % DEMO_CLIPS.size
        }
        queueIndex = next
        open(DEMO_CLIPS[queueIndex])
    }

    fun previousClip() {
        if (DEMO_CLIPS.isEmpty()) return
        queueIndex = (queueIndex - 1 + DEMO_CLIPS.size) % DEMO_CLIPS.size
        open(DEMO_CLIPS[queueIndex])
    }

    /** Real share sheet for the current clip reference. */
    fun shareCurrent() {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, clip.title)
            putExtra(
                android.content.Intent.EXTRA_TEXT,
                "SK Player 4.2 prototype · ${clip.title} (${clip.description})",
            )
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(android.content.Intent.createChooser(send, "Share clip").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { showToast("No app can share this clip") }
    }

    fun playQueueItem(index: Int) {
        if (index !in DEMO_CLIPS.indices) return
        queueIndex = index
        open(DEMO_CLIPS[index])
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // ---- navigation (so the debug bridge can open a clip deterministically) ----
    var inPlayer by mutableStateOf(false)

    // ---- media ----
    var clip by mutableStateOf(DEMO_CLIPS[0]); private set
    var isPlaying by mutableStateOf(true); private set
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
    var seekPreviewMs by mutableLongStateOf(-1L); private set
    var seekDeltaSeconds by mutableFloatStateOf(0f); private set
    var doubleTapFlash by mutableStateOf<DoubleTapFlash?>(null); private set
    var holdSpeed by mutableStateOf(false); private set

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
        subtitleOffsetMs = (subtitleOffsetMs + deltaMs).coerceIn(-30_000L, 30_000L)
        offsets.subtitleMs = subtitleOffsetMs
        syncWriter?.invoke(subtitleOffsetMs, audioOffsetMs)
        showToast("Subtitle " + (if (subtitleOffsetMs >= 0) "+" else "") + subtitleOffsetMs / 1000.0 + "s")
    }

    fun nudgeAudioOffset(deltaMs: Long) {
        audioOffsetMs = (audioOffsetMs + deltaMs).coerceIn(-5_000L, 5_000L)
        offsets.audioMs = audioOffsetMs
        syncWriter?.invoke(subtitleOffsetMs, audioOffsetMs)
        showToast("Audio " + (if (audioOffsetMs >= 0) "+" else "") + audioOffsetMs + "ms")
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
    private var autoHideMsState by mutableLongStateOf(MX.AUTO_HIDE_MS)
    var autoHideMs: Long
        get() = autoHideMsState
        set(value) {
            autoHideMsState = value
            prefs.autoHideMs = value
            showChrome(keep = true)
        }

    private var seekStepState by mutableIntStateOf(Behaviour.SEEK_STEP_S)
    var seekStepS: Int
        get() = seekStepState
        set(value) {
            seekStepState = value
            prefs.seekStepS = value
        }

    private var keepScreenOnState by mutableStateOf(true)
    var keepScreenOn: Boolean
        get() = keepScreenOnState
        set(value) {
            keepScreenOnState = value
            prefs.keepScreenOn = value
        }

    private var orientationLockState by mutableIntStateOf(0)   // 0 auto, 1 portrait, 2 landscape
    var orientationLock: Int
        get() = orientationLockState
        set(value) {
            orientationLockState = value
            prefs.orientationLock = value
            orientationWriter?.invoke(value)
        }

    /** Seeds the displayed offsets from the engine that really applies them (G5-09). */
    fun restoreOffsets(subtitleMs: Long, audioMs: Long) {
        subtitleOffsetMs = subtitleMs
        audioOffsetMs = audioMs
        offsets.subtitleMs = subtitleMs
        offsets.audioMs = audioMs
    }

    /** True when the process engine owns the audio session's effects (GLM G4-10). */
    var externalAudioFx: Boolean = false

    /** Installed by the activity: 0 auto, 1 portrait, 2 landscape (GLM G4-06). */
    var orientationWriter: ((Int) -> Unit)? = null
    // MX's landscape row has no -10/+10 buttons; SK keeps that default and offers the
    // pair as an opt-in for people who want it back
    var landscapeSeekButtons: Boolean
        get() = landscapeSeekButtonsState
        set(value) {
            landscapeSeekButtonsState = value
            prefs.landscapeSeekButtons = value
        }
    private var landscapeSeekButtonsState by mutableStateOf(false)

    fun chooseAspect(option: AspectOption) { aspect = option }
    fun chooseSubtitleSize(size: Float) { subtitleSize = size.coerceIn(0.6f, 2f) }
    fun chooseZoomMode(mode: ZoomMode) {
        zoomMode = mode
        if (mode == ZoomMode.FIT) { zoomScale = 1f; panX = 0f; panY = 0f }
    }
    var resumePrompt by mutableStateOf<Long?>(null); private set
    var hasChromeHint by mutableStateOf(true); private set

    // ---- tracks ----
    var audioGroups by mutableStateOf<List<TrackChoice>>(emptyList()); private set
    var subtitleGroups by mutableStateOf<List<TrackChoice>>(emptyList()); private set
    var selectedAudio by mutableStateOf<Int?>(null); private set
    var selectedSubtitle by mutableStateOf<Int?>(null); private set

    data class TrackChoice(val groupIndex: Int, val trackIndex: Int, val label: String, val language: String?)

    data class DoubleTapFlash(val zone: Zone, val text: String, val id: Long)

    private var ticker: Job? = null
    private var sleepJob: Job? = null
    private var flashJob: Job? = null
    private var toastJob: Job? = null
    private var hideJob: Job? = null

    init {
        volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        playerListener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) scheduleHide() else showChrome(keep = true)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    // Background audio: the media service is only promoted once there is something
                    // to play. Starting it earlier tripped Android's startForeground deadline.
                    onReady?.invoke()
                    durationMs = exo.duration.coerceAtLeast(0L)
                    refreshTracks()
                    refreshDecoder()
                    // The renderer may have created its audio session before this listener
                    // existed, so take it from the player as soon as it is ready.
                    val sid = runCatching { exo.audioSessionId }.getOrDefault(0)
                    if (sid != 0 && sid != audioSessionId) {
                        audioSessionId = sid
                        // G4-10: with background audio the process engine already owns the
                        // session's effects; a second Equalizer on the same session would take
                        // control away from it, so this screen stays out of the way and says so.
                        if (externalAudioFx) audioFx.markExternal() else audioFx.attach(sid)
                    }
                }
                if (state == Player.STATE_ENDED) {
                    isPlaying = false
                    showChrome(keep = true)
                    // G7-02: Loop All advances to the next clip in the queue, which a one-item
                    // Media3 timeline could never do on its own.
                    if (loopMode == LoopMode.ALL && DEMO_CLIPS.size > 1) {
                        nextClip()
                    } else {
                        showToast("End of ${clip.title}")
                    }
                }
            }
            override fun onTracksChanged(tracks: Tracks) { refreshTracks(); refreshDecoder() }
            override fun onAudioSessionIdChanged(sessionId: Int) {
                audioSessionId = sessionId
                if (externalAudioFx) audioFx.markExternal() else audioFx.attach(sessionId)
            }
        }
        exo.addListener(playerListener)
        ticker = scope.launch {
            while (true) {
                delay(200)
                // With the chrome hidden nothing on screen shows the clock, so publishing a new
                // position every 200 ms only invalidated the composition (the audit measured
                // these as needless frames). Gestures refresh the position when they start.
                // A-B repeat is a playback rule, not a UI rule: it must run while the keys are
                // hidden too, so the check sits outside the visibility guard.
                refreshDecoder()
                val p = exo.currentPosition
                if (abStartMs >= 0 && abEndMs > abStartMs && p >= abEndMs) exo.seekTo(abStartMs)
                // G9-01: the resume position must follow the engine even when the chrome is
                // hidden (that is when a viewer watches for minutes).
                if (p - lastSavedMs > 2_000L || lastSavedMs - p > 2_000L) {
                    lastSavedMs = p
                    prefs.savePosition(clip.asset, p, durationMs)
                }
                val visible = chromeVisible || seekPreviewMs >= 0 || holdSpeed || doubleTapFlash != null
                if (!visible) continue
                if (p != positionMs) {
                    positionMs = p
                    bufferedMs = exo.bufferedPosition
                    if (durationMs == 0L) durationMs = exo.duration.coerceAtLeast(0L)
                }
            }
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
    fun openRequested(clip: DemoClip) {
        if (processOwned) {
            val playing = exo.currentMediaItem?.mediaId
                ?.let { id -> DEMO_CLIPS.firstOrNull { it.asset == id } }
            if (playing != null) {
                adopt(playing)
                return
            }
        }
        open(clip)
    }

    /** Re-attaches this screen to what the engine is already playing, without touching it. */
    private fun adopt(playing: DemoClip) {
        this.clip = playing
        DEMO_CLIPS.indexOfFirst { it.asset == playing.asset }
            .takeIf { it >= 0 }?.let { queueIndex = it }
        durationMs = exo.duration.coerceAtLeast(0L)
        positionMs = exo.currentPosition
        isPlaying = exo.isPlaying
        runCatching { exo.audioSessionId }.getOrDefault(0).takeIf { it != 0 }
            ?.let { audioSessionId = it }
        refreshTracks()
    }

    fun open(clip: DemoClip, startMs: Long = 0L) {
        // Write the outgoing position first, so history is never lost on Next/Previous.
        if (durationMs > 0) prefs.savePosition(this.clip.asset, positionMs, durationMs)
        this.clip = clip
        val subs = clip.subtitle?.let {
            MediaItem.SubtitleConfiguration.Builder(Uri.parse("asset:///$it"))
                .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                .setLanguage("en")
                .setLabel("English (SRT)")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }
        val item = MediaItem.Builder()
            .setUri("asset:///${clip.asset}")
            // G5-01/G5-04: the media id identifies the item for the decoder read-back and for the
            // per-clip sync offsets; without it every clip shared one key.
            .setMediaId(clip.asset)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(clip.title)
                    .build()
            )
            .apply { subs?.let { setSubtitleConfigurations(listOf(it)) } }
            .build()
        val resume = if (startMs > 0L) startMs else prefs.resumeAt(clip.asset)
        (backend as? com.skplayer.app.playback.Media3Backend)?.noteMediaId(clip.asset)
        exo.setMediaItem(item, resume)
        exo.prepare()
        prefs.markWatched(clip.asset)
        exo.playWhenReady = true
        // attach the audio effects to the session of this item (a new item gets a new one)
        runCatching { exo.audioSessionId }.getOrDefault(0).takeIf { it != 0 }?.let {
            audioSessionId = it
            // G6-01: the listener callbacks guard this; open() did not, so Next/re-entry created
            // a second Equalizer on the process engine's session.
            if (externalAudioFx) audioFx.markExternal() else audioFx.attach(it)
        }
        zoomScale = 1f; panX = 0f; panY = 0f
        abStartMs = -1; abEndMs = -1
        showChrome()
    }

    /** Explicit play/pause for the PiP action and the media notification. */
    fun play() {
        exo.play()
    }

    fun pause() {
        exo.pause()
    }


    fun showUnlockHint() = showToast("Unlock first")

    /** Called once per prepared item; the activity uses it to promote the media service. */
    var onReady: (() -> Unit)? = null

    /** Who owns the engine: the process (background audio) or this screen. */
    fun engineOwner(): String = if (processOwned) "process" else "screen"

    /** Set when a preference needs the engine rebuilt; the activity recreates itself once. */
    var recreateForPrefs by mutableStateOf(false)
        private set

    fun clearRecreateFlag() {
        recreateForPrefs = false
    }

    /** Asks the screen to rebuild the engine once, after the user has been told why. */
    fun requestEngineRebuild() {
        recreateForPrefs = true
    }

    fun backgroundAudioEnabled(): Boolean =
        com.skplayer.app.playback.BackgroundPlayback.isEnabled(context)

    /**
     * Background audio changes engine ownership (screen-owned vs process-owned), which cannot be
     * swapped under a running player, so the screen restarts and tells the user why.
     */
    fun setBackgroundAudio(enabled: Boolean) {
        com.skplayer.app.playback.BackgroundPlayback.setEnabled(context, enabled)
        showToast(
            if (enabled) "Background audio on - reopening the player"
            else "Background audio off - reopening the player",
        )
        recreateForPrefs = true
    }

    fun togglePlay() {
        if (exo.playbackState == Player.STATE_ENDED) {
            exo.seekTo(0); exo.play()
        } else if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceIn(0L, durationMs.coerceAtLeast(0L))
        exo.seekTo(target)
        // The exposed position has to move immediately: `snapshotFlow(currentPosition)` is
        // not a snapshot state, so while paused the clock used to stay on the old value
        // until playback resumed (and a seek-by then computed from a stale position).
        positionMs = target
    }

    fun seekBy(seconds: Int = seekStepS) {
        // G7-03: with the chrome hidden the position snapshot stops updating, so a double-tap
        // seek must start from the engine's real position.
        val live = runCatching { exo.currentPosition }.getOrDefault(positionMs)
        val target = (live + seconds * 1000L).coerceIn(0L, durationMs.coerceAtLeast(0L))
        exo.seekTo(target)
        positionMs = target
        flashSeek(seconds, target)
    }

    fun applySpeed(value: Float) {
        speed = value.coerceIn(Behaviour.SPEED_MIN, Behaviour.SPEED_MAX)
        exo.setPlaybackSpeed(if (holdSpeed) Behaviour.SPEED_HOLD else speed)
    }

    fun startHold() {
        holdSpeed = true
        exo.setPlaybackSpeed(Behaviour.SPEED_HOLD)
    }

    fun endHold() {
        holdSpeed = false
        exo.setPlaybackSpeed(speed)
    }

    fun chooseLoop(mode: LoopMode) {
        loopMode = mode
        // G7-02: REPEAT_MODE_ALL over a single-item timeline is indistinguishable from ONE, so
        // Loop All is enforced over the real queue in the end-of-item branch instead.
        exo.repeatMode = when (mode) {
            LoopMode.OFF -> Player.REPEAT_MODE_OFF
            LoopMode.ONE -> Player.REPEAT_MODE_ONE
            LoopMode.ALL -> Player.REPEAT_MODE_OFF
        }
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
        showToast(if (shuffle) "Shuffle on - Next picks a random clip" else "Shuffle off")
    }

    fun setAbStart() {
        abStartMs = positionMs; abEndMs = -1
        showToast("A set at ${format(abStartMs)}")
    }

    fun setAbEnd() {
        if (abStartMs < 0) return showToast("Set A first")
        abEndMs = positionMs
        showToast("A-B ${format(abStartMs)} - ${format(abEndMs)}")
    }

    fun clearAb() { abStartMs = -1; abEndMs = -1; showToast("A-B cleared") }

    fun setSleepTimer(minutes: Int) {
        sleepTimerMinutes = minutes
        sleepJob?.cancel()
        if (minutes > 0) {
            sleepJob = scope.launch {
                delay(minutes * 60_000L)
                exo.pause()
                sleepTimerMinutes = 0
                showToast("Sleep timer: paused")
            }
            showToast("Sleep in $minutes min")
        } else showToast("Sleep timer off")
    }

    // ---------------------------------------------------------------- chrome
    fun toggleChrome() {
        if (locked) return
        if (chromeVisible) hideChrome() else showChrome()
    }

    fun showChrome(keep: Boolean = false) {
        if (locked) return
        chromeVisible = true
        hasChromeHint = false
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
    }

    fun dismissDialog() {
        dialog = null
        if (isPlaying) scheduleHide()
    }

    /** Re-emit the current dialog so a row that just changed a preference redraws. */
    fun refreshDialog() {
        val current = dialog ?: return
        dialog = null
        dialog = current
    }

    fun toggleLock() {
        locked = !locked
        if (locked) { chromeVisible = false; drawerOpen = false; dialog = null }
        else showChrome()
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
    fun debugPan(x: Float, y: Float) { panX = x; panY = y }

    // ---------------------------------------------------------------- gestures
    fun onSeekStart() {
        // the ticker skips updates while the chrome is hidden, so read the truth here
        positionMs = exo.currentPosition
        seekPreviewMs = positionMs
        hideJob?.cancel()
    }

    fun onSeekMove(deltaSeconds: Float, targetMs: Long) {
        this.seekDeltaSeconds = deltaSeconds
        seekPreviewMs = targetMs
    }

    fun onSeekEnd(commit: Boolean) {
        val target = seekPreviewMs
        seekPreviewMs = -1L
        if (commit && target >= 0) exo.seekTo(target)
        showChrome()
    }

    private var baseBrightness = 0.5f
    private var baseVolume = 0.5f

    /** Gesture start: remember the values the drag is relative to. */
    fun onGestureBegin() {
        // G6-06: a hardware key or another app can change the real stream volume while this
        // screen is open; a gesture must be relative to the value the user actually hears.
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }
        baseBrightness = brightness
        baseVolume = volume
    }

    fun onBrightness(delta: Float) {
        brightnessTouched = true
        brightness = (baseBrightness + delta).coerceIn(0.02f, 1f)
        hudBrightness = brightness
        hudVolume = null
        if (isPlaying) hideJob?.cancel()
    }

    fun onVolume(delta: Float) {
        volume = (baseVolume + delta).coerceIn(0f, 1f)
        hudVolume = volume
        hudBrightness = null
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * max).roundToInt(), 0)
        if (isPlaying) hideJob?.cancel()
    }

    fun onGestureEnd() {
        hudBrightness = null
        hudVolume = null
        showChrome()
    }

    fun onZoom(scale: Float) {
        zoomScale = (zoomScale * scale).coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
        if (zoomScale < 1.05f) { panX = 0f; panY = 0f }
    }

    fun onPan(dx: Float, dy: Float) {
        if (zoomScale <= 1.02f) return
        panX += dx
        panY += dy
    }

    fun onTwoFingerEnd() {
        if (zoomScale > 1f) showToast("Zoom ${"%.1f".format(zoomScale)}x - drag to pan")
    }

    fun onDoubleTap(zone: Zone) {
        when (zone) {
            Zone.LEFT -> seekBy(-seekStepS)
            Zone.RIGHT -> seekBy(seekStepS)
            Zone.CENTRE -> togglePlay()
        }
    }

    /** Absolute zoom, used by the pinch handler. */
    fun setZoom(value: Float) {
        zoomScale = value.coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
        if (zoomScale < 1.05f) { panX = 0f; panY = 0f }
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
    private fun refreshTracks() {
        val tracks = exo.currentTracks
        val audio = mutableListOf<TrackChoice>()
        val subs = mutableListOf<TrackChoice>()
        var selectedAudioIdx: Int? = null
        var selectedSubIdx: Int? = null
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until group.length) {
                    val f = group.getTrackFormat(i)
                    if (!group.isTrackSupported(i)) continue
                    audio += TrackChoice(groupIndex, i, f.label ?: f.language ?: "Track ${i + 1}", f.language)
                    if (group.isTrackSelected(i)) selectedAudioIdx = audio.lastIndex
                }
            } else if (group.type == C.TRACK_TYPE_TEXT) {
                for (i in 0 until group.length) {
                    val f = group.getTrackFormat(i)
                    if (!group.isTrackSupported(i)) continue
                    subs += TrackChoice(groupIndex, i, f.label ?: f.language ?: "Subtitle ${i + 1}", f.language)
                    if (group.isTrackSelected(i)) selectedSubIdx = subs.lastIndex
                }
            }
        }
        audioGroups = audio
        subtitleGroups = subs
        selectedAudio = selectedAudioIdx
        selectedSubtitle = selectedSubIdx
    }

    fun selectAudio(choice: TrackChoice?) {
        val params = exo.trackSelectionParameters.buildUpon()
        exo.currentTracks.groups.forEach { params.clearOverridesOfType(C.TRACK_TYPE_AUDIO) }
        if (choice == null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            val group = exo.currentTracks.groups[choice.groupIndex]
            params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
        }
        exo.trackSelectionParameters = params.build()
        showToast(choice?.let { "Audio: ${it.label}" } ?: "Audio disabled")
        dismissDialog()
    }

    fun selectSubtitle(choice: TrackChoice?) {
        val params = exo.trackSelectionParameters.buildUpon()
        exo.currentTracks.groups.forEach { params.clearOverridesOfType(C.TRACK_TYPE_TEXT) }
        if (choice == null) {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val group = exo.currentTracks.groups[choice.groupIndex]
            params.setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
        }
        exo.trackSelectionParameters = params.build()
        showToast(choice?.let { "Subtitle: ${it.label}" } ?: "Subtitles off")
        dismissDialog()
    }

    // ---------------------------------------------------------------- lifecycle
    fun onPause() { exo.pause() }
    /**
     * Stops this screen's work without releasing the engine.
     *
     * Used when the engine is process-owned (background audio): releasing it here would kill the
     * playback the service is meant to keep alive.
     */
    /** The engine's position right now, safe to call during teardown (G9-01). */
    private fun livePosition(): Long =
        runCatching { exo.currentPosition }.getOrDefault(positionMs)

    fun detach() {
        // G7-04: the A-B loop is enforced by the ticker, and with a process-owned engine playback
        // continues after this screen is gone, so the ticker stays when a loop is armed.
        // G8-03: the ticker runs in this screen's composition scope, so it cannot outlive the
        // screen no matter what this code does. Playback continues in background-audio mode, but
        // the A-B loop is screen-scoped and stops with it - stated instead of implied.
        ticker?.cancel()
        sleepJob?.cancel(); flashJob?.cancel(); toastJob?.cancel(); hideJob?.cancel()
        if (this::playerListener.isInitialized) runCatching { exo.removeListener(playerListener) }
        // G5-02: a screen's effects must not be left to the finaliser (or fight the engine's).
        audioFx.release()
        if (durationMs > 0) prefs.savePosition(clip.asset, livePosition(), durationMs)
    }

    fun release() {
        ticker?.cancel(); sleepJob?.cancel(); flashJob?.cancel(); toastJob?.cancel(); hideJob?.cancel()
        if (durationMs > 0) prefs.savePosition(clip.asset, livePosition(), durationMs)
        // G4-14: a screen's loudness/equalizer effects must not outlive the screen that owns them.
        audioFx.release()
        exo.release()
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
