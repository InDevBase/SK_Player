package com.skplayer.app.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Rational
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import android.view.LayoutInflater
import android.widget.FrameLayout
import android.view.PixelCopy
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.skplayer.app.R
import com.skplayer.app.ScreenshotStore
import com.skplayer.app.data.PlaybackHistory
import com.skplayer.app.data.PlaybackSession
import com.skplayer.app.data.UriSafety
import com.skplayer.app.playback.AbRepeatController
import com.skplayer.app.playback.AbRepeatKeys
import com.skplayer.app.playback.CodecProbe
import com.skplayer.app.playback.DecoderPolicy
import com.skplayer.app.playback.DecoderStateKind
import com.skplayer.app.playback.DecoderStatusClassifier
import com.skplayer.app.playback.DecoderRequest
import com.skplayer.app.playback.Media3Backend
import com.skplayer.app.playback.MediaRequest
import com.skplayer.app.playback.EqualizerModel
import com.skplayer.app.playback.BackgroundPlayback
import com.skplayer.app.playback.PlatformEqualizer
import com.skplayer.app.playback.PlaybackNavigation
import com.skplayer.app.playback.PlaybackOwnership
import com.skplayer.app.playback.PlaybackOwnershipPolicy
import com.skplayer.app.playback.PlaybackQueueManager
import com.skplayer.app.playback.PlaybackEngineHolder
import com.skplayer.app.playback.ThumbnailExtractor
import com.skplayer.app.playback.SyncOffset
import com.skplayer.app.playback.SyncOffsetPolicy
import com.skplayer.app.playback.SyncTarget
import com.skplayer.app.playback.SubtitleStyle
import com.skplayer.app.playback.SubtitleStyleStore
import com.skplayer.app.playback.SubtitleStyling
import com.skplayer.app.playback.PlaybackFailureClassifier
import com.skplayer.app.playback.PlaybackRetry
import com.skplayer.app.playback.PlaybackSnapshot
import com.skplayer.app.playback.PlaybackTransition
import com.skplayer.app.playback.RetryCoordinator
import com.skplayer.app.service.PlaybackService
import com.skplayer.app.service.Notifications
import com.skplayer.app.formatDuration
import com.skplayer.app.formatSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val Navy = Color(0xFF091321)
private val Panel = Color(0xFF0D1A2B)
private val PanelSoft = Color(0xFF102034)
private val Accent = Color(0xFF43B5FF)
private val AccentDeep = Color(0xFF1768F5)
private val TextPrimary = Color(0xFFF7FBFF)
private val TextSecondary = Color(0xB3C9D8EC)
private val GlassBorder = Color(0x1AFFFFFF)
private val TrackDim = Color(0x3DFFFFFF)
private val BufferedDim = Color(0x7AFFFFFF)

/**
 * Brightness/volume overlay state. Held in its own [androidx.compose.runtime.MutableState]
 * and read only by [LevelHudLayer], so a gesture updates one small composable
 * instead of recomposing the whole player (device feedback, P1).
 */
private data class LevelHudState(
    val isVolume: Boolean,
    val fraction: Float,
    val muted: Boolean = false,
)

private data class AudioChoice(val label: String, val group: TrackGroup)

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    uri: Uri,
    title: String,
    onBack: () -> Unit,
    hasNext: Boolean = false,
    onPlayNext: (() -> Unit)? = null,
    onRepeatAdvance: (() -> Unit)? = null,
    hasPrev: Boolean = false,
    onPlayPrev: (() -> Unit)? = null,
    startFromBeginning: Boolean = false,
    // Durable session restore (final gate, Task 2): position, paused/playing
    // state, speed and the visible player settings are applied once.
    restorePositionMs: Long? = null,
    restorePlaying: Boolean? = null,
    restoreSpeed: Float? = null,
    restoreAspectMode: String? = null,
    // Task 2: an external subtitle chosen for this video is part of the durable
    // session, so it must come back with the video instead of being dropped.
    restoreSubtitleUri: String? = null,
    onSessionSnapshot: (positionMs: Long, playing: Boolean, speed: Float, subtitle: String?, aspect: String?) -> Unit =
        { _, _, _, _, _ -> },
    onRestoreConsumed: () -> Unit = {},
    pipActive: Boolean = false,
    insecureLink: Boolean = false,
    onPlaybackActiveChanged: (Boolean) -> Unit = {},
    onVideoDimensionsChanged: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val initialBrightness = remember {
        activity?.window?.attributes?.screenBrightness ?: -1f
    }

    // 4.0: the engine is created through the PlaybackBackend seam (see
    // playback/Media3Backend.kt), which enables Media3's documented decoder
    // fallback and pins the extension renderer mode to OFF (none is packaged).
    // Subtitle timing: persisted per media under a hashed key and read live by the
    // decoder wrapper, so a change applies to the next cue without a reload.
    var subtitleOffsetMs by remember(uri) {
        mutableLongStateOf(
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)
                .getLong(SyncOffsetPolicy.key(uri.toString(), SyncTarget.SUBTITLE), 0L),
        )
    }
    var subtitleSyncSheetOpen by remember { mutableStateOf(false) }
    // Audio timing: a real PCM delay prefix (playback/DelayAudioProcessor.kt).
    var audioOffsetMs by remember(uri) {
        mutableLongStateOf(
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)
                .getLong(SyncOffsetPolicy.key(uri.toString(), SyncTarget.AUDIO), 0L),
        )
    }
    var audioSyncSheetOpen by remember { mutableStateOf(false) }
    // P3: with background audio enabled the engine belongs to the process (the
    // service owns it) so it survives the screen; otherwise this screen owns it and
    // leaving the player stops playback, exactly as in 3.5. Read once per screen on
    // purpose: switching owners mid-playback would need a handover for no benefit,
    // so the toggle applies the next time a video is opened.
    val useBackgroundEngine = remember { BackgroundPlayback.isEnabled(context) }
    // P3-02: ownership is explicit. Entering with background audio enabled releases any
    // previous engine first; entering without it stops the service and releases the
    // process-owned engine, so a local engine and a background engine never coexist.
    val desiredOwner = remember {
        PlaybackOwnershipPolicy.desiredOwner(useBackgroundEngine)
    }
    // Creating the holder is a plain object lookup; the *transition* (stopping the
    // service, releasing a previous engine) is a side effect and therefore runs in a
    // LaunchedEffect, never during composition.
    val engineHolder = remember {
        if (useBackgroundEngine) PlaybackEngineHolder.get(context) else null
    }
    // Audit R8-01: the engine may be created here, after Activity.onStart already ran, so the
    // screen claims ownership itself. The key is stable for the screen's lifetime and the claim
    // is dropped on dispose, which is exactly when the screen stops owning the player.
    val screenOwnerKey = remember { Any() }
    DisposableEffect(engineHolder) {
        engineHolder?.attach(screenOwnerKey)
        onDispose { engineHolder?.detach(screenOwnerKey) }
    }
    LaunchedEffect(Unit) {
        PlaybackOwnership.reconcile(
            context = context,
            to = desiredOwner,
            startService = { /* started on READY, see ensureBackgroundService() */ },
            stopService = { ctx ->
                val stopIntent = Intent(ctx, PlaybackService::class.java)
                runCatching { ctx.stopService(stopIntent) }
            },
        )
    }
    val backend = remember {
        engineHolder?.backend ?: Media3Backend(
            context,
            subtitleOffsetMs = { subtitleOffsetMs },
            audioOffsetMs = { audioOffsetMs },
        )
    }
    val player = remember(backend) { backend.exoPlayer }
    // The media service promotes the same engine to a foreground playback session,
    // which is what keeps decoding alive with the screen off. It is started when the
    // player is actually ready (or playing), never on a bare screen open: a foreground
    // service that has nothing to play violates the platform's start deadline.
    var serviceStartError by remember { mutableStateOf<String?>(null) }
    fun ensureBackgroundService() {
        if (!useBackgroundEngine) return
        if (!Notifications.canPost(context)) {
            // Android 13+ without the notification permission: a foreground media
            // service cannot show its controls, so stay in the foreground instead of
            // starting something the user cannot control.
            serviceStartError = "Allow notifications to keep audio playing in the background"
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, PlaybackService::class.java),
            )
        }.onFailure {
            // Never swallowed: the user is told background audio did not start.
            serviceStartError = "Background audio could not start"
        }
    }

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    var isPlaying by remember { mutableStateOf(false) }
    var playWhenReady by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    val showPause = playWhenReady && !ended
    val advanceQueue by rememberUpdatedState(onRepeatAdvance)
    var buffering by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    // Audit item 1: the listener below is registered once, so it must read the
    // *current* uri/mac id through state, never a value captured at composition.
    val uriNow by rememberUpdatedState(uri)
    val currentMediaId = uri.toString()
    val mediaIdNow by rememberUpdatedState(currentMediaId)
    // Audit item 2: track ids are only valid once the new timeline exists, so a
    // re-prepare parks its snapshot here and it is applied in onTracksChanged.
    var pendingRestore by remember { mutableStateOf<PlaybackSnapshot?>(null) }
    var pendingRestoreMediaId by remember { mutableStateOf<String?>(null) }
    // Audit E02: the retry budget is bound to the media it belongs to.
    val retryCoordinator = remember { RetryCoordinator() }
    // A-B repeat (P4, audit item 5): the controller owns the loop policy, bounds and
    // the pending-seek latch; the screen only feeds positions and persists the
    // segment per media under a hashed key.
    val abRepeat = remember { AbRepeatController() }
    // Platform equalizer: one instance per player screen, attached to the live
    // audio session and released with the player.
    val equalizer = remember {
        engineHolder?.equalizer ?: PlatformEqualizer(context)
    }
    // The queue is shared with the library and the service when the process owns the
    // engine; a screen-local manager keeps the same persisted order otherwise.
    val queueManager = remember {
        engineHolder?.queue ?: PlaybackQueueManager(context, player)
    }
    var queueRevision by remember { mutableIntStateOf(0) }
    var queueSheetOpen by remember { mutableStateOf(false) }
    // Seek preview thumbnails: extraction runs off the main thread, keyed by the
    // frame index, so dragging cancels the frames it no longer needs.
    val thumbnailExtractor = remember { ThumbnailExtractor(context) }
    // Advanced subtitle styling, applied to Media3's own SubtitleView.
    val subtitleStyleStore = remember { SubtitleStyleStore(context) }
    var subtitleStyle by remember { mutableStateOf(subtitleStyleStore.load()) }
    var subtitleStyleSheetOpen by remember { mutableStateOf(false) }
    fun commitSubtitleStyle(next: SubtitleStyle) {
        subtitleStyle = next.clamped()
        subtitleStyleStore.save(subtitleStyle)
    }
    var previewFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var equalizerSheetOpen by remember { mutableStateOf(false) }
    var equalizerRevision by remember { mutableIntStateOf(0) }
    var abLabel by remember(uri) { mutableStateOf("Set A") }
    var abEnabled by remember(uri) { mutableStateOf(true) }
    fun abPrefs() = context.getSharedPreferences("sk_player_ab_repeat", Context.MODE_PRIVATE)
    fun loadAbRepeat(mediaId: String) {
        abRepeat.restore(
            AbRepeatKeys.decode(abPrefs().getString(AbRepeatKeys.forMedia(mediaId), null)),
        )
        abLabel = abRepeat.state().label()
    }
    fun cycleAbRepeat() {
        val state = abRepeat.cycle(player.currentPosition, player.duration.coerceAtLeast(0L))
        abLabel = state.label()
        val key = AbRepeatKeys.forMedia(uriNow.toString())
        val encoded = if (state.isActive) AbRepeatKeys.encode(state) else null
        abPrefs().edit {
            if (encoded != null) putString(key, encoded) else remove(key)
        }
    }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    val inPip = pipActive
    // The lifecycle observer is registered once, so it must read the *current*
    // PiP flag. A captured `false` used to pause playback when the app went to
    // the background while already in Picture-in-Picture.
    val inPipNow by rememberUpdatedState(inPip)
    var audioTracks by remember { mutableStateOf<List<AudioChoice>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<AudioChoice>>(emptyList()) }
    var subtitleEnabled by remember { mutableStateOf(false) }
    var selectedSubtitleLabel by remember { mutableStateOf<String?>(null) }
    var selectedAudioLabel by remember { mutableStateOf<String?>(null) }
    var showSubtitleDialog by rememberSaveable { mutableStateOf(false) }
    var showAudioDialog by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var transportMenuOpen by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    val currentRepeatMode by rememberUpdatedState(repeatMode)
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var speed by remember {
        mutableFloatStateOf(restoreSpeed?.let { PlaybackSession.normaliseSpeed(it) } ?: 1f)
    }
    var aspectMode by remember {
        mutableStateOf(
            restoreAspectMode?.let { name ->
                runCatching { AspectMode.valueOf(name) }.getOrNull()
            } ?: loadAspectMode(context)
        )
    }
    // Restore is applied exactly once per opened video; later re-entries from
    // the library must use normal history behaviour.
    var restorePending by remember(uri) {
        mutableStateOf(restorePositionMs != null || restorePlaying != null)
    }
    var orientationMode by remember { mutableStateOf(loadOrientationMode(context)) }
    var aspectHud by remember { mutableStateOf<String?>(null) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showInitHint by remember(uri) { mutableStateOf(false) }
    var immersive by rememberSaveable { mutableStateOf(true) }
    var captureMessage by remember { mutableStateOf<String?>(null) }
    var captureUri by remember { mutableStateOf<Uri?>(null) }
    var subtitleUri by remember(uri) {
        mutableStateOf(restoreSubtitleUri?.let { runCatching { it.toUri() }.getOrNull() })
    }
    var lastLoadedUri by remember { mutableStateOf<String?>(null) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var videoFormat by remember { mutableStateOf<Format?>(null) }
    // 4.0: what this device can actually do with the current stream. Probed off
    // the main thread once per format; purely informational, so the app never
    // offers a decoder mode it cannot honour.
    // Audit item 3: the label follows the engine's real decoder state through the
    // backend flow, so a decoder change (or a reset on media replacement) is
    // reflected instead of being read once.
    val activeDecoderStatus by backend.decoderStatus.collectAsState()
    var predictedDecoderLabel by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { CodecProbe.prefetch() } }
    }
    LaunchedEffect(videoFormat, videoWidth, videoHeight) {
        val format = videoFormat ?: return@LaunchedEffect
        val transfer = format.colorInfo?.colorTransfer
        val request = DecoderRequest(
            mimeType = format.sampleMimeType,
            width = videoWidth,
            height = videoHeight,
            tenBit = transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG,
        )
        predictedDecoderLabel = withContext(Dispatchers.IO) {
            runCatching {
                val capabilities = CodecProbe.cachedOrNull().orEmpty()
                val decision = DecoderPolicy.decide(request, capabilities)
                DecoderStatusClassifier.available(decision, format.sampleMimeType)?.label()
            }.getOrNull()
        }
    }
    // An ACTIVE decoder always wins; otherwise the prediction is shown, labelled as
    // such, and "not reported yet" when neither is known.
    val decoderLabel: String? = when (activeDecoderStatus.kind) {
        DecoderStateKind.ACTIVE -> activeDecoderStatus.label()
        DecoderStateKind.AVAILABLE -> activeDecoderStatus.label()
        DecoderStateKind.UNKNOWN -> predictedDecoderLabel
    }
    var audioFormat by remember { mutableStateOf<Format?>(null) }
    var fileSizeBytes by remember { mutableLongStateOf(0L) }
    var volumeMuted by remember { mutableStateOf(false) }
    var seekable by remember { mutableStateOf(false) }
    var sleepRemainingSec by remember { mutableLongStateOf(0L) }

    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val screenWidthDp = configuration.screenWidthDp
    val compact = screenWidthDp < 560
    // P2: the side rails follow the window size (they are side elements and are
    // never clipped by the transport row), while the transport row itself is
    // sized from the width actually available (R09, BoxWithConstraints below).
    val chrome = TransportLayout.planChrome(
        availableWidthDp = TransportLayout.availableForScreen(screenWidthDp),
        availableHeightDp = configuration.screenHeightDp,
        hasPrev = hasPrev && onPlayPrev != null,
        hasNext = hasNext && onPlayNext != null,
    )
    // BUG08: no interactive control is smaller than the 48dp touch target.
    val controlSize = if (screenWidthDp < 640) 48.dp else 52.dp
    val sidePad = when {
        screenWidthDp < 380 -> 6.dp
        screenWidthDp < 420 -> 8.dp
        screenWidthDp < 640 -> 12.dp
        else -> 20.dp
    }
    val centerPlaySize = if (configuration.screenHeightDp < 420) 72.dp else 86.dp
    val centerLift = when {
        configuration.screenHeightDp < 340 -> 36.dp
        configuration.screenHeightDp < 480 -> 28.dp
        else -> 0.dp
    }
    val isNetworkStream = uri.scheme?.lowercase() in setOf("http", "https", "rtsp")
    val playbackStarted = prepared || isPlaying
    val effectiveResizeMode = aspectMode.resizeMode()

    var dragging by remember { mutableStateOf(false) }
    var seekPreview by remember { mutableLongStateOf(0L) }
    var seekDelta by remember { mutableLongStateOf(0L) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    var locked by rememberSaveable { mutableStateOf(false) }
    var longPressActive by remember { mutableStateOf(false) }
    var pressState by remember { mutableIntStateOf(0) }
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var lastTapY by remember { mutableFloatStateOf(0f) }
    var lastGestureSeekAt by remember { mutableLongStateOf(0L) }
    var indicator by remember { mutableStateOf<String?>(null) }
    // MX-documented behaviour: tap the elapsed time to switch to remaining.
    var timeLabelMode by rememberSaveable { mutableStateOf(TimeLabelMode.ELAPSED) }
    // Device feedback (P1): the level HUD owns its state, and the values that
    // decide whether a system call is needed live in plain holders so writing
    // them never schedules a recomposition.
    val levelHud = remember { mutableStateOf<LevelHudState?>(null) }
    val appliedBrightness = remember { floatArrayOf(LevelGate.NOT_APPLIED) }
    val appliedVolumeIndex = remember { intArrayOf(-1) }
    // BUG06: any in-flight drag or pinch blocks the auto-hide timer.
    var gestureActive by remember { mutableStateOf(false) }
    var insecureDismissed by rememberSaveable(uri) { mutableStateOf(false) }
    var displayTitle by remember(uri) { mutableStateOf(title) }
    var resumedFromHistory by remember { mutableStateOf(false) }

    val uriKey = remember(uri) { uri.toString() }
    // R04: listeners are registered once, so they must read the *current*
    // media identity instead of the one captured at composition time.
    val currentUriKey by rememberUpdatedState(uriKey)

    fun savePosition(targetKey: String? = null) {
        // The session snapshot is written even at position 0 so a paused
        // state, a speed change or a subtitle choice is durable.
        onSessionSnapshot(
            runCatching { player.currentPosition }.getOrDefault(0L),
            runCatching { player.playWhenReady }.getOrDefault(false),
            speed,
            subtitleUri?.toString(),
            aspectMode.name,
        )
        val key = targetKey ?: player.currentMediaItem?.mediaId ?: return
        val position = runCatching { player.currentPosition }.getOrDefault(0L)
        if (position <= 0L) return
        // Hashed identifiers only: raw stream URLs never reach preferences (P3-046/P3-047).
        PlaybackHistory.save(context, key, position)
    }

    fun savePreviousPosition(previousKey: String?) {
        val key = previousKey ?: return
        val position = runCatching { player.currentPosition }.getOrDefault(0L)
        if (position > 0L) PlaybackHistory.save(context, key, position)
    }

    /**
     * P1: a window-brightness write is a WindowManager transaction. Only push it
     * when the effective panel value really changed.
     */
    fun applyBrightness(value: Float) {
        val window = activity?.window ?: return
        if (!LevelGate.shouldApplyBrightness(appliedBrightness[0], value)) return
        val target = value.coerceIn(PlayerMath.MIN_BRIGHTNESS, 1f)
        appliedBrightness[0] = target
        val attrs = window.attributes
        attrs.screenBrightness = target
        window.attributes = attrs
    }

    /**
     * P1: `setStreamVolume` is a Binder call into the audio service. Only issue
     * it when the quantised stream index actually changed.
     */
    fun applyVolume(value: Float) {
        val index = LevelGate.volumeIndex(value, maxVolume)
        if (!LevelGate.shouldApplyVolume(appliedVolumeIndex[0], index)) return
        appliedVolumeIndex[0] = index
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0) }
        if (value > 0f && volumeMuted) volumeMuted = false
    }

    /** Repaints the HUD only for a visible (1 %) change. */
    fun updateLevelHud(isVolume: Boolean, fraction: Float) {
        val shown = levelHud.value
        val next = LevelGate.displayPercent(fraction)
        val sameKind = shown != null && shown.isVolume == isVolume
        if (sameKind && !LevelGate.shouldUpdateHud(LevelGate.displayPercent(shown.fraction), next)) {
            return
        }
        levelHud.value = LevelHudState(
            isVolume = isVolume,
            fraction = fraction,
            muted = isVolume && volumeMuted,
        )
    }

    /**
     * Window brightness is BRIGHTNESS_OVERRIDE_NONE (-1) while automatic
     * brightness is active, so fall back to the real system level (P1-028).
     */
    fun currentBrightness(): Float {
        val window = activity?.window ?: return 0.5f
        val value = window.attributes.screenBrightness
        if (value >= 0f) return value
        val system = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (system / 255f).coerceIn(PlayerMath.MIN_BRIGHTNESS, 1f)
    }

    fun setVolumeFraction(value: Float) = applyVolume(value)

    fun currentVolumeFraction(): Float =
        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume

    fun toggleMute() {
        val muted = runCatching {
            audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
        }.getOrDefault(false)
        runCatching {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (muted) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE,
                0,
            )
        }
        volumeMuted = !muted
    }

    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    LaunchedEffect(subtitleStyle) {
        playerViewHolder[0]?.subtitleView?.let { view ->
            SubtitleStyling.apply(view, subtitleStyle)
        }
    }


    fun buildPipParams(autoEnter: Boolean?): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
        if (autoEnter != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { builder.setAutoEnterEnabled(autoEnter) }
        }
        pipRatio(videoWidth, videoHeight)?.let { (w, h) ->
            builder.setAspectRatio(Rational(w, h))
        }
        playerViewHolder[0]?.let { view ->
            val rect = Rect()
            if (view.getGlobalVisibleRect(rect)) {
                runCatching { builder.setSourceRectHint(rect) }
            }
        }
        return builder.build()
    }

    fun enterPip() {
        val act = activity ?: return
        val entered = runCatching {
            act.enterPictureInPictureMode(buildPipParams(autoEnter = null))
        }.getOrDefault(false)
        if (entered) {
            controlsVisible = false
        } else {
            // P1-072: never fail silently.
            captureUri = null
            captureMessage = "Picture-in-picture isn't available right now"
        }
    }

    fun selectText(group: TrackGroup?, label: String?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, group == null)
            .apply {
                if (group != null) setOverrideForType(TrackSelectionOverride(group, 0))
            }
            .build()
        subtitleEnabled = group != null
        selectedSubtitleLabel = label
    }

    fun selectAudio(group: TrackGroup?, label: String?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .apply {
                if (group != null) setOverrideForType(TrackSelectionOverride(group, 0))
            }
            .build()
        selectedAudioLabel = label
    }

    /**
     * The stable id of the currently selected track of [type], or null.
     * Audit E02: the retry restores by id, so it must read the real selection.
     */
    fun selectedTrackId(type: Int): String? = runCatching {
        player.currentTracks.groups.firstOrNull { group ->
            group.type == type && group.isSelected && group.length > 0
        }?.getTrackFormat(0)?.id
    }.getOrNull()

    /** Re-applies a track selection by id after a re-prepare. Unknown ids are ignored. */
    fun restoreTrack(type: Int, trackId: String?) {
        if (trackId == null) {
            if (type == C.TRACK_TYPE_TEXT) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
            return
        }
        runCatching {
            player.currentTracks.groups.forEach { group ->
                if (group.type != type) return@forEach
                for (index in 0 until group.length) {
                    if (group.getTrackFormat(index).id == trackId) {
                        player.trackSelectionParameters =
                            player.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(type)
                                .setTrackTypeDisabled(type, false)
                                .setOverrideForType(
                                    TrackSelectionOverride(group.mediaTrackGroup, index),
                                )
                                .build()
                        return
                    }
                }
            }
        }
    }

    /**
     * The single media-replacement path (integration review).
     *
     * Every replacement - first load, retry, restart, playlist advance - goes
     * through the backend, so decoder status, the analytics generation and the
     * pending track restore are reset by exactly one code path.
     */
    fun replaceMedia(playUri: Uri, subtitle: Uri?, startMs: Long) {
        pendingRestore = null
        pendingRestoreMediaId = null
        // The queue is the authority: when this video is queued, load the whole queue
        // at that index so the engine timeline and the queue can never diverge.
        val queueIndex = queueManager.indexOf(playUri.toString())
        if (queueIndex >= 0 && queueManager.state.items.size > 1) {
            queueManager.playAt(queueIndex, startMs)
            engineHolder?.refreshOffsets(playUri.toString())
            return
        }
        backend.setMedia(
            MediaRequest(
                uri = playUri.toString(),
                startPositionMs = startMs.coerceAtLeast(0L),
                subtitleUri = subtitle?.toString(),
                // Audit round 4: the notification and the now-playing bar get the
                // library's display name, never the URI.
                title = title,
            ),
        )
    }

    fun seekBy(deltaMs: Long) {
        // BUG17: never offer a seek the media cannot honour.
        if (!seekable || player.isCurrentMediaItemLive) return
        val current = player.currentPosition
        val duration = player.duration
        val target = if (duration > 0) {
            (current + deltaMs).coerceIn(0L, duration)
        } else {
            (current + deltaMs).coerceAtLeast(0L)
        }
        runCatching { player.seekTo(target) }
        positionMs = target
        indicator = if (deltaMs < 0) "-10s" else "+10s"
        interactionTick++
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun togglePlayPause() {
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekToDefaultPosition()
            player.play()
        } else if (player.playWhenReady) player.pause() else player.play()
        interactionTick++
    }

    fun setAspect(mode: AspectMode) {
        aspectMode = mode
        saveAspectMode(context, mode)
        aspectHud = if (mode == AspectMode.FILL) "Fill (stretch)" else mode.label
        interactionTick++
        zoom = 1f
        panX = 0f
        panY = 0f
    }

    fun cycleAspect() {
        setAspect(aspectMode.next())
    }

    fun setOrientation(mode: OrientationMode) {
        orientationMode = mode
        saveOrientationMode(context, mode)
        aspectHud = "Orientation · ${mode.label}"
        interactionTick++
    }

    fun cycleOrientation() {
        setOrientation(orientationMode.next())
    }

    fun toggleFullscreen() {
        immersive = !immersive
    }

    BackHandler {
        // P1-043: a locked screen cannot navigate away by accident.
        if (locked) {
            controlsVisible = true
            interactionTick++
        } else {
            savePosition()
            onBack()
        }
    }

    fun captureScreenshot() {
        val act = activity ?: return
        val window = act.window
        val decor = window.decorView
        val width = decor.width.takeIf { it > 0 }
            ?: context.resources.displayMetrics.widthPixels
        val height = decor.height.takeIf { it > 0 }
            ?: context.resources.displayMetrics.heightPixels
        if (width <= 0 || height <= 0) {
            captureMessage = "Couldn't capture this screen"
            return
        }
        // P1-071: allocation failures (low memory, huge surfaces) are reported
        // instead of crashing, and the bitmap is always recycled exactly once.
        val bitmap = runCatching {
            createBitmap(width, height)
        }.getOrNull()
        if (bitmap == null) {
            captureMessage = "Not enough memory to save a screenshot"
            return
        }
        runCatching {
            PixelCopy.request(
                window,
                bitmap,
                { result ->
                    if (result != PixelCopy.SUCCESS) {
                        bitmap.recycle()
                        captureMessage = "This video doesn't allow screenshots"
                    } else {
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                ScreenshotStore.save(context, bitmap)
                            }
                            bitmap.recycle()
                            if (saved != null) {
                                captureUri = saved
                                captureMessage = if (Build.VERSION.SDK_INT >= 29) {
                                    "Saved to Pictures/SK Player Captures"
                                } else {
                                    "Screenshot saved to SK Player Captures"
                                }
                            } else {
                                captureMessage = "Couldn't save screenshot"
                            }
                        }
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }.onFailure {
            bitmap.recycle()
            captureMessage = "Couldn't capture this screen"
        }
    }

    fun takeScreenshot() {
        // P1-069: capture a clean frame. Controls, dialogs, HUDs and previous
        // result banners are hidden before PixelCopy runs.
        moreMenuOpen = false
        settingsOpen = false
        showSubtitleDialog = false
        showAudioDialog = false
        indicator = null
        aspectHud = null
        captureUri = null
        captureMessage = null
        controlsVisible = false
        scope.launch {
            delay(360)
            captureScreenshot()
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { picked ->
        if (picked != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    picked,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            subtitleUri = picked
            subtitleEnabled = true
            selectedSubtitleLabel = picked.lastPathSegment?.substringAfterLast('/')
        }
    }

    LaunchedEffect(uri, subtitleUri) {
        val key = uri.toString()
        val sameVideo = lastLoadedUri == key
        if (!sameVideo) savePreviousPosition(lastLoadedUri)
        val wasPlaying = if (sameVideo) player.playWhenReady else true
        val savedPosition = if (sameVideo) 0L else {
            PlaybackHistory.resumePoint(context, key)?.positionMs ?: 0L
        }
        // Issue #2: the decision lives in the pure policy so it is unit tested.
        val start = startPositionFor(
            sameVideo = sameVideo,
            currentPositionMs = if (sameVideo) player.currentPosition else 0L,
            startFromBeginning = startFromBeginning,
            restorePending = restorePending,
            restorePositionMs = restorePositionMs,
            savedPositionMs = savedPosition,
        )
        if (!sameVideo && startFromBeginning) PlaybackHistory.clear(context, uri)
        lastLoadedUri = key
        // E02: a new media item resets the retry budget for that item only.
        retryCoordinator.onMediaStart(key)
        // A parked restore belongs to the media that failed; a new media must not
        // receive it (self-review finding).
        pendingRestore = null
        loadAbRepeat(key)
        // A new video always starts with its controls visible.
        if (!sameVideo) controlsVisible = true
        if (!sameVideo) {
            zoom = 1f
            panX = 0f
            panY = 0f
            subtitleEnabled = subtitleUri != null
            textTracks = emptyList()
            selectedSubtitleLabel = subtitleUri?.lastPathSegment?.substringAfterLast('/')
            selectedAudioLabel = null
            prepared = false
            videoWidth = 0
            videoHeight = 0
            videoFormat = null
            audioFormat = null
            // P1-037: the previous timeline must never leak into a new video.
            positionMs = 0L
            durationMs = 0L
            bufferedMs = 0L
            seekPreview = 0L
            seekDelta = 0L
            seekable = false
            sleepRemainingSec = 0L
            // S-16: banners and the double-tap window belong to one video; a
            // screenshot toast or a pending first tap must not leak into the next.
            captureMessage = null
            captureUri = null
            lastTapTime = 0L
            lastTapX = 0f
            lastTapY = 0f
            // P1-063: a subtitle choice for the previous video must not stick.
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
        playbackError = null
        ended = false
        resumedFromHistory = !sameVideo && !startFromBeginning && start > 0L
        // P3-05: with the process-owned engine the media may already be loaded (the
        // user is reopening the player from the notification or the now-playing bar).
        // Replacing it would restart playback from the saved position; attach instead.
        val alreadyLoaded = useBackgroundEngine &&
            player.currentMediaItem?.mediaId == key &&
            player.playbackState != Player.STATE_IDLE
        if (!alreadyLoaded) {
            replaceMedia(uri, subtitleUri, start)
        }
        player.playWhenReady = playWhenReadyFor(
            sameVideo = sameVideo,
            wasPlaying = wasPlaying,
            restorePending = restorePending,
            restorePlaying = restorePlaying,
        )
        if (restorePending) {
            restorePending = false
            onRestoreConsumed()
        }
    }

    // A content:// URI from an external app often has no readable title, so the
    // real display name is resolved for the header.
    LaunchedEffect(uri, title) {
        displayTitle = if (uri.scheme == "content" || uri.scheme == "file") {
            // Issue #5: DISPLAY_NAME comes from another app and is untrusted.
            withContext(Dispatchers.IO) { queryDisplayName(context, uri) }
                ?.let { UriSafety.safeLabel(it, title) }
                ?: title
        } else {
            title
        }
    }

    LaunchedEffect(uri) {
        fileSizeBytes = if (isNetworkStream) {
            0L
        } else {
            withContext(Dispatchers.IO) { queryFileSize(context, uri) }
        }
    }

    // P2-005/P2-006: an explicit orientation control, and portrait sources are
    // never silently forced into landscape.
    LaunchedEffect(orientationMode, videoWidth, videoHeight) {
        val act = activity ?: return@LaunchedEffect
        val resolved = resolveOrientation(orientationMode, videoWidth, videoHeight)
        val requested = when (resolved) {
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
        }
        runCatching { act.requestedOrientation = requested }
    }

    LaunchedEffect(immersive) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (immersive) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(captureMessage) {
        if (captureMessage != null) {
            delay(5000)
            captureMessage = null
        }
    }

    LaunchedEffect(uri, playbackStarted, isNetworkStream) {
        if (!playbackStarted) {
            delay(if (isNetworkStream) 120 else 400)
            if (!playbackStarted) showInitHint = true
        } else {
            showInitHint = false
        }
    }

    LaunchedEffect(aspectHud) {
        if (aspectHud != null) {
            delay(1300)
            aspectHud = null
        }
    }

    // Keep the Activity informed so it can auto-enter PiP only during real playback.
    LaunchedEffect(isPlaying, prepared, playbackError, inPip) {
        onPlaybackActiveChanged(
            shouldAutoEnterPip(
                isPlaying = isPlaying,
                isPrepared = prepared,
                hasError = playbackError != null,
                inPip = inPip,
            )
        )
    }
    LaunchedEffect(videoWidth, videoHeight) {
        if (videoWidth > 0 && videoHeight > 0) {
            onVideoDimensionsChanged(videoWidth, videoHeight)
        }
    }
    LaunchedEffect(inPip) {
        controlsVisible = !inPip
        if (inPip) {
            // P1-068: settings panels belong to the full-screen player only.
            settingsOpen = false
            moreMenuOpen = false
            showSubtitleDialog = false
            showAudioDialog = false
            dragging = false
        }
    }

    // Android 12+: let the system enter PiP automatically only while playing.
    LaunchedEffect(isPlaying, prepared, playbackError, videoWidth, videoHeight, inPip) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val act = activity ?: return@LaunchedEffect
            val auto = shouldAutoEnterPip(
                isPlaying = isPlaying,
                isPrepared = prepared,
                hasError = playbackError != null,
                inPip = inPip,
            )
            runCatching {
                act.setPictureInPictureParams(buildPipParams(auto))
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onPlaybackActiveChanged(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    activity?.setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                }
            }
        }
    }

    // P1-050/P1-051: leaving the app without PiP pauses playback instead of
    // letting audio run on from a closed screen. PiP keeps playing.
    //
    // Audit 4.1, session 32: this must not apply when background audio is enabled - that opt-in
    // exists precisely so playback continues after the screen is gone, and an unconditional pause
    // here stopped the engine the service had just taken ownership of, so the feature never worked
    // past the first screen-off. The position is still checkpointed either way.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!inPipNow && !useBackgroundEngine) runCatching { player.pause() }
                savePosition()
            }
            if (event == Lifecycle.Event.ON_PAUSE) {
                savePosition()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val reprepareCurrent by rememberUpdatedState<() -> Unit> {
        val snapshot = PlaybackTransition.capture(
            positionMs = player.currentPosition,
            playing = player.playWhenReady,
            speed = speed,
            audioTrackId = selectedTrackId(C.TRACK_TYPE_AUDIO),
            textTrackId = selectedTrackId(C.TRACK_TYPE_TEXT),
            subtitleUri = subtitleUri?.toString(),
            // Audit item 2: subtitle OFF is preserved as its own state, so the
            // restore cannot turn an intentional OFF back into auto-selection.
            subtitlesDisabled = !subtitleEnabled,
        )
        val externalSubtitle = snapshot.subtitleUri?.let { it.toUri() }
        // Audit item 4: never reset a live stream, and do not restart a video that
        // failed inside its last seconds when the timeline is unknown.
        val startAt = snapshot.startPosition(
            durationMs = player.duration,
            isLive = runCatching { player.isCurrentMediaItemLive }.getOrDefault(false),
        )
        // Audit item 2: the ids are re-applied when the new timeline reports its
        // tracks, not immediately after the asynchronous prepare().
        pendingRestore = snapshot
        pendingRestoreMediaId = uri.toString()
        replaceMedia(uri, externalSubtitle, startAt)
        player.setPlaybackSpeed(snapshot.speed)
        player.playWhenReady = snapshot.playing
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // With the process-owned engine the holder attaches the effect (it
                // outlives this screen); otherwise this screen owns it.
                if (!useBackgroundEngine) {
                    equalizer.attachAudioSession(audioSessionId)
                }
                equalizerRevision++
            }

            override fun onIsPlayingChanged(value: Boolean) {
                isPlaying = value
                if (value) {
                    prepared = true
                    ensureBackgroundService()
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReadyValue: Boolean, reason: Int) {
                playWhenReady = playWhenReadyValue
                if (!playWhenReadyValue) savePosition()
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                // 4.0 engine layer: a Media3 error becomes a structured failure, so
                // a decoder problem, a dead network and a damaged file no longer all
                // read as one opaque string (audit E06).
                val failure = PlaybackFailureClassifier.classify(error.errorCode)
                // E02: the decision is bound to the media it belongs to.
                val failedMediaId = player.currentMediaItem?.mediaId ?: mediaIdNow
                val action = retryCoordinator.onFailure(
                    failedMediaId,
                    failure,
                    positionMs = player.currentPosition,
                )
                if (action == PlaybackRetry.Action.Retry) {
                    // One automatic re-prepare per video, restoring the real state.
                    reprepareCurrent()
                } else {
                    // E06: predefined sentence only — never the raw Media3 message,
                    // which can contain a URL, a file path or a provider name.
                    playbackError = failure.message(
                        isNetwork = uriNow.scheme?.startsWith("http") == true,
                    )
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                val newlyEnded = state == Player.STATE_ENDED && !ended
                ended = state == Player.STATE_ENDED
                if (newlyEnded) {
                    controlsVisible = true
                    // R03: keep a durable "watched" record so the library still
                    // shows the completed mark after a restart, while
                    // shouldResume() refuses to resume into the credits.
                    val finishedKey = player.currentMediaItem?.mediaId ?: currentUriKey
                    PlaybackHistory.markCompleted(
                        context,
                        finishedKey,
                        player.duration.coerceAtLeast(0L),
                    )
                    resumedFromHistory = false
                    if (currentRepeatMode == Player.REPEAT_MODE_ALL) advanceQueue?.invoke()
                }
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    prepared = true
                    ensureBackgroundService()
                    retryCoordinator.onPlaybackReady(player.currentPosition)
                    abRepeat.onMediaReady(
                        durationMs = player.duration.coerceAtLeast(0L),
                        isLive = player.isCurrentMediaItemLive,
                        isSeekable = player.isCurrentMediaItemSeekable,
                    )
                    abEnabled = abRepeat.canLoop()
                    abLabel = abRepeat.state().label()
                    durationMs = player.duration.coerceAtLeast(0L)
                    seekable = durationMs > 0L && player.isCurrentMediaItemSeekable &&
                        !player.isCurrentMediaItemLive
                    // BUG11: a saved position inside the completed tail would
                    // jump straight to the end, so restart such videos instead.
                    if (resumedFromHistory &&
                        !PlaybackHistory.shouldResume(
                            player.currentPosition,
                            durationMs,
                        )
                    ) {
                        resumedFromHistory = false
                        // Keep the completed marker; only the start position moves.
                        runCatching { player.seekToDefaultPosition() }
                        positionMs = 0L
                    }
                    playbackError = null
                } else if (state == Player.STATE_ENDED) {
                    seekable = false
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val choices = mutableListOf<AudioChoice>()
                tracks.groups.forEach { group ->
                    if (group.type == C.TRACK_TYPE_AUDIO && group.length > 0) {
                        val format = group.getTrackFormat(0)
                        choices += AudioChoice(
                            trackLabel(format, "Audio ${choices.size + 1}"),
                            group.mediaTrackGroup,
                        )
                    }
                }
                audioTracks = choices
                audioFormat = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.length > 0 }
                    ?.getTrackFormat(0)

                val texts = mutableListOf<AudioChoice>()
                tracks.groups.forEach { group ->
                    if (group.type == C.TRACK_TYPE_TEXT && group.length > 0) {
                        val format = group.getTrackFormat(0)
                        texts += AudioChoice(
                            trackLabel(format, "Subtitle ${texts.size + 1}"),
                            group.mediaTrackGroup,
                        )
                    }
                }
                textTracks = texts

                videoFormat = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_VIDEO && it.length > 0 }
                    ?.getTrackFormat(0)

                val selectedText = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_TEXT && it.isSelected && it.length > 0 }
                if (selectedText != null) {
                    subtitleEnabled = true
                    selectedSubtitleLabel = trackLabel(selectedText.getTrackFormat(0), "Subtitle")
                } else if (texts.isNotEmpty()) {
                    selectedSubtitleLabel = null
                }

                val selectedAudio = tracks.groups
                    .firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected && it.length > 0 }
                if (selectedAudio != null) {
                    selectedAudioLabel = trackLabel(selectedAudio.getTrackFormat(0), "Audio")
                }

                // Audit item 2: a re-prepare parks its snapshot here and the track
                // ids are applied only now, when the new timeline has tracks.
                // Applying them right after prepare() silently did nothing.
                pendingRestore?.let { restore ->
                    // Only the media that parked it may consume it: a late
                    // onTracksChanged from an older timeline must not rewrite the
                    // selection of the video we are watching now.
                    if (player.currentMediaItem?.mediaId != pendingRestoreMediaId) {
                        pendingRestore = null
                        pendingRestoreMediaId = null
                        return@let
                    }
                    pendingRestore = null
                    pendingRestoreMediaId = null
                    restoreTrack(C.TRACK_TYPE_AUDIO, restore.audioTrackId)
                    when {
                        // A real track id wins: it is evidence subtitles were on.
                        restore.textTrackId != null ->
                            restoreTrack(C.TRACK_TYPE_TEXT, restore.textTrackId)
                        // Explicit OFF stays off; it must not become auto-selected.
                        restore.subtitlesDisabled -> restoreTrack(C.TRACK_TYPE_TEXT, null)
                        // Neither id nor OFF: leave the player's own selection alone.
                        else -> Unit
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            savePosition()
            player.setPlaybackSpeed(1f)
            PlaybackOwnership.onScreenExit()
            thumbnailExtractor.release()
            if (!useBackgroundEngine) {
                equalizer.release()
                backend.release()
            }
            val window = activity?.window
            if (window != null) {
                val attrs = window.attributes
                attrs.screenBrightness = initialBrightness
                window.attributes = attrs
            }
            // The library is a portrait screen: restore that lock when leaving
            // the player. The player itself uses the orientation control above.
            @Suppress("SourceLockedOrientationActivity")
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }

    // P1-056: headphones unplugged is an audio interruption, not a reason to
    // keep playing out of the phone speaker.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    player.pause()
                    interactionTick++
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
        }.isSuccess
        onDispose {
            if (registered) runCatching { context.unregisterReceiver(receiver) }
        }
    }

    DisposableEffect(uriKey) {
        onDispose { savePosition(uriKey) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            if (player.isPlaying) {
                val now = player.currentPosition
                positionMs = now
                durationMs = player.duration.coerceAtLeast(0L)
                bufferedMs = player.bufferedPosition
                // Audit item 5: the A-B loop runs off the same position updates the
                // rest of the UI uses. onPosition returns a target at most once per
                // boundary, so the seek cannot be issued repeatedly.
                abRepeat.onPosition(now)?.let { target ->
                    runCatching { player.seekTo(target) }
                }
            }
            volumeMuted = runCatching {
                audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
            }.getOrDefault(false)
            delay(500)
        }
    }

    // BUG09: periodic resume checkpoints so a crash or process kill loses at
    // most a few seconds. Cancelled with the composition, and the dispose /
    // lifecycle paths still save deterministically.
    LaunchedEffect(uriKey) {
        while (true) {
            delay(5_000L)
            if (player.isPlaying) savePosition(uriKey)
        }
    }

    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    val repeatingQueue = repeatMode == Player.REPEAT_MODE_ALL && onRepeatAdvance != null
    LaunchedEffect(repeatMode, repeatingQueue) {
        player.repeatMode = if (repeatingQueue) Player.REPEAT_MODE_OFF else repeatMode
    }
    LaunchedEffect(sleepMinutes) {
        val minutes = sleepMinutes
        if (minutes <= 0) {
            sleepRemainingSec = 0L
            return@LaunchedEffect
        }
        // P1-067: a live countdown, not a static label.
        val deadline = System.currentTimeMillis() + minutes * 60_000L
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            sleepRemainingSec = ((remaining + 999L) / 1000L).coerceAtLeast(0L)
            if (remaining <= 0L) {
                sleepRemainingSec = 0L
                sleepMinutes = 0
                player.pause()
                interactionTick++
                captureUri = null
                captureMessage = "Sleep timer ended playback"
                break
            }
            delay(1_000L)
        }
    }

    // P1-045: the unlock affordance never lingers over the video.
    LaunchedEffect(locked, controlsVisible) {
        if (locked && controlsVisible) {
            delay(4_000L)
            if (locked) controlsVisible = false
        }
    }

    LaunchedEffect(pressState) {
        if (pressState == 1) {
            delay(450)
            if (pressState == 1) {
                longPressActive = true
                player.setPlaybackSpeed(2f)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    LaunchedEffect(
        controlsVisible,
        isPlaying,
        dragging,
        gestureActive,
        locked,
        longPressActive,
        showAudioDialog,
        showSubtitleDialog,
        settingsOpen,
        moreMenuOpen,
        transportMenuOpen,
        interactionTick,
        inPip,
    ) {
        val panelOpen = showAudioDialog || showSubtitleDialog || settingsOpen ||
            moreMenuOpen || transportMenuOpen
        if (shouldAutoHide(
                playing = isPlaying,
                controlsVisible = controlsVisible,
                gestureActive = gestureActive || dragging,
                longPress = longPressActive,
                panelOpen = panelOpen,
                locked = locked,
                inPip = inPip,
            )
        ) {
            delay(2800)
            controlsVisible = false
        }
    }

    LaunchedEffect(indicator) {
        if (indicator != null) {
            delay(750)
            indicator = null
        }
    }

    DisposableEffect(Unit) {
        // V06: this block used to force SCREEN_ORIENTATION_SENSOR_LANDSCAPE unconditionally, while
        // `LaunchedEffect(orientationMode, …)` above writes the orientation the user actually
        // chose. Two writers with different values meant Portrait could be silently overridden to
        // landscape, and the window stayed landscape after leaving the player. Orientation now has
        // exactly one owner (the mode-driven effect), and this block only keeps the screen awake
        // and the bars hidden.
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val window = activity?.window
        if (window != null) WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null) WindowCompat.setDecorFitsSystemWindows(window, true)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds(),
            contentAlignment = Alignment.Center,
        ) {
            val originalSize = aspectMode == AspectMode.ORIGINAL &&
                videoWidth > 0 && videoHeight > 0
            AndroidView(
                factory = { ctx ->
                    // Inflated from XML so the surface_type=texture_view attribute applies.
                    // TextureView lets PixelCopy capture the video frame together with the UI.
                    val parent = FrameLayout(ctx)
                    val view = (LayoutInflater.from(ctx)
                        .inflate(R.layout.view_player, parent, false) as PlayerView).apply {
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        // P1-011: subtitles sit above the transport deck instead
                        // of behind it while the controls are visible.
                        subtitleView?.let { subtitles ->
                            SubtitleStyling.apply(subtitles, subtitleStyleStore.load())
                        }
                    }
                    playerViewHolder[0] = view
                    view
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    if (view.resizeMode != effectiveResizeMode) {
                        view.resizeMode = effectiveResizeMode
                    }
                },
                modifier = Modifier
                    .then(
                        if (originalSize) {
                            Modifier.requiredSize(
                                (videoWidth / density).dp,
                                (videoHeight / density).dp,
                            )
                        } else {
                            Modifier.fillMaxSize()
                        }
                    )
                    .graphicsLayer(
                        scaleX = zoom,
                        scaleY = zoom,
                        translationX = panX,
                        translationY = panY,
                    ),
            )
        }

        if (controlsVisible && !locked && !inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x24040A14))
            )
        }

        // Gesture surface sits below the controls, so buttons/sliders never fight
        // the gestures, and it is disabled whenever a panel owns the screen (P1-027).
        val gesturesEnabled = !locked && !inPip && !settingsOpen &&
            !showSubtitleDialog && !showAudioDialog && !moreMenuOpen &&
            playbackError == null
        if (gesturesEnabled) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        val touchSlop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startPos = down.position
                            gestureActive = true
                            try {
                                var total = Offset.Zero
                                var mode = 0
                                var seekBase = 0L
                                var brightnessBase = 0f
                                var volumeBase = 0f
                                var finished = false
                                pressState = 1

                                while (!finished) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        finished = true
                                        break
                                    }

                                    if (pressed.size >= 2) {
                                        if (mode == 0) mode = 4
                                        pressState = 2
                                        gestureActive = true
                                        if (mode == 4) {
                                            // Routed through the pure, unit-tested math so a
                                            // zero-sized surface (NaN/infinite zoom or pan)
                                            // can never reach the transform.
                                            zoom = PlayerMath.zoom(zoom, event.calculateZoom())
                                            val pan = event.calculatePan()
                                            if (zoom > 1.02f) {
                                                panX = PlayerMath.clampPan(
                                                    panX + pan.x,
                                                    size.width.toFloat(),
                                                    zoom,
                                                )
                                                panY = PlayerMath.clampPan(
                                                    panY + pan.y,
                                                    size.height.toFloat(),
                                                    zoom,
                                                )
                                            } else {
                                                zoom = 1f
                                                panX = 0f
                                                panY = 0f
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                        continue
                                    }

                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: pressed.first()
                                    total += change.position - change.previousPosition

                                    if (mode == 0 &&
                                        (abs(total.x) > touchSlop || abs(total.y) > touchSlop)
                                    ) {
                                        mode = when (
                                            GesturePolicy.classify(
                                                dx = total.x,
                                                dy = total.y,
                                                startX = startPos.x,
                                                width = size.width.toFloat(),
                                            )
                                        ) {
                                            GestureMode.SEEK -> 1
                                            GestureMode.BRIGHTNESS -> 2
                                            GestureMode.VOLUME -> 3
                                            else -> 6
                                        }
                                        pressState = 2
                                        when (mode) {
                                            1 -> {
                                                seekBase = player.currentPosition
                                                dragging = true
                                                controlsVisible = true
                                            }
                                            2 -> {
                                                brightnessBase = currentBrightness()
                                                appliedBrightness[0] = LevelGate.NOT_APPLIED
                                                updateLevelHud(isVolume = false, fraction = brightnessBase)
                                            }
                                            3 -> {
                                                volumeBase = currentVolumeFraction()
                                                appliedVolumeIndex[0] = -1
                                                updateLevelHud(isVolume = true, fraction = volumeBase)
                                            }
                                        }
                                    }

                                    when (mode) {
                                        1 -> {
                                            val duration = player.duration
                                            if (duration > 0 && player.isCurrentMediaItemSeekable) {
                                                // P1-016/P1-017: bounded and duration-independent.
                                                val target = PlayerMath.horizontalSeekTarget(
                                                    basePositionMs = seekBase,
                                                    durationMs = duration,
                                                    dragFraction = total.x / size.width.toFloat(),
                                                )
                                                seekPreview = target
                                                seekDelta = target - seekBase
                                                positionMs = target
                                            }
                                        }
                                        2 -> {
                                            val next = PlayerMath.brightness(
                                                brightnessBase,
                                                total.y / size.height,
                                            )
                                            // System call gated to real changes; HUD gated to 1 %.
                                            applyBrightness(next)
                                            updateLevelHud(isVolume = false, fraction = next)
                                        }
                                        3 -> {
                                            val next = PlayerMath.volume(
                                                volumeBase,
                                                total.y / size.height,
                                            )
                                            applyVolume(next)
                                            updateLevelHud(isVolume = true, fraction = next)
                                        }
                                        6 -> Unit
                                    }

                                    if (mode != 0) change.consume()
                                }

                                if (mode == 1 && player.duration > 0 &&
                                    player.isCurrentMediaItemSeekable
                                ) {
                                    runCatching { player.seekTo(seekPreview) }
                                }
                                val wasLong = longPressActive
                                if (wasLong) {
                                    longPressActive = false
                                    player.setPlaybackSpeed(speed)
                                }
                                pressState = 0
                                dragging = false
                                levelHud.value = null
                                // A new gesture re-arms the system-call gates.
                                appliedBrightness[0] = LevelGate.NOT_APPLIED
                                appliedVolumeIndex[0] = -1

                                // BUG03: a release after a long press is not a tap.
                                // BUG04: both taps must be close together and in the
                                // same zone before a double-tap seek is considered.
                                if (GesturePolicy.isTapCandidate(mode, wasLong)) {
                                    val now = System.currentTimeMillis()
                                    val zone = GesturePolicy.doubleTapZone(
                                        firstX = lastTapX,
                                        firstY = lastTapY,
                                        firstAtMs = lastTapTime,
                                        secondX = startPos.x,
                                        secondY = startPos.y,
                                        secondAtMs = now,
                                        width = size.width.toFloat(),
                                        doubleTapSlop = 48.dp.toPx(),
                                        windowMs = viewConfiguration.doubleTapTimeoutMillis,
                                    )
                                    if (zone != null) {
                                        lastTapTime = 0
                                        lastTapX = 0f
                                        lastTapY = 0f
                                        when (zone) {
                                            TapZone.LEFT -> {
                                                if (now - lastGestureSeekAt > 220) {
                                                    lastGestureSeekAt = now
                                                    seekBy(-10_000)
                                                }
                                            }
                                            TapZone.RIGHT -> {
                                                if (now - lastGestureSeekAt > 220) {
                                                    lastGestureSeekAt = now
                                                    seekBy(10_000)
                                                }
                                            }
                                            TapZone.CENTRE -> togglePlayPause()
                                        }
                                    } else {
                                        lastTapTime = now
                                        lastTapX = startPos.x
                                        lastTapY = startPos.y
                                        scope.launch {
                                            delay(280)
                                            if (lastTapTime == now) {
                                                controlsVisible = !controlsVisible
                                                lastTapTime = 0
                                                lastTapX = 0f
                                                lastTapY = 0f
                                            }
                                        }
                                    }
                                }
                            } finally {
                                pressState = 0
                                gestureActive = false
                                dragging = false
                                levelHud.value = null
                                appliedBrightness[0] = LevelGate.NOT_APPLIED
                                appliedVolumeIndex[0] = -1
                                if (longPressActive) {
                                    longPressActive = false
                                    runCatching { player.setPlaybackSpeed(speed) }
                                }
                            }
                        }
                    }
            )
        }

        // Small, honest status chip. Local files only show it if decoder start is
        // genuinely slow; network streams show connecting/buffering states.
        val statusText = playbackStatusText(
            isNetwork = isNetworkStream,
            playbackStarted = playbackStarted,
            showInitHint = showInitHint,
            buffering = buffering,
            hasError = playbackError != null,
        )
        if (statusText != null && !inPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 86.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xD90B1626))
                    .border(1.dp, GlassBorder, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    color = Accent,
                    strokeWidth = 1.8.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(statusText, color = TextPrimary, fontSize = 11.sp)
            }
        }

        // BUG13: insecure links are flagged inside the player too, so streams
        // opened from an external intent get the same warning as pasted ones.
        if (insecureLink && !insecureDismissed && !inPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 126.dp, start = 12.dp, end = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xE60B1626))
                    .border(1.dp, Color(0x66FFB020), RoundedCornerShape(14.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Icon(
                    Icons.Filled.WarningAmber,
                    contentDescription = "Insecure connection",
                    tint = Color(0xFFFFC94D),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Insecure HTTP stream — not encrypted",
                    color = Color(0xFFFFD98A),
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(onClick = { insecureDismissed = true }) {
                    Text("Dismiss", color = Accent, fontSize = 11.sp)
                }
            }
        }

        // Brief aspect-mode confirmation.
        val aspectText = aspectHud
        if (aspectText != null && !inPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(start = 16.dp, top = 86.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xD90B1626))
                    .border(1.dp, GlassBorder, RoundedCornerShape(50))
                    .padding(horizontal = 13.dp, vertical = 8.dp),
            ) {
                Icon(
                    Icons.Filled.AspectRatio,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text("Aspect · $aspectText", color = TextPrimary, fontSize = 11.sp)
            }
        }

        // TOP (P2, MX-familiar): back · filename · decoder chip · audio ·
        // subtitles · more. Settings moved into the More menu, so the row stays
        // readable at 320dp.
        AnimatedVisibility(
            visible = controlsVisible && !locked && !inPip,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(130)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xCC0A1424), Color(0x660A1424), Color.Transparent)
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    description = "Back",
                    size = controlSize,
                    onClick = onBack,
                )
                Spacer(Modifier.width(6.dp))
                // Branding is kept, but only when the title still has room.
                if (!compact) {
                    SKLogo(size = 28.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        displayTitle,
                        color = TextPrimary,
                        fontSize = if (compact) 13.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        videoMetaLine(videoWidth, videoHeight, fileSizeBytes, durationMs, speed, isNetworkStream),
                        color = TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // Decoder / codec indicator (spec: "where supported").
                val codec = codecShortName(videoFormat?.sampleMimeType)
                if (codec != null && !compact) {
                    Spacer(Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x33FFFFFF))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            codec,
                            color = Accent,
                            style = TextStyle(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                            ),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerIconButton(
                        icon = Icons.Filled.GraphicEq,
                        description = if (audioTracks.size > 1) {
                            "Audio tracks (${audioTracks.size})"
                        } else {
                            "Audio track"
                        },
                        size = controlSize,
                        enabled = audioTracks.isNotEmpty(),
                    ) { showAudioDialog = true }
                    PlayerIconButton(
                        icon = Icons.Filled.Subtitles,
                        description = "Subtitles",
                        size = controlSize,
                        active = subtitleEnabled,
                    ) {
                        if (textTracks.isNotEmpty() || subtitleUri != null) {
                            showSubtitleDialog = true
                        } else {
                            subtitlePicker.launch(
                                arrayOf("text/*", "application/x-subrip", "*/*")
                            )
                        }
                    }
                    PlayerMoreMenu(
                        expanded = moreMenuOpen,
                        onExpandedChange = { moreMenuOpen = it },
                        aspectLabel = aspectMode.label,
                        orientationLabel = orientationMode.label,
                        fullscreen = immersive,
                        repeatMode = repeatMode,
                        onCycleRepeat = {
                            repeatMode = when (repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                                else -> Player.REPEAT_MODE_OFF
                            }
                        },
                        sleepMinutes = sleepMinutes,
                        sleepRemainingSec = sleepRemainingSec,
                        onCycleSleep = {
                            sleepMinutes = when (sleepMinutes) {
                                0 -> 15
                                15 -> 30
                                30 -> 60
                                else -> 0
                            }
                        },
                        onAspect = { cycleAspect() },
                        onOrientation = { cycleOrientation() },
                        onFullscreen = { toggleFullscreen() },
                        onScreenshot = { takeScreenshot() },
                        onOpenSettings = { settingsOpen = true },
                        muted = volumeMuted,
                        onToggleMute = { toggleMute() },
                        locked = locked,
                        onLock = {
                            locked = true
                            controlsVisible = false
                            moreMenuOpen = false
                        },
                        inPip = inPip,
                        onPip = { enterPip() },
                        size = controlSize,
                    )
                }
            }
        }

        // LEFT RAIL (P2): screen lock / unlock.
        if (chrome.leftRail.isNotEmpty() && controlsVisible && !locked && !inPip && !gestureActive) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(130)),
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 10.dp),
                ) {
                    PlayerIconButton(
                        icon = Icons.Filled.Lock,
                        description = "Lock controls",
                        size = controlSize,
                        onClick = {
                            locked = true
                            controlsVisible = false
                        },
                    )
                }
            }
        }

        // RIGHT RAIL (P2): aspect ratio and display controls.
        if (chrome.rightRail.isNotEmpty() && controlsVisible && !locked && !inPip && !gestureActive) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(130)),
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(end = 10.dp),
                ) {
                    chrome.rightRail.forEach { rail ->
                        when (rail) {
                            RailSlot.ASPECT -> AspectCycleButton(
                                size = controlSize,
                                mode = aspectMode,
                                onClick = { cycleAspect() },
                            )

                            RailSlot.ORIENTATION -> PlayerIconButton(
                                icon = Icons.Filled.ScreenRotation,
                                description = "Orientation · ${orientationMode.label}",
                                size = controlSize,
                                onClick = { cycleOrientation() },
                            )

                            RailSlot.FULLSCREEN -> PlayerIconButton(
                                icon = if (immersive) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                description = if (immersive) "Exit full screen" else "Full screen",
                                size = controlSize,
                                onClick = { toggleFullscreen() },
                            )

                            RailSlot.LOCK -> Unit
                        }
                    }
                }
            }
        }

        // Large centre play affordance. BUG01: it is only shown while the
        // transport deck is hidden, so the two Play/Pause controls never
        // coexist.
        AnimatedVisibility(
            visible = showsCentrePlay(
                controlsVisible = controlsVisible,
                playing = isPlaying,
                locked = locked,
                inPip = inPip,
                prepared = prepared,
                gestureActive = gestureActive,
                hasError = playbackError != null,
            ),
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(130)),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = -centerLift),
        ) {
            val scale by animateFloatAsState(
                targetValue = if (showPause) 0.94f else 1f,
                animationSpec = tween(180),
                label = "centerPlayScale",
            )
            Box(
                Modifier
                    .size(centerPlaySize)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xD90B1626), Color(0xF20B1626))
                        )
                    )
                    .border(
                        1.5.dp,
                        Brush.linearGradient(
                            listOf(Accent.copy(alpha = 0.85f), AccentDeep.copy(alpha = 0.45f))
                        ),
                        CircleShape,
                    )
                    .clickable(role = Role.Button) { togglePlayPause() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(centerPlaySize - 14.dp)
                        .clip(CircleShape)
                        .background(Color(0x14FFFFFF)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (showPause) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = TextPrimary,
                        modifier = Modifier.size(centerPlaySize * 0.5f),
                    )
                }
            }
        }

        // Bottom deck: timeline + transport (PiP and aspect on the right).
        AnimatedVisibility(
            visible = controlsVisible && !locked && !inPip,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(130)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x99091321), Color(0xE6091321))
                        )
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(
                        start = sidePad,
                        end = sidePad,
                        top = 28.dp,
                        bottom = 16.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val shownMs = if (dragging) seekPreview else positionMs
                Row(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        formatTimeLabel(timeLabelMode, shownMs, durationMs),
                        color = TextPrimary,
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        // A 48dp-tall hit area around a small label. The label is a control, so
                        // it also says what it is and what activating it does (release candidate).
                        modifier = Modifier
                            .width(64.dp)
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = timeLabelDescription(
                                    timeLabelMode,
                                    shownMs,
                                    durationMs,
                                )
                            }
                            .clickable(role = Role.Button) {
                                timeLabelMode =
                                    if (timeLabelMode == TimeLabelMode.ELAPSED) {
                                        TimeLabelMode.REMAINING
                                    } else {
                                        TimeLabelMode.ELAPSED
                                    }
                            }
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                    PlayerSeekBar(
                        progress = if (durationMs > 0) {
                            (shownMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        } else 0f,
                        buffered = if (durationMs > 0) {
                            (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        } else 0f,
                        enabled = seekable && durationMs > 0,
                        dragging = dragging,
                        onSeekStart = { dragging = true },
                        onSeekFraction = { fraction ->
                            val target = (fraction * durationMs).toLong()
                            seekPreview = target
                            seekDelta = target - positionMs
                        },
                        onSeekEnd = {
                            if (seekable && durationMs > 0) {
                                player.seekTo(seekPreview)
                                positionMs = seekPreview
                            }
                            dragging = false
                        },
                        onSeekCancel = {
                            // P1-031: an interrupted drag never commits a position.
                            dragging = false
                            seekPreview = positionMs
                            seekDelta = 0L
                        },
                        // BUG07: assistive technologies can set the position and
                        // step through the timeline, not only read it.
                        onAccessibilitySeek = { fraction ->
                            if (seekable && durationMs > 0L) {
                                val target = (fraction.coerceIn(0f, 1f) * durationMs).toLong()
                                player.seekTo(target)
                                positionMs = target
                            }
                        },
                        onAccessibilityStep = { deltaMs -> seekBy(deltaMs) },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                    Text(
                        // P3-042: a live stream has no duration to show.
                        if (!seekable && durationMs <= 0L && isNetworkStream) {
                            "LIVE"
                        } else {
                            formatDuration(durationMs)
                        },
                        color = if (!seekable && durationMs <= 0L && isNetworkStream) {
                            Accent
                        } else {
                            TextPrimary
                        },
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(64.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                // R09: size the deck from the width this row actually gets, so
                // split-screen and small windows cannot clip the controls.
                BoxWithConstraints(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                ) {
                val availableDp = maxWidth.value.toInt().coerceAtLeast(1)
                val deck = TransportLayout.plan(
                    availableWidthDp = availableDp,
                    hasPrev = hasPrev && onPlayPrev != null,
                    hasNext = hasNext && onPlayNext != null,
                )
                Row(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        deck.gapDp.dp,
                        Alignment.CenterHorizontally,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    deck.slots.forEach { slot ->
                        when (slot) {
                            TransportSlot.PREV -> PlayerIconButton(
                                icon = Icons.Filled.SkipPrevious,
                                description = "Previous video",
                                size = deck.targetDp.dp,
                                // Always laid out (familiar position); only its
                                // availability changes.
                                enabled = hasPrev && onPlayPrev != null,
                                onClick = {
                                    savePosition()
                                    interactionTick++
                                    onPlayPrev?.invoke()
                                },
                            )

                            TransportSlot.REWIND -> PlayerIconButton(
                                icon = Icons.Filled.Replay10,
                                description = "Rewind 10 seconds",
                                size = deck.targetDp.dp,
                                iconSize = deck.targetDp.dp * 0.5f,
                                // BUG17: unsupported seeking is disabled, not ignored.
                                enabled = seekable,
                                onClick = { seekBy(-10_000) },
                            )

                            TransportSlot.PLAY -> TransportPlayButton(
                                size = deck.playSizeDp.dp,
                                playing = showPause,
                                onClick = { togglePlayPause() },
                            )

                            TransportSlot.FORWARD -> PlayerIconButton(
                                icon = Icons.Filled.Forward10,
                                description = "Forward 10 seconds",
                                size = deck.targetDp.dp,
                                iconSize = deck.targetDp.dp * 0.5f,
                                enabled = seekable,
                                onClick = { seekBy(10_000) },
                            )

                            TransportSlot.NEXT -> PlayerIconButton(
                                icon = Icons.Filled.SkipNext,
                                description = "Next video",
                                size = deck.targetDp.dp,
                                enabled = hasNext && onPlayNext != null,
                                onClick = {
                                    savePosition()
                                    interactionTick++
                                    onPlayNext?.invoke()
                                },
                            )

                            TransportSlot.MORE -> TransportMoreMenu(
                                size = deck.targetDp.dp,
                                expanded = transportMenuOpen,
                                onExpandedChange = { transportMenuOpen = it },
                                hasPrev = hasPrev && onPlayPrev != null,
                                hasNext = hasNext && onPlayNext != null,
                                aspectLabel = aspectMode.label,
                                onPrev = {
                                    savePosition()
                                    interactionTick++
                                    when (
                                        PlaybackNavigation.decide(
                                            queueSize = queueManager.state.items.size,
                                            engineSize = player.mediaItemCount,
                                            hasCallback = onPlayPrev != null,
                                        )
                                    ) {
                                        PlaybackNavigation.Target.QUEUE -> queueManager.previous()
                                        PlaybackNavigation.Target.LIBRARY -> onPlayPrev?.invoke()
                                        PlaybackNavigation.Target.NONE -> Unit
                                    }
                                },
                                onNext = {
                                    savePosition()
                                    interactionTick++
                                    when (
                                        PlaybackNavigation.decide(
                                            queueSize = queueManager.state.items.size,
                                            engineSize = player.mediaItemCount,
                                            hasCallback = onPlayNext != null,
                                        )
                                    ) {
                                        PlaybackNavigation.Target.QUEUE -> queueManager.next()
                                        PlaybackNavigation.Target.LIBRARY -> onPlayNext?.invoke()
                                        PlaybackNavigation.Target.NONE -> Unit
                                    }
                                },
                                onPip = { enterPip() },
                                onAspect = { cycleAspect() },
                                queueLabel = "${queueManager.state.items.size}",
                                onQueue = { queueSheetOpen = true },
                                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp",
                                onSubtitleStyle = { subtitleStyleSheetOpen = true },
                                audioSyncLabel = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs).label(),
                                onAudioSync = { audioSyncSheetOpen = true },
                                subtitleSyncLabel = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs).label(),
                                onSubtitleSync = { subtitleSyncSheetOpen = true },
                                equalizerLabel = equalizer.state().presetName,
                                onEqualizer = { equalizerSheetOpen = true },
                                abLabel = abLabel,
                                abEnabled = abEnabled,
                                onAbRepeat = { cycleAbRepeat() },
                            )
                        }
                    }
                }
                }
            }
        }

        // Playback error (local decoder or network connection).
        val errorText = playbackError
        if (errorText != null && !inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xCC040A14))
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(24.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Panel)
                        .border(1.dp, GlassBorder, RoundedCornerShape(24.dp))
                        .padding(horizontal = 26.dp, vertical = 24.dp),
                ) {
                    SKLogo(size = 48.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (isNetworkStream) "Stream unavailable" else "Cannot play this video",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (isNetworkStream) {
                            "Couldn't connect to this stream. Check the link, the server and your internet connection."
                        } else {
                            errorText
                        },
                        color = TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = if (isNetworkStream) 6.dp else 14.dp),
                    )
                    if (isNetworkStream) {
                        Text(
                            errorText,
                            color = TextSecondary.copy(alpha = 0.65f),
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 14.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                playbackError = null
                                prepared = false
                                showInitHint = false
                                val retryPosition = runCatching {
                                    player.currentPosition
                                }.getOrDefault(0L)
                                replaceMedia(uri, subtitleUri, retryPosition)
                            }
                        ) { Text("Retry", color = Accent) }
                        TextButton(onClick = onBack) {
                            Text("Close", color = TextPrimary)
                        }
                    }
                }
            }
        }

        // Long-press 2x badge.
        if (longPressActive && !inPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 84.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xCC0B1626))
                    .border(1.dp, GlassBorder, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    Icons.Filled.FastForward,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text("2× speed", color = TextPrimary, fontSize = 13.sp)
            }
        }

        // Modern track pickers: bottom sheets with 48dp rows, a leading icon and
        // a check on the active track (P2: "modern audio and subtitle menus").
        if (showSubtitleDialog && !inPip) {
            TrackPickerSheet(
                title = "Subtitles",
                subtitle = selectedSubtitleLabel ?: if (subtitleEnabled) "On" else "Off",
                options = buildList {
                    add(TrackOption("Off", !subtitleEnabled, Icons.Filled.Block))
                    textTracks.forEach { choice ->
                        add(
                            TrackOption(
                                choice.label,
                                subtitleEnabled && selectedSubtitleLabel == choice.label,
                                Icons.Filled.Subtitles,
                            )
                        )
                    }
                },
                onPick = { index ->
                    if (index == 0) {
                        selectText(null, null)
                    } else {
                        val choice = textTracks[index - 1]
                        selectText(choice.group, choice.label)
                    }
                    showSubtitleDialog = false
                },
                footerLabel = "Load subtitle file…",
                onFooter = {
                    showSubtitleDialog = false
                    subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                },
                onDismiss = { showSubtitleDialog = false },
            )
        }

        if (showAudioDialog && !inPip) {
            TrackPickerSheet(
                title = "Audio track",
                subtitle = selectedAudioLabel ?: "Auto",
                options = buildList {
                    add(TrackOption("Auto", selectedAudioLabel == null, Icons.Filled.Autorenew))
                    audioTracks.forEach { choice ->
                        add(
                            TrackOption(
                                choice.label,
                                selectedAudioLabel == choice.label,
                                Icons.Filled.GraphicEq,
                            )
                        )
                    }
                },
                onPick = { index ->
                    if (index == 0) {
                        selectAudio(null, null)
                    } else {
                        val choice = audioTracks[index - 1]
                        selectAudio(choice.group, choice.label)
                    }
                    showAudioDialog = false
                },
                onDismiss = { showAudioDialog = false },
            )
        }

        // Seek preview frame: the LaunchedEffect is keyed by the frame position and
        // duration, so a fast drag cancels the previous extraction instead of
        // queueing it. Nothing is extracted for live or unknown timelines.
        LaunchedEffect(dragging, seekPreview, durationMs, uriKey) {
            if (!dragging || inPip) {
                previewFrame = null
                return@LaunchedEffect
            }
            previewFrame = thumbnailExtractor.cached(
                mediaId = uriKey,
                positionMs = seekPreview,
                durationMs = durationMs,
            ) ?: thumbnailExtractor.thumbnail(
                mediaId = uriKey,
                source = uriKey,
                positionMs = seekPreview,
                durationMs = durationMs,
            )
        }

        // Seeking preview.
        if (dragging && !inPip) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xD90B1626))
                    .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                previewFrame?.let { frame ->
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .width(160.dp)
                            .heightIn(max = 96.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                Text(
                    formatDuration(seekPreview),
                    color = TextPrimary,
                    style = TextStyle(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    "${if (seekDelta >= 0) "+" else "-"}${formatDuration(abs(seekDelta))}   •   ${formatDuration(durationMs)}",
                    color = Accent,
                    fontSize = 12.sp,
                )
            }
        }

        // Double-tap seek feedback.
        val tapIndicator = indicator
        if (tapIndicator != null && !locked && !dragging && !inPip) {
            val rewinding = tapIndicator.startsWith("-")
            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(if (rewinding) Alignment.CenterStart else Alignment.CenterEnd)
                        .clip(CircleShape)
                        .background(Color(0xCC0B1626))
                        .border(1.dp, GlassBorder, CircleShape)
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                ) {
                    Icon(
                        if (rewinding) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(tapIndicator, color = TextPrimary, fontSize = 14.sp)
                }
            }
        }

        // Brightness / volume side indicator. The state is read *inside* the
        // child, so a gesture repaints only this overlay.
        if (!locked && !inPip) {
            LevelHudLayer(levelHud, onMute = { toggleMute() })
        }

        // Locked screen.
        if (locked && !inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { controlsVisible = true }
                    },
            ) {
                if (controlsVisible) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center),
                    ) {
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC0B1626))
                                .border(1.dp, Accent.copy(alpha = 0.5f), CircleShape),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clickable(role = Role.Button) {
                                        locked = false
                                        controlsVisible = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.LockOpen,
                                    contentDescription = "Unlock screen",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Tap to unlock", color = TextSecondary, fontSize = 12.sp)
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0x990B1626))
                            .border(1.dp, GlassBorder, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Locked", color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        val shotMessage = captureMessage
        if (shotMessage != null && !inPip) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 168.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xF20B1626))
                    .border(1.dp, GlassBorder, RoundedCornerShape(50))
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            ) {
                Icon(
                    if (captureUri != null) Icons.Filled.Check else Icons.Filled.PhotoCamera,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    shotMessage,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val saved = captureUri
                if (saved != null) {
                    TextButton(onClick = { ScreenshotStore.share(context, saved) }) {
                        Text("Share", color = Accent, fontSize = 12.sp)
                    }
                }
                TextButton(onClick = { captureMessage = null }) {
                    Text("Close", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }

        if (queueSheetOpen) {
        val queueState = queueManager.state
        SubtleSheet(title = "Queue", onClose = { queueSheetOpen = false }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill(if (queueState.shuffle) "Shuffle · on" else "Shuffle · off") {
                    queueManager.setShuffle(!queueState.shuffle)
                    queueRevision++
                }
                ActionPill(
                    when (queueState.repeat) {
                        1 -> "Repeat · all"
                        2 -> "Repeat · one"
                        else -> "Repeat · off"
                    },
                ) {
                    queueManager.setRepeat((queueState.repeat + 1) % 3)
                    queueRevision++
                }
            }
            Spacer(Modifier.height(10.dp))
            if (queueState.items.isEmpty()) {
                Text(
                    "Nothing queued yet. Opening a folder fills the queue.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            } else {
                queueState.items.take(40).forEachIndexed { index, item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${if (index == queueState.index) "▶ " else ""}${item.title}",
                            color = if (index == queueState.index) Accent else TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    queueManager.move(index, index - 1)
                                    queueRevision++
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = {
                                if (index < queueState.items.lastIndex) {
                                    queueManager.move(index, index + 1)
                                    queueRevision++
                                }
                            },
                            enabled = index < queueState.items.lastIndex,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", tint = TextSecondary)
                        }
                        IconButton(
                            onClick = {
                                queueManager.removeAt(index)
                                queueRevision++
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove from queue", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (subtitleStyleSheetOpen) {
        SubtleSheet(title = "Subtitle style", onClose = { subtitleStyleSheetOpen = false }) {
            Text(
                "Size · ${subtitleStyle.textSizeSp.toInt()} sp",
                color = TextSecondary,
                fontSize = 12.sp,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill("Smaller") { commitSubtitleStyle(SubtitleStyling.nextSize(subtitleStyle, false)) }
                ActionPill("Larger") { commitSubtitleStyle(SubtitleStyling.nextSize(subtitleStyle, true)) }
                ActionPill("Colour") { commitSubtitleStyle(SubtitleStyling.cyclingColor(subtitleStyle)) }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill(if (subtitleStyle.bold) "Bold · on" else "Bold · off") {
                    commitSubtitleStyle(subtitleStyle.copy(bold = !subtitleStyle.bold))
                }
                ActionPill(if (subtitleStyle.backgroundEnabled) "Box · on" else "Box · off") {
                    commitSubtitleStyle(
                        subtitleStyle.copy(backgroundEnabled = !subtitleStyle.backgroundEnabled),
                    )
                }
                ActionPill(if (subtitleStyle.useEmbeddedStyle) "File style · on" else "File style · off") {
                    commitSubtitleStyle(
                        subtitleStyle.copy(useEmbeddedStyle = !subtitleStyle.useEmbeddedStyle),
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                ActionPill("Lower") {
                    commitSubtitleStyle(subtitleStyle.copy(bottomFraction = subtitleStyle.bottomFraction - 0.04f))
                }
                ActionPill("Higher") {
                    commitSubtitleStyle(subtitleStyle.copy(bottomFraction = subtitleStyle.bottomFraction + 0.04f))
                }
                ActionPill("Reset") { commitSubtitleStyle(SubtitleStyle()) }
            }
            Text(
                "File style uses the styling authored in ASS/SSA subtitles; turning it off " +
                    "applies your choices to every file.",
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }

    if (audioSyncSheetOpen) {
        val current = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs)
        fun commit(offset: SyncOffset) {
            audioOffsetMs = offset.offsetMs
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit {
                putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.AUDIO), offset.offsetMs)
            }
            // R3-01: with the process-owned engine the processor reads a cached offset,
            // so it must be refreshed here or the change would only apply to the next
            // video.
            engineHolder?.refreshOffsets()
        }
        SubtleSheet(title = "Audio timing", onClose = { audioSyncSheetOpen = false }) {
            Text(
                current.label(),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                if (audioOffsetMs < 0L) {
                    "Delaying audio later is supported; pulling audio earlier is not."
                } else {
                    "Adds a short silence so the audio plays this much later than video."
                },
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill("− 0.1 s") { commit(current.nudged(-2)) }
                ActionPill("Reset") { commit(current.reset()) }
                ActionPill("+ 0.1 s") { commit(current.nudged(2)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionPill("− 0.05 s") { commit(current.nudged(-1)) }
                ActionPill("+ 0.05 s") { commit(current.nudged(1)) }
            }
        }
    }

    if (subtitleSyncSheetOpen) {
        val current = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs)
        fun commit(offset: SyncOffset) {
            subtitleOffsetMs = offset.offsetMs
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE).edit {
                putLong(SyncOffsetPolicy.key(uriKey, SyncTarget.SUBTITLE), offset.offsetMs)
            }
            // R3-01: the subtitle decoder reads the cached value on the renderer thread.
            engineHolder?.refreshOffsets()
        }
        SubtleSheet(title = "Subtitle timing", onClose = { subtitleSyncSheetOpen = false }) {
            Text(
                current.label(),
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                "Shifts every subtitle cue. Positive shows them later.",
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill("− 0.1 s") { commit(current.nudged(-2)) }
                ActionPill("Reset") { commit(current.reset()) }
                ActionPill("+ 0.1 s") { commit(current.nudged(2)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                ActionPill("− 0.05 s") { commit(current.nudged(-1)) }
                ActionPill("+ 0.05 s") { commit(current.nudged(1)) }
            }
        }
    }

    if (equalizerSheetOpen) {
        // The sheet reads `equalizerRevision` so a change made here (or by a new
        // audio session) is reflected without leaving the sheet.
        EqualizerSheet(
            equalizer = equalizer,
            revision = equalizerRevision,
            onChanged = { equalizerRevision++ },
            onClose = { equalizerSheetOpen = false },
        )
    }

    if (settingsOpen) {
            PlayerSettingsSheet(
                backgroundAudio = BackgroundPlayback.isEnabled(context),
                onBackgroundAudio = { enabled ->
                    BackgroundPlayback.setEnabled(context, enabled)
                    // R12-01: the manifest declares POST_NOTIFICATIONS but nothing ever asked
                    // for it, so on Android 13+ the media notification could be withheld while
                    // the service ran. Ask at the moment the user opts in, never at launch.
                    if (enabled) requestNotificationPermissionOnce(context)
                },
                speed = speed,
                onSpeed = { speed = it },
                subtitleEnabled = subtitleEnabled,
                subtitleLabel = selectedSubtitleLabel,
                onSubtitles = {
                    settingsOpen = false
                    if (textTracks.isNotEmpty() || subtitleUri != null) {
                        showSubtitleDialog = true
                    } else {
                        subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "*/*"))
                    }
                },
                audioLabel = selectedAudioLabel,
                hasMultipleAudio = audioTracks.size > 1,
                onAudio = {
                    settingsOpen = false
                    showAudioDialog = true
                },
                muted = volumeMuted,
                onToggleMute = { toggleMute() },
                onScreenshot = { takeScreenshot() },
                aspectMode = aspectMode,
                onAspect = { setAspect(it) },
                orientationMode = orientationMode,
                onOrientation = { setOrientation(it) },
                repeatMode = repeatMode,
                onRepeat = { repeatMode = it },
                // P3 reachability: these six rows used to live only in the transport's overflow
                // menu, which the deck creates only when it is too narrow for all five controls.
                // On a wide window the deck fits PREV/REWIND/PLAY/FORWARD/NEXT, so the overflow
                // slot - and with it Queue, Subtitle style, both timing offsets, Equalizer and
                // A-B repeat - simply did not exist, and a feature had no entry point at all. The
                // sheet is the home that every width has, and the overflow menu still works on
                // cramped decks, so nothing is lost either way.
                queueLabel = "${queueManager.state.items.size}",
                onQueue = {
                    settingsOpen = false
                    queueSheetOpen = true
                },
                subtitleStyleLabel = "${subtitleStyle.textSizeSp.toInt()} sp",
                onSubtitleStyle = {
                    settingsOpen = false
                    subtitleStyleSheetOpen = true
                },
                audioSyncLabel = SyncOffset.of(SyncTarget.AUDIO, audioOffsetMs).label(),
                onAudioSync = {
                    settingsOpen = false
                    audioSyncSheetOpen = true
                },
                subtitleSyncLabel = SyncOffset.of(SyncTarget.SUBTITLE, subtitleOffsetMs).label(),
                onSubtitleSync = {
                    settingsOpen = false
                    subtitleSyncSheetOpen = true
                },
                equalizerLabel = equalizer.state().presetName,
                onEqualizer = {
                    settingsOpen = false
                    equalizerSheetOpen = true
                },
                abLabel = abLabel,
                abEnabled = abEnabled,
                onAbRepeat = {
                    settingsOpen = false
                    cycleAbRepeat()
                },
                sleepMinutes = sleepMinutes,
                sleepRemainingSec = sleepRemainingSec,
                onSleep = { sleepMinutes = it },
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                fileSizeBytes = fileSizeBytes,
                durationMs = durationMs,
                videoFormat = videoFormat,
                audioFormat = audioFormat,
                decoderLabel = decoderLabel,
                zoomed = zoom > 1.01f || panX != 0f || panY != 0f,
                onResetZoom = {
                    zoom = 1f
                    panX = 0f
                    panY = 0f
                },
                onClose = { settingsOpen = false },
            )
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    if (uri.scheme == "file") return uri.path?.substringAfterLast('/')
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst() && cursor.columnCount > 0) cursor.getString(0) else null
        }
    }.getOrNull()
}

private fun queryFileSize(context: Context, uri: Uri): Long {
    if (uri.scheme == "file") {
        return runCatching { File(uri.path ?: return 0L).length() }.getOrDefault(0L)
    }
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
                cursor.getLong(index)
            } else {
                0L
            }
        } ?: 0L
    }.getOrDefault(0L)
}

private fun trackLabel(format: Format, fallback: String): String {
    val language = format.language
        ?.takeIf { it.isNotBlank() && it != "und" }
        ?.let { runCatching { Locale(it).displayLanguage }.getOrNull() }
    // Issue #5: a provider-supplied track label is untrusted text.
    val label = listOfNotNull(
        format.label?.takeIf { it.isNotBlank() }?.let { UriSafety.safeLabel(it, "") },
        language,
    ).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    return label.ifBlank { fallback }
}

private fun videoMetaLine(
    width: Int,
    height: Int,
    sizeBytes: Long,
    durationMs: Long,
    speed: Float,
    isNetwork: Boolean,
): String {
    val parts = buildList {
        if (width > 0 && height > 0) add("${width}×${height}")
        if (sizeBytes > 0) add(formatSize(sizeBytes))
        if (durationMs > 0) add(formatDuration(durationMs))
        if (speed != 1f) add("${trimSpeed(speed)}×")
    }
    return parts.joinToString("  ·  ").ifBlank {
        if (isNetwork) "Network stream" else "Offline playback"
    }
}

private fun trimSpeed(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()
private fun formatBitrate(bitsPerSecond: Int): String = when {
    bitsPerSecond <= 0 -> "—"
    bitsPerSecond >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bitsPerSecond / 1_000_000f)
    else -> String.format(Locale.US, "%d kbps", bitsPerSecond / 1000)
}

private fun codecLabel(format: Format?): String? {
    if (format == null) return null
    val mime = format.sampleMimeType?.substringAfterLast('/')?.uppercase(Locale.US)
    val value = listOfNotNull(
        mime,
        format.codecs?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    return value.ifBlank { null }
}

@Composable
private fun PlayerIconButton(
    icon: ImageVector,
    description: String,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .graphicsLayer(alpha = if (enabled) 1f else 0.4f)
            .clip(CircleShape)
            // Flat translucent fill: lighter on the video and cheaper to draw
            // than a per-button gradient.
            .background(if (active) AccentDeep else Color(0x400B1626))
            .semantics {
                // P2-030: expose active/disabled state, never colour alone.
                // Release candidate: `selected` is the standard semantics for a toggle, and it is
                // the only form an accessibility client (or the QA harness) can read back.
                this.selected = active
                if (active) stateDescription = "On"
                if (!enabled) disabled()
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) TextPrimary else TextPrimary.copy(alpha = 0.3f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun AspectCycleButton(
    size: Dp,
    mode: AspectMode,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0x400B1626))
            .clickable(
                role = Role.Button,
                onClickLabel = "Change aspect ratio",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (mode == AspectMode.FIT) TextPrimary else Accent
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.AspectRatio,
                contentDescription = "Aspect ratio: ${mode.label}. Tap to change.",
                tint = tint,
                modifier = Modifier.size(size * 0.46f),
            )
            Text(
                mode.shortLabel,
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 10.sp,
            )
        }
    }
}

/** Overflow for the compact transport deck (BUG02). */
@Composable
private fun TransportMoreMenu(
    size: Dp,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    hasPrev: Boolean,
    hasNext: Boolean,
    aspectLabel: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPip: () -> Unit,
    onAspect: () -> Unit,
    queueLabel: String,
    onQueue: () -> Unit,
    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,
    audioSyncLabel: String,
    onAudioSync: () -> Unit,
    subtitleSyncLabel: String,
    onSubtitleSync: () -> Unit,
    equalizerLabel: String,
    onEqualizer: () -> Unit,
    abLabel: String,
    abEnabled: Boolean,
    onAbRepeat: () -> Unit,
) {
    Box {
        PlayerIconButton(
            icon = Icons.Filled.MoreVert,
            description = "More playback controls",
            size = size,
            onClick = { onExpandedChange(true) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            if (hasPrev) {
                DropdownMenuItem(
                    text = { Text("Previous video") },
                    leadingIcon = { Icon(Icons.Filled.SkipPrevious, contentDescription = null) },
                    onClick = {
                        onExpandedChange(false)
                        onPrev()
                    },
                )
            }
            if (hasNext) {
                DropdownMenuItem(
                    text = { Text("Next video") },
                    leadingIcon = { Icon(Icons.Filled.SkipNext, contentDescription = null) },
                    onClick = {
                        onExpandedChange(false)
                        onNext()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Picture-in-picture") },
                leadingIcon = {
                    Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null)
                },
                onClick = {
                    onExpandedChange(false)
                    onPip()
                },
            )
            DropdownMenuItem(
                text = { Text("Aspect · $aspectLabel") },
                leadingIcon = { Icon(Icons.Filled.AspectRatio, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onAspect()
                },
            )
            DropdownMenuItem(
                text = { Text("Queue · $queueLabel items") },
                leadingIcon = { Icon(Icons.Filled.List, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onQueue()
                },
            )
            DropdownMenuItem(
                text = { Text("Subtitle style · $subtitleStyleLabel") },
                leadingIcon = { Icon(Icons.Filled.FormatSize, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onSubtitleStyle()
                },
            )
            DropdownMenuItem(
                text = { Text("Audio timing · $audioSyncLabel") },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onAudioSync()
                },
            )
            DropdownMenuItem(
                text = { Text("Subtitle timing · $subtitleSyncLabel") },
                leadingIcon = { Icon(Icons.Filled.Subtitles, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onSubtitleSync()
                },
            )
            DropdownMenuItem(
                text = { Text("Equalizer · $equalizerLabel") },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onEqualizer()
                },
            )
            // A-B repeat lives in the existing menu: no new control on the deck.
            DropdownMenuItem(
                text = {
                    Text(if (abEnabled) "A-B repeat · $abLabel" else "A-B repeat · not available")
                },
                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                enabled = abEnabled,
                onClick = {
                    onExpandedChange(false)
                    onAbRepeat()
                },
            )
        }
    }
}

@Composable
private fun TransportPlayButton(
    size: Dp,
    playing: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(AccentDeep)
            .semantics { stateDescription = if (playing) "Playing" else "Paused" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = "Play or pause",
            tint = Color.White,
            modifier = Modifier.size(size * 0.56f),
        )
    }
}

@Composable
private fun PlayerSeekBar(
    progress: Float,
    buffered: Float,
    enabled: Boolean,
    dragging: Boolean,
    onSeekStart: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    onSeekCancel: () -> Unit,
    onAccessibilitySeek: (Float) -> Unit,
    onAccessibilityStep: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeProgress = progress.coerceIn(0f, 1f)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            // P2-029 / BUG07: expose position, range and real actions.
            .semantics {
                contentDescription = "Playback position"
                progressBarRangeInfo = ProgressBarRangeInfo(safeProgress, 0f..1f)
                if (!enabled) disabled()
                if (enabled) {
                    setProgress { target ->
                        onAccessibilitySeek(target)
                        true
                    }
                    customActions = listOf(
                        CustomAccessibilityAction("Forward 10 seconds") {
                            onAccessibilityStep(10_000L)
                            true
                        },
                        CustomAccessibilityAction("Rewind 10 seconds") {
                            onAccessibilityStep(-10_000L)
                            true
                        },
                    )
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var started = false
                    var cancelled = false
                    try {
                        onSeekStart()
                        started = true
                        onSeekFraction((down.position.x / size.width).coerceIn(0f, 1f))
                        down.consume()
                        var pressed = true
                        while (pressed) {
                            val event = awaitPointerEvent()
                            pressed = false
                            for (change in event.changes) {
                                if (change.pressed) {
                                    pressed = true
                                    onSeekFraction(
                                        (change.position.x / size.width).coerceIn(0f, 1f)
                                    )
                                    change.consume()
                                }
                            }
                        }
                    } catch (cancelledGesture: CancellationException) {
                        cancelled = true
                        throw cancelledGesture
                    } finally {
                        if (started) {
                            if (cancelled) onSeekCancel() else onSeekEnd()
                        }
                    }
                }
            },
    ) {
        val cy = size.height / 2f
        val track = 3.dp.toPx()
        drawLine(
            color = TrackDim,
            start = Offset(0f, cy),
            end = Offset(size.width, cy),
            strokeWidth = track,
            cap = StrokeCap.Round,
        )
        val bx = size.width * buffered.coerceIn(0f, 1f)
        drawLine(
            color = BufferedDim,
            start = Offset(0f, cy),
            end = Offset(bx, cy),
            strokeWidth = track,
            cap = StrokeCap.Round,
        )
        val x = size.width * progress.coerceIn(0f, 1f)
        drawLine(
            brush = Brush.horizontalGradient(listOf(Accent, AccentDeep)),
            start = Offset(0f, cy),
            end = Offset(x, cy),
            strokeWidth = track,
            cap = StrokeCap.Round,
        )
        val thumb = if (dragging) 8.dp.toPx() else 6.dp.toPx()
        drawCircle(
            color = Accent.copy(alpha = 0.35f),
            radius = thumb + 3.dp.toPx(),
            center = Offset(x, cy),
        )
        drawCircle(
            color = Color.White,
            radius = thumb,
            center = Offset(x, cy),
        )
    }
}

@Composable
private fun BoxScope.LevelHudLayer(
    state: MutableState<LevelHudState?>,
    onMute: () -> Unit,
) {
    val level = state.value ?: return
    val muted = level.muted && level.isVolume
    VerticalLevel(
        icon = when {
            !level.isVolume -> Icons.Filled.Brightness6
            muted -> Icons.AutoMirrored.Filled.VolumeOff
            else -> Icons.AutoMirrored.Filled.VolumeUp
        },
        fraction = if (muted) 0f else level.fraction,
        text = "${LevelGate.displayPercent(level.fraction)}%",
        onIconClick = if (level.isVolume) onMute else null,
        modifier = Modifier
            .align(if (level.isVolume) Alignment.CenterEnd else Alignment.CenterStart)
            .padding(horizontal = 16.dp),
    )
}

@Composable
private fun VerticalLevel(
    icon: ImageVector,
    fraction: Float,
    text: String,
    onIconClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(58.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xE60B1626))
            .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0x1FFFFFFF))
                .then(
                    if (onIconClick != null) {
                        Modifier.clickable(role = Role.Button, onClick = onIconClick)
                    } else Modifier
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = if (onIconClick != null) "Mute or unmute" else null,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .width(6.dp)
                .height(120.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.2f)),
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fraction.coerceIn(0f, 1f))
                    // Solid fill: a gradient repainted on every gesture frame is
                    // exactly the cost the device feedback complained about.
                    .background(Accent),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text,
            color = TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun PlayerMoreMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    aspectLabel: String,
    orientationLabel: String,
    fullscreen: Boolean,
    repeatMode: Int,
    onCycleRepeat: () -> Unit,
    sleepMinutes: Int,
    sleepRemainingSec: Long,
    onCycleSleep: () -> Unit,
    onAspect: () -> Unit,
    onOrientation: () -> Unit,
    onFullscreen: () -> Unit,
    onScreenshot: () -> Unit,
    onOpenSettings: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    locked: Boolean,
    onLock: () -> Unit,
    inPip: Boolean,
    onPip: () -> Unit,
    size: Dp,
) {
    Box {
        PlayerIconButton(
            icon = Icons.Filled.MoreVert,
            description = "More options",
            size = size,
            onClick = { onExpandedChange(true) },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
        ) {
            // P2: the side rails are the primary home for lock and display
            // controls; this menu keeps every action reachable when a very
            // short window hides them.
            DropdownMenuItem(
                text = { Text(if (locked) "Unlock screen" else "Lock screen") },
                leadingIcon = {
                    Icon(
                        if (locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null,
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onLock()
                },
            )
            DropdownMenuItem(
                text = { Text(if (inPip) "Picture-in-picture" else "Picture-in-picture") },
                leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onPip()
                },
            )
            DropdownMenuItem(
                text = { Text("Screenshot") },
                leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onScreenshot()
                },
            )
            DropdownMenuItem(
                text = { Text("Playback settings") },
                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onOpenSettings()
                },
            )
            DropdownMenuItem(
                text = { Text(if (muted) "Unmute" else "Mute") },
                leadingIcon = {
                    Icon(
                        if (muted) {
                            Icons.AutoMirrored.Filled.VolumeOff
                        } else {
                            Icons.AutoMirrored.Filled.VolumeUp
                        },
                        contentDescription = null,
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onToggleMute()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        "Loop · " + when (repeatMode) {
                            Player.REPEAT_MODE_ONE -> "One"
                            Player.REPEAT_MODE_ALL -> "All"
                            else -> "Off"
                        }
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null) },
                onClick = { onExpandedChange(false); onCycleRepeat() },
            )
            DropdownMenuItem(
                text = { Text(sleepMenuLabel(sleepMinutes, sleepRemainingSec)) },
                leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null) },
                onClick = { onExpandedChange(false); onCycleSleep() },
            )
            DropdownMenuItem(
                text = { Text("Aspect · $aspectLabel") },
                leadingIcon = { Icon(Icons.Filled.AspectRatio, contentDescription = null) },
                onClick = { onExpandedChange(false); onAspect() },
            )
            DropdownMenuItem(
                text = { Text("Orientation · $orientationLabel") },
                leadingIcon = { Icon(Icons.Filled.ScreenRotation, contentDescription = null) },
                onClick = { onExpandedChange(false); onOrientation() },
            )
            DropdownMenuItem(
                text = { Text(if (fullscreen) "Exit fullscreen" else "Fullscreen") },
                leadingIcon = {
                    Icon(
                        if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        contentDescription = null,
                    )
                },
                onClick = { onExpandedChange(false); onFullscreen() },
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerSettingsSheet(
    backgroundAudio: Boolean,
    onBackgroundAudio: (Boolean) -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    subtitleEnabled: Boolean,
    subtitleLabel: String?,
    onSubtitles: () -> Unit,
    audioLabel: String?,
    hasMultipleAudio: Boolean,
    onAudio: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    onScreenshot: () -> Unit,
    aspectMode: AspectMode,
    onAspect: (AspectMode) -> Unit,
    orientationMode: OrientationMode,
    onOrientation: (OrientationMode) -> Unit,
    repeatMode: Int,
    onRepeat: (Int) -> Unit,
    queueLabel: String,
    onQueue: () -> Unit,
    subtitleStyleLabel: String,
    onSubtitleStyle: () -> Unit,
    audioSyncLabel: String,
    onAudioSync: () -> Unit,
    subtitleSyncLabel: String,
    onSubtitleSync: () -> Unit,
    equalizerLabel: String,
    onEqualizer: () -> Unit,
    abLabel: String,
    abEnabled: Boolean,
    onAbRepeat: () -> Unit,
    sleepMinutes: Int,
    sleepRemainingSec: Long,
    onSleep: (Int) -> Unit,
    videoWidth: Int,
    videoHeight: Int,
    fileSizeBytes: Long,
    durationMs: Long,
    videoFormat: Format?,
    audioFormat: Format?,
    decoderLabel: String?,
    zoomed: Boolean,
    onResetZoom: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            )
        },
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 34.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Playback settings",
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Tune your viewing experience",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    PlayerIconButton(
                        icon = Icons.Filled.Close,
                        description = "Close settings",
                        size = 48.dp,
                        iconSize = 20.dp,
                        onClick = onClose,
                    )
                }
                Spacer(Modifier.height(20.dp))

                SettingsSectionLabel("Playback speed")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { option ->
                        ChoicePill(
                            label = "${trimSpeed(option)}×",
                            selected = speed == option,
                            onClick = { onSpeed(option) },
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                SettingsActionRow(
                    icon = Icons.Filled.Subtitles,
                    title = "Subtitles",
                    value = if (subtitleEnabled) subtitleLabel ?: "On" else "Off",
                    onClick = onSubtitles,
                )
                if (hasMultipleAudio) {
                    Spacer(Modifier.height(8.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.Language,
                        title = "Audio track",
                        value = audioLabel ?: "Auto",
                        onClick = onAudio,
                    )
                }
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = if (muted) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    title = "Mute audio",
                    value = if (muted) "On" else "Off",
                    onClick = onToggleMute,
                )

                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.PhotoCamera,
                    title = "Capture screenshot",
                    value = "Save",
                    onClick = onScreenshot,
                )

                SettingsSectionLabel("Playback", top = 20.dp)
                SettingsActionRow(
                    icon = Icons.Filled.List,
                    title = "Queue",
                    value = "$queueLabel items",
                    onClick = onQueue,
                )
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.FormatSize,
                    title = "Subtitle style",
                    value = subtitleStyleLabel,
                    onClick = onSubtitleStyle,
                )
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.GraphicEq,
                    title = "Audio timing",
                    value = audioSyncLabel,
                    onClick = onAudioSync,
                )
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.Subtitles,
                    title = "Subtitle timing",
                    value = subtitleSyncLabel,
                    onClick = onSubtitleSync,
                )
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.GraphicEq,
                    title = "Equalizer",
                    value = equalizerLabel,
                    onClick = onEqualizer,
                )
                Spacer(Modifier.height(8.dp))
                SettingsActionRow(
                    icon = Icons.Filled.Repeat,
                    title = "A-B repeat",
                    value = if (abEnabled) abLabel else "Not available",
                    onClick = onAbRepeat,
                )

                SettingsSectionLabel("Aspect ratio", top = 20.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AspectMode.entries.forEach { mode ->
                        ChoicePill(
                            label = mode.shortLabel,
                            selected = aspectMode == mode,
                            onClick = { onAspect(mode) },
                        )
                    }
                }
                Text(
                    "Fit keeps the original ratio. Fill may stretch the picture to the screen.",
                    color = TextSecondary.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                )

                SettingsSectionLabel("Screen orientation", top = 20.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrientationMode.entries.forEach { mode ->
                        ChoicePill(
                            label = mode.label,
                            selected = orientationMode == mode,
                            onClick = { onOrientation(mode) },
                        )
                    }
                }

                SettingsSectionLabel("Repeat", top = 20.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Labels and order come from one source (PlaybackNavigation), so
                    // the sheet, the menu and the engine cannot disagree about what
                    // REPEAT_MODE_* means.
                    PlaybackNavigation.repeatModes.forEach { mode ->
                        ChoicePill(
                            label = PlaybackNavigation.repeatLabel(mode),
                            selected = repeatMode == mode,
                            onClick = { onRepeat(mode) },
                        )
                    }
                }

                SettingsSectionLabel("Sleep timer", top = 20.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 15 to "15 min", 30 to "30 min", 60 to "60 min")
                        .forEach { (minutes, label) ->
                            ChoicePill(
                                label = label,
                                selected = sleepMinutes == minutes,
                                onClick = { onSleep(minutes) },
                            )
                        }
                }
                if (sleepMinutes > 0) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Timer,
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Pausing in ${formatDuration(sleepRemainingSec * 1000L)}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onSleep(0) }) {
                            Text("Cancel", color = Accent, fontSize = 12.sp)
                        }
                    }
                }

                if (zoomed) {
                    Spacer(Modifier.height(18.dp))
                    SettingsActionRow(
                        icon = Icons.Filled.CenterFocusStrong,
                        title = "Reset zoom",
                        value = "Reset",
                        onClick = onResetZoom,
                    )
                }

                SettingsSectionLabel("Video information", top = 22.dp)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PanelSoft)
                        .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    val rows = buildList {
                        if (videoWidth > 0 && videoHeight > 0) {
                            add("Resolution" to "${videoWidth}×${videoHeight}")
                        }
                        if (durationMs > 0) add("Duration" to formatDuration(durationMs))
                        if (fileSizeBytes > 0) add("File size" to formatSize(fileSizeBytes))
                        codecLabel(videoFormat)?.let { add("Video codec" to it) }
                        codecLabel(audioFormat)?.let { add("Audio codec" to it) }
                        decoderLabel?.let { add("Decoder" to it) }
                        videoFormat?.frameRate?.takeIf { it > 0f }?.let {
                            add("Frame rate" to String.format(Locale.US, "%.0f fps", it))
                        }
                        videoFormat?.bitrate?.takeIf { it > 0 }?.let {
                            add("Bitrate" to formatBitrate(it))
                        }
                    }
                    if (rows.isEmpty()) {
                        Text(
                            "Details appear once playback starts.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                        )
                    } else {
                        rows.forEachIndexed { index, (label, value) ->
                            if (index > 0) {
                                Spacer(Modifier.height(10.dp))
                            }
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    label,
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    value,
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // P3 opt-in: background audio. Applies the next time a video opens;
                // switching engine ownership mid-playback is deliberately not done.
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Background audio",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "Keep playing with the screen off, with notification controls. " +
                                "Takes effect the next time you open a video.",
                            color = TextSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Switch(
                        checked = backgroundAudio,
                        onCheckedChange = onBackgroundAudio,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Offline playback · Media3 ExoPlayer engine preserved",
                    color = TextSecondary.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String, top: Dp = 16.dp) {
    Text(
        text,
        color = TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(top = top, bottom = 8.dp),
    )
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .heightIn(min = 48.dp)
            .background(
                if (selected) {
                    Brush.horizontalGradient(listOf(AccentDeep, Color(0xFF0B49C4)))
                } else {
                    Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x12FFFFFF)))
                }
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else GlassBorder,
                RoundedCornerShape(50),
            )
            .semantics {
                this.selected = selected
                stateDescription = if (selected) "Selected" else "Not selected"
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.White else TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelSoft)
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x1FFFFFFF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            color = TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** One selectable row of a track picker. */
private data class TrackOption(
    val label: String,
    val selected: Boolean,
    val icon: ImageVector,
)

/**
 * P2: a modern track picker — bottom sheet, 48dp rows, leading icon, trailing
 * check on the active track. Replaces the two AlertDialogs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackPickerSheet(
    title: String,
    subtitle: String,
    options: List<TrackOption>,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
    footerLabel: String? = null,
    onFooter: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        // Every other sheet in the app uses 28dp; the track pickers were the odd one out, which is
        // visible the moment the audio or subtitle sheet opens beside a settings sheet.
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 8.dp, end = 4.dp, bottom = 6.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        subtitle,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEachIndexed { index, option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .semantics {
                                stateDescription =
                                    if (option.selected) "Selected" else "Not selected"
                            }
                            .clickable(role = Role.Button) { onPick(index) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            option.icon,
                            contentDescription = null,
                            tint = if (option.selected) Accent else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            option.label,
                            color = if (option.selected) Accent else TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = if (option.selected) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (option.selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = "Selected",
                                tint = Accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                if (footerLabel != null && onFooter != null) {
                    HorizontalDivider(color = GlassBorder)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { onFooter() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            tint = Accent,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            footerLabel,
                            color = Accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) Accent else TextPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected",
                tint = Accent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EqualizerSheet(
    equalizer: PlatformEqualizer,
    revision: Int,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val state = equalizer.state()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(GlassBorder)) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 26.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        equalizer.statusMessage(),
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = {
                        equalizer.setEnabled(it)
                        onChanged()
                    },
                    enabled = equalizer.isAttached(),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "PRESETS",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            )
            // The settings sheet wraps its pills in plain Rows; matching that keeps
            // this sheet on stable Compose APIs (no experimental layout opt-in).
            EqualizerModel.PRESETS.chunked(3).forEach { rowPresets ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        ChoicePill(
                            label = preset.name,
                            selected = state.presetName == preset.name,
                            onClick = {
                                equalizer.setPreset(preset.name)
                                onChanged()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            EqualizerModel.CENTER_FREQUENCIES_HZ.forEachIndexed { index, hz ->
                val gain = state.gainsDb.getOrElse(index) { 0 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (hz >= 1000) "${hz / 1000}k" else "$hz",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.width(38.dp),
                    )
                    Slider(
                        value = gain.toFloat(),
                        onValueChange = {
                            equalizer.setBandGain(index, it.roundToInt())
                            onChanged()
                        },
                        valueRange = EqualizerModel.MIN_GAIN_DB.toFloat()..EqualizerModel.MAX_GAIN_DB.toFloat(),
                        steps = EqualizerModel.MAX_GAIN_DB * 2 - 1,
                        modifier = Modifier.weight(1f),
                        enabled = equalizer.isAttached() && state.enabled,
                    )
                    Text(
                        "${if (gain > 0) "+" else ""}$gain dB",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(52.dp),
                    )
                }
            }
            Text(
                "Gains are clamped to ±12 dB and mapped to this device's own bands.",
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubtleSheet(
    title: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 28.dp),
        ) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ActionPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x33FFFFFF))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Asks for the runtime notification permission the first time background audio is enabled
 * (R12-01). Only ever triggered by the user's own opt-in, never at launch.
 */
private fun requestNotificationPermissionOnce(context: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT < 33) return
    val activity = context.findActivity() ?: return
    val granted = androidx.core.content.ContextCompat.checkSelfPermission(
        activity,
        android.Manifest.permission.POST_NOTIFICATIONS,
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (granted) return
    androidx.core.app.ActivityCompat.requestPermissions(
        activity,
        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        NOTIFICATION_PERMISSION_REQUEST,
    )
}

private const val NOTIFICATION_PERMISSION_REQUEST = 4711

/** The activity behind a Compose [android.content.Context] wrapper, if there is one. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var current: android.content.Context? = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return current as? android.app.Activity
}
