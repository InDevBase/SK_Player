package com.skplayer.app.ui.player4

import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.skplayer.app.BuildConfig
import com.skplayer.app.playback.Media3Backend
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The integrated 4.2 landscape player, running on the production Media3 stack.
 *
 * `playerdemo` proved the interaction model; this activity is the first build where that
 * chrome drives the real engine (`playback.Media3Backend`, the same construction the shipped
 * player uses). It is launched by the preview application id only.
 */
@UnstableApi
class Player4Activity : ComponentActivity() {

    /** Sync offsets shared by the chrome and the renderer. */
    private val offsets = com.skplayer.app.playback.SyncOffsets()

    /** Identity this screen claims on the process-owned engine, when background audio is on. */
    private val ownerKey = Any()

    /** Process-wide single-active-session guard (P1-PIP-01): prevents parallel player instances. */
    private val sessionYielded = AtomicBoolean(false)
    private val sessionHandle = object : PlaybackSessionHandle {
        override val sessionId: Long = ActivePlaybackSession.nextSessionId()
        override fun yieldToNewSession() {
            if (!sessionYielded.compareAndSet(false, true)) return
            val teardown = Runnable {
                val holder = engineHolder
                if (holder == null) {
                    runCatching { state?.pauseForPipDismiss() }
                    runCatching { state?.release() }
                    if (state == null) runCatching { backend?.release() }
                    state = null
                    backend = null
                } else {
                    runCatching { state?.detach() }
                    runCatching { holder.detach(ownerKey) }
                    state = null
                    backend = null
                    engineHolder = null
                }
                if (!isFinishing && !isDestroyed) {
                    finish()
                }
            }
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                teardown.run()
            } else {
                runOnUiThread(teardown)
            }
        }
    }

    private var engineHolder: com.skplayer.app.playback.PlaybackEngineHolder? = null


    private var backend: Media3Backend? = null
    private var state: Player4State? = null

    /** Mirror of the PiP state for the composition (the chrome hides inside PiP). */
    private val pipActive = mutableStateOf(false)

    /** True ONLY while running an authorized transient demo preview launched from Appearance. */
    private val previewSessionActive = mutableStateOf(false)

    /** Authorized transient style ID for the current preview session, or null for normal playback. */
    private val activePreviewStyleId = mutableStateOf<String?>(null)

    private var pipReceiver: BroadcastReceiver? = null
    private var noisyReceiver: BroadcastReceiver? = null
    private var debugReceiver: BroadcastReceiver? = null
    private var prefsUnsubscribe: (() -> Unit)? = null
    private var audioDeviceCallback: android.media.AudioDeviceCallback? = null

    companion object {
        /** Set by the media notification: reopen on whatever is playing instead of a new queue. */
        const val EXTRA_ADOPT = "adopt"


        const val ACTION_PIP_TOGGLE = "com.skplayer.app.PIP_TOGGLE"
        const val ACTION_PIP_REWIND = "com.skplayer.app.PIP_REWIND"
        const val ACTION_PIP_FORWARD = "com.skplayer.app.PIP_FORWARD"
        const val EXTRA_CLIP = "clip"
        const val EXTRA_URI = "uri"
        const val EXTRA_TITLE = "title"
        const val EXTRA_URIS = "uris"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_SUBTITLES = "subtitles"
        const val EXTRA_SUBTITLE_MIMES = "subtitleMimes"
        const val EXTRA_DESCRIPTIONS = "descriptions"
        const val EXTRA_DURATIONS = "durations"
        const val EXTRA_WIDTHS = "widths"
        const val EXTRA_HEIGHTS = "heights"
        const val EXTRA_BUCKETS = "buckets"
        const val EXTRA_INDEX = "index"
        const val EXTRA_START_MS = "startMs"
        const val EXTRA_REBUILD = "rebuild"
        const val EXTRA_PLAY_WHEN_READY = "playWhenReady"
        const val EXTRA_SUBTITLES_DISABLED = "subtitlesDisabled"
        const val EXTRA_MANUAL_ORIENTATION = "manualOrientation"
        const val EXTRA_SPEED = "rebuildSpeed"
        const val EXTRA_ZOOM_MODE = "rebuildZoomMode"
        const val EXTRA_ZOOM_SCALE = "rebuildZoomScale"
        const val EXTRA_PAN_X = "rebuildPanX"
        const val EXTRA_PAN_Y = "rebuildPanY"
        const val EXTRA_LOCKED = "rebuildLocked"

        /** Test/debug switch: play the bundled demo set instead of the device library. */
        const val EXTRA_DEMO = "demo"
        const val EXTRA_DEMO_CLIP = "demoClip"

        /**
         * Transient non-persisted PlayerStyle preview launched from Settings → Appearance.
         * Never persists the style, never modifies real queues/history/prefs, and never grants
         * Premium entitlement.
         */
        const val EXTRA_PREVIEW_STYLE = "previewStyle"
        const val EXTRA_PREVIEW_SESSION = "previewSession"

        /** One-shot in-process marker set ONLY by onNewIntent when crossing real -> preview. */
        @Volatile
        private var pendingIntentPreviewTransition: Boolean = false

        fun intentForPreview(
            context: android.content.Context,
            style: PlayerStyle,
        ): Intent = Intent(context, Player4Activity::class.java).apply {
            putExtra(EXTRA_PREVIEW_SESSION, true)
            putExtra(EXTRA_DEMO, true)
            putExtra(EXTRA_DEMO_CLIP, 0)
            putExtra(EXTRA_PREVIEW_STYLE, style.id)
        }

        /**
         * Builds the intent the library (or an external open) uses to start the 4.2 player.
         *
         * The whole queue travels with the intent so the screen opens the same list the library
         * showed, at the same index, without re-reading MediaStore while the user waits.
         */
        fun intentFor(
            context: android.content.Context,
            entries: List<MediaEntry>,
            index: Int,
            startMs: Long = 0L,
        ): Intent = Intent(context, Player4Activity::class.java).apply {
            // Carry the library metadata too: without it an item opened from the library lost
            // its description/duration/dimensions and the Properties sheet could not show them
            // (round 20 G20-09).
            val queue = Player4MediaPolicy.encodeQueue(entries)
            putExtra(EXTRA_URIS, queue.uris)
            putExtra(EXTRA_TITLES, queue.titles)
            putExtra(EXTRA_SUBTITLES, queue.subtitleUris)
            putExtra(EXTRA_SUBTITLE_MIMES, queue.subtitleMimes)
            putExtra(EXTRA_DESCRIPTIONS, queue.descriptions)
            putExtra(EXTRA_DURATIONS, queue.durations)
            putExtra(EXTRA_WIDTHS, queue.widths)
            putExtra(EXTRA_HEIGHTS, queue.heights)
            putExtra(EXTRA_BUCKETS, queue.buckets)
            putExtra(EXTRA_INDEX, index)
            putExtra(EXTRA_START_MS, startMs)
        }
    }

    private fun applyImmersiveFullscreen() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A video player owns the whole screen: draw behind the system bars and display cutout
        // in immersive sticky fullscreen so landscape playback is truly edge-to-edge.
        applyImmersiveFullscreen()

        // Preview isolation: a process-death or unexpected activity recreation (savedInstanceState != null)
        // must NEVER resurrect a stale free preview session. Only an explicit in-process onNewIntent
        // transition into a fresh preview session consumes the one-shot transition marker.
        val isIntentPreviewTransition = pendingIntentPreviewTransition.also {
            pendingIntentPreviewTransition = false
        }
        val restoredFromSavedState = savedInstanceState != null && !isIntentPreviewTransition
        val rawPreviewFlag = intent.getBooleanExtra(EXTRA_PREVIEW_SESSION, false)
        val rawDemoFlag = intent.getBooleanExtra(EXTRA_DEMO, false)
        val rawPreviewStyle = intent.getStringExtra(EXTRA_PREVIEW_STYLE)
        if (restoredFromSavedState && rawPreviewFlag) {
            Player4Palette.apply(applicationContext, previewStyleId = null, allowPreview = false)
            finish()
            return
        }
        val authorizedPreviewStyle = PreviewSessionPolicy.authorizePreviewStyleId(
            requestedPreviewStyleId = rawPreviewStyle,
            previewSessionFlag = rawPreviewFlag,
            demoMediaFlag = rawDemoFlag,
            restoredFromSavedState = restoredFromSavedState,
        )
        val isPreviewSession = authorizedPreviewStyle != null
        previewSessionActive.value = isPreviewSession
        activePreviewStyleId.value = authorizedPreviewStyle

        // G23-06: an adopt-only launch has no explicit queue. If the process died and no live
        // process-owned engine holds an item, there is nothing to adopt - return to the library
        // instead of silently playing library item 0 from a fresh scan.
        val adoptOnly = !isPreviewSession && intent.getBooleanExtra(EXTRA_ADOPT, false) && !hasExplicitSelection()
        if (adoptOnly) {
            val live = com.skplayer.app.playback.PlaybackEngineHolder.peek()
            val hasItem = live != null && !live.isClosed() &&
                runCatching { live.backend.exoPlayer.currentMediaItem != null }.getOrDefault(false)
            if (!hasItem) {
                finish()
                return
            }
        }
        // P1-PIP-01: Claim exclusive playback session ownership BEFORE creating/attaching any
        // Media3 engine or decoder so two parallel Player4Activity sessions can never coexist.
        ActivePlaybackSession.claim(sessionHandle)
        // What to play, in priority order: the queue the caller passed, a single external URI,
        // any external VIEW that reached the app, or the first video in the library. The preview
        // build opens the real library; the debug bridge and the tests still work on indices.
        val requested = requestedEntries()
        val entries = requested.first
        val startIndex = requested.second.coerceIn(0, (entries.size - 1).coerceAtLeast(0))
        // Missing EXTRA_START_MS means "resume" (-1); an explicit 0 means play from the beginning.
        val isRebuild = !isPreviewSession && intent.getBooleanExtra(EXTRA_REBUILD, false)
        val initialPlayWhenReady = intent.getBooleanExtra(EXTRA_PLAY_WHEN_READY, true)
        val initialSubtitlesDisabled = intent.getBooleanExtra(EXTRA_SUBTITLES_DISABLED, false)
        val initialManualOrientation = if (isRebuild) {
            Player4MediaPolicy.decodeManualOrientation(intent.getIntExtra(EXTRA_MANUAL_ORIENTATION, -1))
        } else {
            null
        }
        val initialSpeed = if (isRebuild) {
            intent.getFloatExtra(EXTRA_SPEED, 1f).coerceIn(Behaviour.SPEED_MIN, Behaviour.SPEED_MAX)
        } else {
            1f
        }
        val initialZoomMode = if (isRebuild) {
            intent.getStringExtra(EXTRA_ZOOM_MODE)?.let { raw ->
                ZoomMode.entries.firstOrNull { it.name == raw }
            } ?: ZoomMode.FIT
        } else {
            ZoomMode.FIT
        }
        val initialZoomScale = if (isRebuild) {
            intent.getFloatExtra(EXTRA_ZOOM_SCALE, 1f).coerceIn(Behaviour.ZOOM_MIN, Behaviour.ZOOM_MAX)
        } else {
            1f
        }
        val initialPanX = if (isRebuild) intent.getFloatExtra(EXTRA_PAN_X, 0f) else 0f
        val initialPanY = if (isRebuild) intent.getFloatExtra(EXTRA_PAN_Y, 0f) else 0f
        val initialLocked = isRebuild && intent.getBooleanExtra(EXTRA_LOCKED, false)
        // R2-04: Apply preserved manual orientation BEFORE first Compose frame so decoder switch
        // never flashes back to portrait for portrait-aspect clips manually rotated to landscape.
        if (initialManualOrientation != null) {
            val targetOrientation = if (initialManualOrientation) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
            if (requestedOrientation != targetOrientation) {
                requestedOrientation = targetOrientation
            }
        }
        val startMs = if (isPreviewSession) {
            0L
        } else if (intent.hasExtra(EXTRA_START_MS)) {
            intent.getLongExtra(EXTRA_START_MS, 0L)
        } else {
            -1L
        }

        // Engine selection follows the production rule: with background audio enabled the engine
        // belongs to the process (PlaybackEngineHolder + PlaybackService). Isolated demo preview
        // sessions NEVER touch PlaybackEngineHolder or overwrite the user's real background queue.
        val prefs = Player4Prefs(applicationContext)
        val useBackground = !isPreviewSession &&
            com.skplayer.app.playback.BackgroundPlayback.isEnabled(applicationContext)
        val holder = if (useBackground) com.skplayer.app.playback.PlaybackEngineHolder.get(applicationContext) else null
        engineHolder = holder
        // G4-08: a broken clip used to fail into a no-op. The screen now says what went wrong.
        // Event-driven instead of a 500 ms polling loop: the engine callbacks run on the main
        // looper, so a Compose state is the right channel and costs nothing while idle.
        val failureState = androidx.compose.runtime.mutableStateOf<String?>(null)
        val engine = holder?.backend ?: Media3Backend(
            applicationContext,
            subtitleOffsetMs = { offsets.subtitleMs },
            audioOffsetMs = { offsets.audioMs },
            // Read at construction: Media3 picks its renderers once. The Settings row says so.
            preferSoftwareDecoder = prefs.preferSoftwareDecoder,
            onFailure = { f -> failureState.value = f.message(isNetwork = false) },
        )
        backend = engine
        // G6-03: with a process-owned engine the failure channel must be attached to it too.
        engine.externalFailure = { f ->
            failureState.value = engine.lastFailureMessage ?: f.message(isNetwork = false)
        }
        engine.externalRecoveryNotice = { notice ->
            android.widget.Toast.makeText(applicationContext, notice, android.widget.Toast.LENGTH_SHORT).show()
        }
        if (holder != null) holder.attach(ownerKey)

        // Keep player chrome, style, and sheets on the same effective palette & entitlement as B2.
        Player4Palette.apply(
            context = applicationContext,
            previewStyleId = authorizedPreviewStyle,
            allowPreview = isPreviewSession,
        )
        setContent {
            SkDemoTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                // Live Premium entitlement observation during active playback: handles delayed
                // init, live purchase, restore, refund, and revocation without interrupting video.
                val entitlementRev by com.skplayer.app.playback.PremiumEntitlement.revisionFlow.collectAsState()
                // G13-02: composition stays side-effect free. The state object is just built here;
                // the engine bring-up (prefs, service, queue, PiP flag) runs once in a
                // LaunchedEffect, so a discarded composition cannot start playback or attach a
                // listener nothing will remove.
                val playerState = remember {
                    Player4State(
                        context = applicationContext,
                        scope = scope,
                        backend = engine,
                        processOwned = holder != null,
                        offsets = offsets,
                        entries = entries,
                        startIndex = startIndex,
                        startPositionMs = startMs,
                        explicitSelection = hasExplicitSelection(),
                        engineRebuild = isRebuild,
                        initialPlayWhenReady = initialPlayWhenReady,
                        initialSubtitlesDisabled = initialSubtitlesDisabled,
                        initialManualOrientationLandscape = initialManualOrientation,
                        initialSpeed = initialSpeed,
                        initialZoomMode = initialZoomMode,
                        initialZoomScale = initialZoomScale,
                        initialPanX = initialPanX,
                        initialPanY = initialPanY,
                        initialLocked = initialLocked,
                        ephemeralSession = isPreviewSession,
                        sharedAudioFx = holder?.audioEnhance,
                    )
                }
                state = playerState

                // React immediately to live entitlement changes (init, purchase, restore, refund,
                // revocation) without recreating the activity or interrupting active playback.
                androidx.compose.runtime.LaunchedEffect(
                    entitlementRev,
                    activePreviewStyleId.value,
                    previewSessionActive.value,
                ) {
                    val beforeStyle = Player4Palette.activeStyle
                    val beforePreview = Player4Palette.isPreviewStyle
                    val premiumNow = com.skplayer.app.playback.PremiumEntitlement.isActive(applicationContext)
                    val resolved = Player4Palette.apply(
                        context = applicationContext,
                        previewStyleId = activePreviewStyleId.value,
                        allowPreview = previewSessionActive.value,
                    )
                    val fellBack = !premiumNow &&
                        !previewSessionActive.value &&
                        !beforePreview &&
                        beforeStyle.requiresPremium &&
                        resolved.style == PlayerStyle.POWER_PLAYER
                    playerState.onEntitlementChanged(
                        premiumActive = premiumNow,
                        fellBackToDefault = fellBack,
                    )
                }

                // G16-01: background audio needs POST_NOTIFICATIONS on Android 13+. The launcher has
                // to be created during composition, so it lives here and the state calls it when the
                // user turns background audio on without the permission.
                val notifPermission = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                ) { granted -> playerState.onNotificationPermissionResult?.invoke(granted) }
                androidx.compose.runtime.SideEffect {
                    playerState.onRequestNotificationPermission = { onResult ->
                        playerState.onNotificationPermissionResult = onResult
                        if (android.os.Build.VERSION.SDK_INT >= 33) {
                            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else onResult(true)
                    }
                }

                androidx.compose.runtime.LaunchedEffect(playerState) {
                    // G4-04: a process-owned engine reads the holder's offsets, so the sync dialogs
                    // must write there too instead of only to this screen.
                    if (holder != null) {
                        val (sub, aud) = holder.currentOffsets()
                        offsets.subtitleMs = sub
                        offsets.audioMs = aud
                        playerState.syncWriter = { s, a -> holder.setOffsets(s, a) }
                        // G5-09: the dialogs read the state fields, so seed them too.
                        playerState.restoreOffsets(sub, aud)
                        // P2-04: PlaybackEngineHolder owns the single AudioEnhance instance (sharedAudioFx).
                    }
                    // Video-aware auto-orientation + manual rotation + Settings orientation lock.
                    playerState.pipSupported = !isPreviewSession &&
                        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
                    playerState.onEnterPip = { enterPipNow() }
                    playerState.orientationDecisionWriter = { decision ->
                        val target = when (decision) {
                            Player4MediaPolicy.OrientationDecision.SENSOR_PORTRAIT ->
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            Player4MediaPolicy.OrientationDecision.SENSOR_LANDSCAPE ->
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            Player4MediaPolicy.OrientationDecision.SENSOR_AUTO ->
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                        if (requestedOrientation != target) {
                            requestedOrientation = target
                        }
                    }
                    playerState.orientationWriter = { lock ->
                        playerState.applyEffectiveOrientation()
                    }
                    playerState.applyPreferences()
                    if (holder != null) {
                        playerState.onReady = {
                            // Background audio: one engine plus a notification this app owns.
                            Player4NotificationService.show(applicationContext)
                        }
                    }
                    playerState.openRequested()
                    // G13-01: the PiP flag is refreshed for this exact instance, never through the
                    // field that is still null on the first composition.
                    playerState.onPlayStateChanged = {
                        refreshAutoEnterPip(playerState)
                        if (pipActive.value) {
                            runCatching { setPictureInPictureParams(pipParams()) }
                        }
                    }
                    refreshAutoEnterPip(playerState)
                }

                BackHandler { if (playerState.locked) playerState.showUnlockHint() else exitToLibrary() }

                // G4-06: keep-screen-on is a real window flag, not a stored wish.
                androidx.compose.runtime.LaunchedEffect(playerState.keepScreenOn) {
                    if (playerState.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    // On Android 11 (API 30), mutating window flags via PhoneWindow can reset
                    // insetsFlags.behavior back to BEHAVIOR_SHOW_BARS_BY_TOUCH (spawning
                    // nav_input_consumer and swallowing the next touch). Keep transient swipe
                    // behavior pinned.
                    androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
                        .systemBarsBehavior =
                        androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }

                // G4-08: surface a decoder/source failure instead of a silent black screen.
                androidx.compose.runtime.LaunchedEffect(playerState, failureState.value) {
                    failureState.value?.let { msg ->
                        failureState.value = null
                        playerState.reportFailure(msg)
                    }
                }

                // The PiP auto-enter flag also follows the lock state, not only play/pause.
                androidx.compose.runtime.LaunchedEffect(playerState.locked) {
                    refreshAutoEnterPip(playerState)
                }

                // A preference that changes engine ownership rebuilds the screen once.
                // A system delete confirmation for a file this app did not create.
                val deleteLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult(),
                ) { result ->
                    if (result.resultCode == android.app.Activity.RESULT_OK) {
                        if (playerState.pendingRename != null) {
                            playerState.applyPendingRename()
                        } else {
                            // Consent only grants access; the delete itself has to be retried.
                            playerState.applyPendingDelete()
                        }
                    }
                    playerState.clearPendingSystemAction()
                }
                androidx.compose.runtime.LaunchedEffect(playerState.pendingSystemAction) {
                    playerState.pendingSystemAction?.let { sender ->
                        // The pending rename/delete is cleared by the result callback, not here:
                        // clearing before the system dialog returns lost the intent of the action
                        // and made an approved rename look like a delete.
                        runCatching {
                            deleteLauncher.launch(
                                androidx.activity.result.IntentSenderRequest.Builder(sender).build(),
                            )
                        }
                    }
                }

                androidx.compose.runtime.LaunchedEffect(playerState.recreateForPrefs) {
                    if (playerState.recreateForPrefs) {
                        playerState.clearRecreateFlag()
                        // Preserve exact playback position, play/pause state, queue, index, and
                        // subtitle configuration across engine-rebuild recreations (background audio
                        // / decoder toggle) — including when Resume Playback is disabled — without
                        // carrying EXTRA_ADOPT.
                        val snap = playerState.consumeRebuildSnapshot()
                        if (snap.entries.isNotEmpty()) {
                            val rebuild = intentFor(
                                context = this@Player4Activity,
                                entries = snap.entries,
                                index = snap.queueIndex,
                                startMs = snap.positionMs,
                            ).apply {
                                putExtra(EXTRA_REBUILD, true)
                                putExtra(EXTRA_PLAY_WHEN_READY, snap.playWhenReady)
                                putExtra(EXTRA_SUBTITLES_DISABLED, snap.subtitlesDisabled)
                                putExtra(
                                    EXTRA_MANUAL_ORIENTATION,
                                    Player4MediaPolicy.encodeManualOrientation(snap.manualOrientationLandscape),
                                )
                                putExtra(EXTRA_SPEED, snap.speed)
                                putExtra(EXTRA_ZOOM_MODE, snap.zoomMode.name)
                                putExtra(EXTRA_ZOOM_SCALE, snap.zoomScale)
                                putExtra(EXTRA_PAN_X, snap.panX)
                                putExtra(EXTRA_PAN_Y, snap.panY)
                                putExtra(EXTRA_LOCKED, snap.locked)
                            }
                            intent?.let { cur ->
                                if (cur.data != null &&
                                    (cur.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                                ) {
                                    rebuild.data = cur.data
                                    rebuild.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            }
                            setIntent(rebuild)
                        }
                        recreate()
                    }
                }

                val density = androidx.compose.ui.platform.LocalDensity.current.density
                // G10-01: the activity handles configuration changes itself, so a rotation does not
                // recreate it. Keying the measured insets on the configuration makes them follow
                // the rotation instead of keeping the portrait values.
                val configuration = androidx.compose.ui.platform.LocalConfiguration.current
                val insetsDp = remember(configuration.orientation, configuration.screenWidthDp, configuration.screenHeightDp) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val wi = windowManager.currentWindowMetrics.windowInsets
                        // Protect display cutouts on all 4 edges in immersive fullscreen without
                        // reserving hidden navigation-bar height as dead bottom margin.
                        val cut = wi.getInsets(android.view.WindowInsets.Type.displayCutout())
                        val vis = wi.getInsets(android.view.WindowInsets.Type.systemBars())
                        floatArrayOf(
                            maxOf(cut.left, vis.left) / density,
                            maxOf(cut.top, vis.top) / density,
                            maxOf(cut.right, vis.right) / density,
                            maxOf(cut.bottom, vis.bottom) / density,
                        )
                    } else if (Build.VERSION.SDK_INT >= 28) {
                        val cut = window.decorView.rootWindowInsets?.displayCutout
                        floatArrayOf(
                            (cut?.safeInsetLeft ?: 0) / density,
                            (cut?.safeInsetTop ?: 0) / density,
                            (cut?.safeInsetRight ?: 0) / density,
                            (cut?.safeInsetBottom ?: 0) / density,
                        )
                    } else floatArrayOf(0f, 0f, 0f, 0f)
                }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    PlayerScreen(
                        state = playerState,
                        onExit = { exitToLibrary() },
                        systemBarPaddingDp = insetsDp,
                        pipActive = pipActive.value,
                    )
                }
            }
        }
        // G5-11: the flag is owned by the setting through a LaunchedEffect below; adding it
        // unconditionally here made "keep the screen on: off" a lie.

        if (BuildConfig.DEBUG) {
            debugReceiver = registerDebugBridge(this) { cmd ->
                if (cmd == "pip") {
                    enterPipNow()
                    true
                } else {
                    state?.handleDebug(cmd) == true
                }
            }
        }
    }

    /**
     * G11-16: this activity is `singleTop`, so a second request arrives here instead of building a
     * new instance. Re-resolve the queue from the new intent and start it rather than silently
     * continuing to play the previous video.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Re-claim active session and restore immersive fullscreen when a singleTask launch
        // reuses this activity out of PiP or background.
        ActivePlaybackSession.claim(sessionHandle)
        pipActive.value = if (Build.VERSION.SDK_INT >= 26) isInPictureInPictureMode else false
        if (!pipActive.value) applyImmersiveFullscreen()
        val st = state
        val wasPreview = previewSessionActive.value
        val nextAuthorizedPreview = PreviewSessionPolicy.authorizePreviewStyleId(
            requestedPreviewStyleId = intent.getStringExtra(EXTRA_PREVIEW_STYLE),
            previewSessionFlag = intent.getBooleanExtra(EXTRA_PREVIEW_SESSION, false),
            demoMediaFlag = intent.getBooleanExtra(EXTRA_DEMO, false),
            restoredFromSavedState = false,
        )
        val nextIsPreview = nextAuthorizedPreview != null

        // Crossing between a demo preview session and real playback must cleanly isolate engine
        // ownership, persistence, and chrome style by recreating with the new intent.
        if (PreviewSessionPolicy.shouldRecreateOnIntentTransition(wasPreview, nextIsPreview)) {
            previewSessionActive.value = nextIsPreview
            activePreviewStyleId.value = nextAuthorizedPreview
            Player4Palette.apply(
                context = applicationContext,
                previewStyleId = nextAuthorizedPreview,
                allowPreview = nextIsPreview,
            )
            pendingIntentPreviewTransition = nextIsPreview
            setIntent(intent)
            recreate()
            return
        }

        val adoptRequested = !nextIsPreview && intent.getBooleanExtra(EXTRA_ADOPT, false)
        // G17-02: the notification body reopens the player; that means "show me what is playing",
        // not "reload the library from item 0". Keep the existing intent when adopting live
        // playback so a subsequent recreate() still knows the active media queue.
        val adopted = st != null && adoptRequested && st.adoptIfPlaying()
        if (!Player4MediaPolicy.shouldReplaceIntentOnNewIntent(adoptRequested, adopted)) {
            // Still re-evaluate palette/entitlement and shared settings on adopt.
            activePreviewStyleId.value = null
            previewSessionActive.value = false
            Player4Palette.apply(applicationContext, previewStyleId = null, allowPreview = false)
            st?.syncPreferencesFromStore()
            refreshAutoEnterPip(st!!)
            return
        }
        setIntent(intent)
        previewSessionActive.value = nextIsPreview
        activePreviewStyleId.value = nextAuthorizedPreview
        Player4Palette.apply(
            context = applicationContext,
            previewStyleId = nextAuthorizedPreview,
            allowPreview = nextIsPreview,
        )
        if (st == null) return
        st.syncPreferencesFromStore()
        val (newEntries, newIndex) = requestedEntries()
        if (newEntries.isEmpty()) return
        val startExtra = if (nextIsPreview) {
            0L
        } else if (intent.hasExtra(EXTRA_START_MS)) {
            intent.getLongExtra(EXTRA_START_MS, 0L)
        } else {
            -1L
        }
        st.openQueue(newEntries, newIndex, startExtra)
        st.syncClockNow(force = true)
        st.wakeTicker()
        refreshAutoEnterPip(st)
    }

    private fun exitToLibrary() {
        // Returning from the queue normally just finishes and resumes the existing library screen
        // underneath, so B2 keeps the current folder/tab/search state. When the player is the
        // task root (launched via singleTask / PiP reparenting / notification after process death),
        // bring the existing MainActivity cleanly to front without recreating its library state.
        if ((BuildConfig.BUILD_TYPE == "preview" || BuildConfig.BUILD_TYPE == "release") && isTaskRoot) {
            startActivity(
                Intent(this, com.skplayer.app.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                },
            )
        }
        finish()
    }

    /**
     * Resolves what this screen should play.
     *
     * Priority: the queue the caller passed -> a single external URI -> the library scan -> the
     * bundled demo clips (so a device with an empty library still shows a working player).
     */
    /**
     * G17-03: true when this launch carries an explicit "play this" (a library queue, an external
     * file, a demo index or a start position). Those must never be replaced by the engine's
     * background item.
     */
    private fun hasExplicitSelection(): Boolean =
        intent.getBooleanExtra(EXTRA_DEMO, false) ||
            !intent.getStringArrayExtra(EXTRA_URIS).isNullOrEmpty() ||
            intent.getStringExtra(EXTRA_URI) != null ||
            (intent.action == Intent.ACTION_VIEW && intent.data != null) ||
            intent.hasExtra(EXTRA_START_MS) ||
            intent.hasExtra(EXTRA_CLIP)

    private fun requestedEntries(): Pair<List<MediaEntry>, Int> {
        if (intent.getBooleanExtra(EXTRA_DEMO, false)) {
            val demo = MediaEntry.demoEntries()
            return demo to intent.getIntExtra(EXTRA_DEMO_CLIP, 0).coerceIn(0, demo.lastIndex)
        }
        val uris = intent.getStringArrayExtra(EXTRA_URIS)
        if (!uris.isNullOrEmpty()) {
            val list = Player4MediaPolicy.decodeQueue(
                uris = uris,
                titles = intent.getStringArrayExtra(EXTRA_TITLES),
                descriptions = intent.getStringArrayExtra(EXTRA_DESCRIPTIONS),
                durations = intent.getLongArrayExtra(EXTRA_DURATIONS),
                widths = intent.getIntArrayExtra(EXTRA_WIDTHS),
                heights = intent.getIntArrayExtra(EXTRA_HEIGHTS),
                buckets = intent.getStringArrayExtra(EXTRA_BUCKETS),
                subtitleUris = intent.getStringArrayExtra(EXTRA_SUBTITLES),
                subtitleMimes = intent.getStringArrayExtra(EXTRA_SUBTITLE_MIMES),
            )
            return list to intent.getIntExtra(EXTRA_INDEX, 0)
        }
        val single = intent.getStringExtra(EXTRA_URI)?.let(android.net.Uri::parse)
            ?: intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }
        if (single != null) {
            val entry = MediaEntry.ofUri(this, single, intent.getStringExtra(EXTRA_TITLE))
            return listOf(entry) to 0
        }
        val library = runCatching { com.skplayer.app.data.VideoRepository.loadVideos(this) }.getOrNull()
        if (!library.isNullOrEmpty()) {
            val sidecars = com.skplayer.app.data.SubtitleSidecars.load(this)
            val list = library.map { MediaEntry.of(it, sidecars.sidecarFor(it)) }
            return list to intent.getIntExtra(EXTRA_CLIP, 0).coerceIn(0, list.lastIndex)
        }
        return MediaEntry.demoEntries() to intent.getIntExtra(EXTRA_CLIP, 0)
    }

    override fun onDestroy() {
        ActivePlaybackSession.release(sessionHandle)
        prefsUnsubscribe?.invoke()
        prefsUnsubscribe = null
        audioDeviceCallback?.let { cb ->
            val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            runCatching { audioMgr?.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
        noisyReceiver?.let { runCatching { unregisterReceiver(it) } }
        noisyReceiver = null
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }
        pipReceiver = null
        debugReceiver?.let { runCatching { unregisterReceiver(it) } }
        debugReceiver = null
        if (previewSessionActive.value) {
            previewSessionActive.value = false
            activePreviewStyleId.value = null
            Player4Palette.apply(applicationContext, previewStyleId = null, allowPreview = false)
        }
        val holder = engineHolder
        // Detach always; release only when this screen owns the engine. With background audio on,
        // releasing would stop the playback the service is keeping alive.
        if (holder != null) runCatching { state?.detach() } else runCatching { state?.release() }
        runCatching {
            backend?.externalFailure = null
            backend?.externalRecoveryNotice = null
        }
        if (holder != null) {
            holder.detach(ownerKey)
            // Background audio keeps the engine and the notification alive after this screen goes
            // away; the notification's Stop action is what releases them. Without background
            // audio there is nothing to keep, so the engine is released here.
            // Background audio keeps the engine alive only while its notification service is
            // actually running. When the user stops background playback (or the service never
            // started because notifications were denied) this screen must release the engine.
            val backgroundAlive = com.skplayer.app.playback.BackgroundPlayback.isEnabled(applicationContext) &&
                Player4NotificationService.running
            if (!backgroundAlive) {
                runCatching { holder.release() }
            }
        } else {
            // G6-12: state.release() already released this engine; releasing the backend wrapper
            // again was a second release on the same ExoPlayer.
            if (state == null) runCatching { backend?.release() }
        }
        state = null
        backend = null
        super.onDestroy()
    }

    // ---- Picture-in-Picture -------------------------------------------------------

    private fun pipParams(autoEnter: Boolean? = null): PictureInPictureParams {
        val st = state
        val playing = st?.isPlaying == true
        val stepS = st?.seekStepS ?: Behaviour.SEEK_STEP_S
        val rewindIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(ACTION_PIP_REWIND).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            0,
            Intent(ACTION_PIP_TOGGLE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val forwardIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(ACTION_PIP_FORWARD).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Android displays RemoteActions horizontally; placing Play/Pause at the center of
        // [Rewind, Play/Pause, Forward] prioritizes Play/Pause while respecting Android's native
        // PiP action layout rules.
        val actions = listOf(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_rew),
                "Rewind ${stepS}s",
                "Rewind $stepS seconds",
                rewindIntent,
            ),
            RemoteAction(
                Icon.createWithResource(
                    this,
                    if (playing) android.R.drawable.ic_media_pause
                    else android.R.drawable.ic_media_play,
                ),
                if (playing) "Pause" else "Play",
                if (playing) "Pause playback" else "Resume playback",
                toggleIntent,
            ),
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_ff),
                "Forward ${stepS}s",
                "Forward $stepS seconds",
                forwardIntent,
            ),
        )
        return PictureInPictureParams.Builder()
            .setAspectRatio(pipAspectRatio())
            .setActions(actions)
            .apply {
                val rect = android.graphics.Rect()
                val view = st?.debugPlayerView
                if (view != null && view.getGlobalVisibleRect(rect) && rect.width() > 0 && rect.height() > 0) {
                    setSourceRectHint(rect)
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    if (autoEnter != null) setAutoEnterEnabled(autoEnter)
                    setSeamlessResizeEnabled(true)
                }
            }
            .build()
    }

    /**
     * G28-04: use the real media dimensions (clamped by the shared platform policy) instead of a
     * hard-coded 16:9, with 16:9 as the fallback when the dimensions are unknown.
     */
    private fun pipAspectRatio(): Rational {
        val st = state
        val entry = st?.clip
        val w = st?.videoWidth?.takeIf { it > 0 } ?: entry?.width ?: 0
        val h = st?.videoHeight?.takeIf { it > 0 } ?: entry?.height ?: 0
        val ratio = com.skplayer.app.ui.pipRatio(w, h)
        return if (ratio != null) Rational(ratio.first, ratio.second) else Rational(16, 9)
    }

    private fun enterPipNow() {
        if (previewSessionActive.value) {
            state?.showToast("Picture-in-Picture is disabled during style preview")
            return
        }
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val st = state ?: return
        // Android 12+ enters PiP through setAutoEnterEnabled (refreshed below); calling
        // enterPictureInPictureMode here as well would race that transition.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return
        if (PipPolicy.shouldEnter(
                inPlayer = true,
                isPlaying = st.isPlaying,
                locked = st.locked,
                isPreviewSession = previewSessionActive.value,
            )
        ) {
            enterPipNow()
        }
    }

    /**
     * Keeps PiP auto-enter in step with the real playback state on Android 12+, so leaving the app
     * while paused or during a style preview does not open an empty/unauthorized PiP window.
     */
    private fun refreshAutoEnterPip(stateOverride: Player4State? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        // G13-01: callers pass the instance they are working with; the field is still null while
        // the first composition builds the state.
        val st = stateOverride ?: state ?: return
        runCatching {
            setPictureInPictureParams(
                pipParams(
                    autoEnter = PipPolicy.shouldEnter(
                        inPlayer = true,
                        isPlaying = st.isPlaying,
                        locked = st.locked,
                        isPreviewSession = previewSessionActive.value,
                    ),
                ),
            )
        }
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        val wasInPip = pipActive.value
        pipActive.value = isInPip
        state?.refreshAudioRouteSafety(notifyOnPause = false)
        if (isInPip) {
            state?.closeDrawer()
            state?.dismissDialog()
            // Never retain an unentitled free preview style inside PiP.
            if (previewSessionActive.value) {
                previewSessionActive.value = false
                activePreviewStyleId.value = null
                Player4Palette.apply(applicationContext, previewStyleId = null, allowPreview = false)
            }
            return
        }
        val action = PipLifecyclePolicy.classifyTransition(
            wasInPip = wasInPip,
            isInPip = isInPip,
            lifecycleAtLeastStarted = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED),
        )
        when (action) {
            PipExitAction.DISMISSED_BY_USER -> {
                // User dismissed/closed the PiP window: pause local playback and finish cleanly
                // so zero zombie activity, surface, or decoder resources leak (P1-PIP-01).
                state?.pauseForPipDismiss()
                if (!isFinishing && !isDestroyed) finish()
            }
            PipExitAction.EXPANDED_TO_FULLSCREEN -> {
                applyImmersiveFullscreen()
                state?.onExitedPipToFullscreen()
                refreshAutoEnterPip()
            }
            PipExitAction.NO_CHANGE -> {
                applyImmersiveFullscreen()
                state?.syncClockNow(force = true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveFullscreen()
        state?.syncClockNow(force = true)
        state?.wakeTicker()
        // Re-verify Play Billing entitlement whenever returning to an active player session.
        com.skplayer.app.monetization.Premium.refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyImmersiveFullscreen()
        state?.syncClockNow(force = true)
        state?.wakeTicker()
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        when (keyCode) {
            android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                if (state?.onHardwareVolumeKey(isVolumeUp = true) == true) return true
            }
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (state?.onHardwareVolumeKey(isVolumeUp = false) == true) return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        // Re-apply the effective palette, style, and shared settings in case theme, settings, or
        // Premium entitlement changed while the player was in the background or PiP.
        Player4Palette.apply(
            context = applicationContext,
            previewStyleId = activePreviewStyleId.value,
            allowPreview = previewSessionActive.value,
        )
        state?.syncPreferencesFromStore()
        state?.refreshExternalAudioOutput(notifyOnPause = false)
        state?.syncSystemVolume()
        prefsUnsubscribe?.invoke()
        prefsUnsubscribe = if (!previewSessionActive.value) {
            Player4Prefs(applicationContext).observeSharedSettings {
                runOnUiThread { state?.syncPreferencesFromStore() }
            }
        } else {
            null
        }
        // Observe live wired headphone / Bluetooth connections so Volume Boost never runs silently
        // into ear-worn devices.
        val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        if (audioMgr != null) {
            val cb = object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    runOnUiThread { state?.refreshAudioRouteSafety(notifyOnPause = true) }
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    runOnUiThread { state?.refreshAudioRouteSafety(notifyOnPause = false) }
                }
            }
            audioDeviceCallback = cb
            runCatching { audioMgr.registerAudioDeviceCallback(cb, null) }
        }
        val noisy = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    runOnUiThread { state?.refreshAudioRouteSafety(notifyOnPause = true) }
                }
            }
        }
        noisyReceiver = noisy
        runCatching {
            ContextCompat.registerReceiver(
                this,
                noisy,
                IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val st = state ?: return
                when (intent.action) {
                    ACTION_PIP_TOGGLE -> {
                        if (st.isPlaying) st.pause() else st.play()
                        if (pipActive.value) runCatching { setPictureInPictureParams(pipParams()) }
                    }
                    ACTION_PIP_REWIND -> {
                        st.seekBy(-st.seekStepS)
                    }
                    ACTION_PIP_FORWARD -> {
                        st.seekBy(st.seekStepS)
                    }
                }
            }
        }
        pipReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_TOGGLE)
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_FORWARD)
        }
        ContextCompat.registerReceiver(
            this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED,
        )

    }

    override fun onStop() {
        super.onStop()
        prefsUnsubscribe?.invoke()
        prefsUnsubscribe = null
        audioDeviceCallback?.let { cb ->
            val audioMgr = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
            runCatching { audioMgr?.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
        noisyReceiver?.let { runCatching { unregisterReceiver(it) } }
        noisyReceiver = null
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }
        pipReceiver = null
        // Preview isolation: leaving to background closes any transient demo style preview cleanly
        // so a free user never retains a Premium style across background/recents transitions.
        if (PreviewSessionPolicy.shouldClosePreviewOnStop(
                isPreviewSession = previewSessionActive.value,
                isChangingConfigurations = isChangingConfigurations,
            )
        ) {
            previewSessionActive.value = false
            activePreviewStyleId.value = null
            Player4Palette.apply(applicationContext, previewStyleId = null, allowPreview = false)
            finish()
        }
        // Local review L-01: the old line released the engine whenever the screen stopped and
        // was not in PiP — that also killed playback while the user was only on the launcher.
        // The engine goes only when this screen owns it; a process-owned engine (background
        // audio) must keep playing, exactly like the shipped player.
        // Playback keeps running while the process lives, which is what the user sees when a
        // clip finishes in the background (verified: position advanced 17546 -> 31657 ms over
        // ~6 s on the launcher). Only destroying the screen stops the engine.
    }


}
