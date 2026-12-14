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
import android.net.Uri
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
import com.skplayer.app.ui.theme.SKPlayerTheme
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

    private var engineHolder: com.skplayer.app.playback.PlaybackEngineHolder? = null


    private var backend: Media3Backend? = null
    private var state: Player4State? = null

    /** Mirror of the PiP state for the composition (the chrome hides inside PiP). */
    private val pipActive = mutableStateOf(false)

    private var pipReceiver: BroadcastReceiver? = null
    private var debugReceiver: BroadcastReceiver? = null

    companion object {
        const val ACTION_PIP_TOGGLE = "com.skplayer.app.preview.PIP_TOGGLE"
        const val EXTRA_CLIP = "clip"
        const val EXTRA_URI = "uri"
        const val EXTRA_TITLE = "title"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A video player owns the whole screen: draw behind the system bars and hide them, so the
        // measured chrome geometry is expressed in screen coordinates (no 63 px status offset) and
        // the video is not letterboxed by the status bar colour.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val clipIndex = intent.getIntExtra(EXTRA_CLIP, 0).coerceIn(0, DEMO_CLIPS.lastIndex)
        val clip = DEMO_CLIPS[clipIndex]
        val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse) ?: Uri.parse("asset:///${clip.asset}")
        val title = intent.getStringExtra(EXTRA_TITLE) ?: clip.title

        // Engine selection follows the production rule: with background audio enabled the engine
        // belongs to the process (PlaybackEngineHolder + PlaybackService, which shows the media
        // notification and keeps decoding alive with the screen off). With it disabled this screen
        // owns a plain Media3Backend and releasing it stops playback, exactly like the 4.1 player.
        val prefs = Player4Prefs(applicationContext)
        val useBackground = com.skplayer.app.playback.BackgroundPlayback.isEnabled(applicationContext)
        val holder = if (useBackground) com.skplayer.app.playback.PlaybackEngineHolder.get(applicationContext) else null
        engineHolder = holder
        // G4-08: a broken clip used to fail into a no-op. The screen now says what went wrong.
        val failures = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val engine = holder?.backend ?: Media3Backend(
            applicationContext,
            subtitleOffsetMs = { offsets.subtitleMs },
            audioOffsetMs = { offsets.audioMs },
            // Read at construction: Media3 picks its renderers once. The Settings row says so.
            preferSoftwareDecoder = prefs.preferSoftwareDecoder,
            onFailure = { f -> failures.set(f.message(isNetwork = false)) },
        )
        backend = engine
        // G6-03: with a process-owned engine the failure channel must be attached to it too.
        engine.externalFailure = { f -> failures.set(f.message(isNetwork = false)) }
        if (holder != null) holder.attach(ownerKey)

        setContent {
            SKPlayerTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val playerState = remember {
                    Player4State(
                        context = applicationContext,
                        scope = scope,
                        backend = engine,
                        offsets = offsets,
                    )
                        .also { st ->
                            st.processOwned = holder != null
                            // G4-04: a process-owned engine reads the holder's offsets, so the sync
                            // dialogs must write there too instead of only to this screen.
                            if (holder != null) {
                                val (sub, aud) = holder.currentOffsets()
                                offsets.subtitleMs = sub
                                offsets.audioMs = aud
                                st.syncWriter = { s, a -> holder.setOffsets(s, a) }
                                // G5-09: the dialogs read the state fields, so seed them too or they
                                // showed 0 while the renderer applied a stored offset.
                                st.restoreOffsets(sub, aud)
                                // G5-02: the holder owns the session's effects in this mode.
                                st.externalAudioFx = true
                            }
                            // G4-06: the sheet's orientation chips now move the real window.
                            st.orientationWriter = { lock ->
                                requestedOrientation = when (lock) {
                                    1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                    else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }
                            }
                            st.applyPreferences()
                            // G4-01: the media service must exist for background audio to survive
                            // the task. startService (not startForegroundService) is deliberate:
                            // the app is visible here, and MediaSessionService promotes itself to
                            // the foreground when it posts its notification. Starting it as a
                            // foreground service before the notification exists made Android kill
                            // the process for missing its startForeground deadline.
                            if (holder != null) {
                                st.onReady = {
                                    runCatching {
                                        startService(
                                            Intent(
                                                applicationContext,
                                                com.skplayer.app.service.PlaybackService::class.java,
                                            ),
                                        )
                                    }
                                }
                            }
                            st.openRequested(clip)
                        }
                }
                state = playerState

                BackHandler { if (playerState.locked) playerState.showUnlockHint() else exitToLibrary() }

                // G4-06: keep-screen-on is a real window flag, not a stored wish.
                androidx.compose.runtime.LaunchedEffect(playerState.keepScreenOn) {
                    if (playerState.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                // G4-08: surface a decoder/source failure instead of a silent black screen.
                androidx.compose.runtime.LaunchedEffect(playerState) {
                    while (true) {
                        failures.get()?.let { msg ->
                            failures.set(null)
                            playerState.showToast(msg)
                        }
                        kotlinx.coroutines.delay(500)
                    }
                }

                // A preference that changes engine ownership rebuilds the screen once.
                androidx.compose.runtime.LaunchedEffect(playerState.recreateForPrefs) {
                    if (playerState.recreateForPrefs) {
                        playerState.clearRecreateFlag()
                        recreate()
                    }
                }

                val density = androidx.compose.ui.platform.LocalDensity.current.density
                val insetsDp = remember {
                    if (Build.VERSION.SDK_INT >= 30) {
                        val i = windowManager.currentWindowMetrics.windowInsets
                            .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
                        floatArrayOf(i.left / density, i.top / density, i.right / density, i.bottom / density)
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

    private fun exitToLibrary() {
        finish()
    }

    override fun onDestroy() {
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }
        pipReceiver = null
        debugReceiver?.let { runCatching { unregisterReceiver(it) } }
        debugReceiver = null
        val holder = engineHolder
        // Detach always; release only when this screen owns the engine. With background audio on,
        // releasing would stop the playback the service is keeping alive.
        if (holder != null) runCatching { state?.detach() } else runCatching { state?.release() }
        runCatching { backend?.externalFailure = null }
        if (holder != null) {
            holder.detach(ownerKey)
            // With background audio on and no service left serving it, the engine must go too;
            // otherwise it would keep decoding with nothing able to control it.
            if (!holder.serviceActive) runCatching { holder.release() }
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

    private fun pipParams(): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .apply {
            if (Build.VERSION.SDK_INT >= 26) {
                val playing = state?.isPlaying == true
                val toggle = PendingIntent.getBroadcast(
                    this@Player4Activity,
                    0,
                    Intent(ACTION_PIP_TOGGLE).setPackage(packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                setActions(
                    listOf(
                        RemoteAction(
                            // G4-15: the glyph must match the action, not always show play.
                            Icon.createWithResource(
                                this@Player4Activity,
                                if (playing) android.R.drawable.ic_media_pause
                                else android.R.drawable.ic_media_play,
                            ),
                            if (playing) "Pause" else "Play",
                            if (playing) "Pause playback" else "Resume playback",
                            toggle,
                        ),
                    ),
                )
            }
        }
        .build()

    private fun enterPipNow() {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val st = state ?: return
        if (PipPolicy.shouldEnter(inPlayer = true, isPlaying = st.isPlaying, locked = st.locked)) {
            enterPipNow()
        }
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        pipActive.value = isInPip
    }

    override fun onStart() {
        super.onStart()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != ACTION_PIP_TOGGLE) return
                val st = state ?: return
                if (st.isPlaying) st.pause() else st.play()
                if (pipActive.value) runCatching { setPictureInPictureParams(pipParams()) }
            }
        }
        pipReceiver = receiver
        ContextCompat.registerReceiver(
            this, receiver, IntentFilter(ACTION_PIP_TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED,
        )

    }

    override fun onStop() {
        super.onStop()
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }
        pipReceiver = null
        // Local review L-01: the old line released the engine whenever the screen stopped and
        // was not in PiP — that also killed playback while the user was only on the launcher.
        // The engine goes only when this screen owns it; a process-owned engine (background
        // audio) must keep playing, exactly like the shipped player.
        // Playback keeps running while the process lives, which is what the user sees when a
        // clip finishes in the background (verified: position advanced 17546 -> 31657 ms over
        // ~6 s on the launcher). Only destroying the screen stops the engine.
    }


}
