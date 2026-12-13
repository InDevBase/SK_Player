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

        // The production engine; Player4State opens the clip on it through `open()`.
        val engine = Media3Backend(applicationContext)
        backend = engine

        setContent {
            SKPlayerTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val playerState = remember {
                    Player4State(context = applicationContext, scope = scope, backend = engine)
                        .also { it.applyPreferences(); it.open(clip) }
                }
                state = playerState

                BackHandler { if (playerState.locked) playerState.showUnlockHint() else exitToLibrary() }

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
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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
        runCatching { state?.release() }
        runCatching { backend?.release() }
        state = null
        backend = null
        super.onDestroy()
    }

    // ---- Picture-in-Picture -------------------------------------------------------

    private fun pipParams(): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(Rational(16, 9))
        .apply {
            if (Build.VERSION.SDK_INT >= 33) {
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
                            Icon.createWithResource(this@Player4Activity, android.R.drawable.ic_media_play),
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
        if (!isInPictureInPictureMode) state?.release()
    }
}
