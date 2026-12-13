package com.skplayer.demo42

import android.app.PictureInPictureParams
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * SK Player 4.2 playback prototype.
 *
 * Two screens only: the demo library (a launcher, not a redesign of the approved home
 * screen) and the player. Everything the task asks for happens in the player.
 *
 * Picture-in-Picture is real Android PiP: the activity declares `supportsPictureInPicture`,
 * enters PiP when the user leaves the player while it is playing, keeps audio and position,
 * and carries a play/pause action in the PiP window.
 */
class MainActivity : ComponentActivity() {

    companion object {
        /** True while the activity is in PiP; the composition uses it to stand the chrome down. */
        val inPip = mutableStateOf(false)
        private const val PIP_ACTION = "com.skplayer.demo42.PIP_ACTION"
    }

    /** System-bar insets in px, measured here and handed to the composition. */
    private val barInsets = mutableStateOf(intArrayOf(0, 0, 0, 0))

    /** PiP play/pause action forwards to the player through the debug bridge handler. */
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            DebugBridge.handler?.invoke("pip-toggle")
        }
    }

    private fun pipParams(): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= 33) {
            val toggle = PendingIntent.getBroadcast(
                this, 9,
                Intent(PIP_ACTION).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setActions(
                listOf(
                    RemoteAction(
                        Icon.createWithResource(this, android.R.drawable.ic_media_play),
                        "Play or pause", "Play or pause", toggle,
                    )
                )
            )
        }
        return builder.build()
    }

    /** Enter PiP when the user leaves the player (Home / recents), like any video app. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= 26 && DebugBridge.handler?.invoke("pip-wanted") == true) {
            enterPipSafely()
        }
    }

    fun enterPipSafely(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 26) enterPictureInPictureMode(pipParams()) else false
    }.getOrDefault(false)

    override fun onPictureInPictureModeChanged(isIn: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(isIn, config)
        inPip.value = isIn
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this, pipReceiver, IntentFilter(PIP_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        enableEdgeToEdge()
        window.decorView.setOnApplyWindowInsetsListener { v, insets ->
            val bars = WindowInsetsCompat.toWindowInsetsCompat(insets, v)
                .getInsets(WindowInsetsCompat.Type.systemBars())
            // Compose's own WindowInsets resolve to 0 here (the content view consumes
            // them), so the player takes these measured px instead: the chrome must never
            // sit under a visible system bar.
            val next = intArrayOf(bars.left, bars.top, bars.right, bars.bottom)
            if (!next.contentEquals(barInsets.value)) {
                v.post { barInsets.value = next }
            }
            v.onApplyWindowInsets(insets)
        }
        // The prototype opens straight into the player: that is the surface under review.
        // Back from the player shows the demo library.
        val startClip = intent?.getIntExtra("clip", 0) ?: 0
        setContent {
            val bars = barInsets.value
            val d = androidx.compose.ui.platform.LocalDensity.current.density
            val pad = floatArrayOf(bars[0] / d, bars[1] / d, bars[2] / d, bars[3] / d)
            SkDemoTheme { AppRoot(systemBarPaddingDp = pad, startClip = startClip) }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }
}

@Composable
private fun AppRoot(
    systemBarPaddingDp: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    startClip: Int = -1,
) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val scope = rememberCoroutineScope()
    val state = remember { PlayerState(context.applicationContext, scope) }
    val inPlayer = state.inPlayer
    val pip = MainActivity.inPip.value

    // Library -> player navigation. It used to be an empty default lambda: tapping a row
    // in the library after Back did nothing, which read as "the player stopped taking
    // touches". Both directions are wired here now.
    val openClip: (Int) -> Unit = { index ->
        DEMO_CLIPS.getOrNull(index)?.let { clip ->
            state.playQueueItem(index)
            state.inPlayer = true
        }
    }
    val exitPlayer: () -> Unit = { state.inPlayer = false }

    // deep link: open a clip straight from the launcher intent (also used by the audit)
    LaunchedEffect(startClip) {
        if (startClip in DEMO_CLIPS.indices) {
            state.playQueueItem(startClip)
            state.inPlayer = true
        }
    }

    // Stable system-bar insets, read straight from the window metrics. Compose's own
    // WindowInsets resolve to 0 in this host, and a chrome band that sits under the
    // navigation bar is both invisible to touch and wrong on a real phone.
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val windowInsetsDp = remember(activity) {
        val px = if (Build.VERSION.SDK_INT >= 30 && activity != null) {
            val i = activity.windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
            intArrayOf(i.left, i.top, i.right, i.bottom)
        } else intArrayOf(0, 0, 0, 0)
        floatArrayOf(px[0] / density, px[1] / density, px[2] / density, px[3] / density)
    }

    // debug bridge: lets the audit harness put the player into an exact state
    DisposableEffect(Unit) {
        DebugBridge.handler = { cmd ->
            when (cmd) {
                "pip" -> activity?.enterPipSafely() == true
                // asked by onUserLeaveHint: only when the player is on screen and playing
                "pip-wanted" -> PipPolicy.shouldEnter(inPlayer, state.isPlaying, state.locked)
                "pip-toggle" -> { state.togglePlay(); true }
                else -> state.handleDebug(cmd)
            }
        }
        val host = activity ?: context
        val receiver = registerDebugBridge(host)
        onDispose {
            DebugBridge.handler = null
            runCatching { host.unregisterReceiver(receiver) }
            state.release()
        }
    }

    // System Back: player -> library, library -> exit. Without this the whole activity
    // finished from the player, so the library was never reached by a back press.
    BackHandler(enabled = true) {
        if (state.inPlayer) {
            state.exo.pause()
            state.inPlayer = false
        } else {
            activity?.finish()
        }
    }

    // immersive while playing, normal chrome in the library; PiP keeps the player running
    LaunchedEffect(inPlayer, pip) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (inPlayer && !pip) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // settings that actually take effect
    LaunchedEffect(state.keepScreenOn, inPlayer) {
        val window = activity?.window ?: return@LaunchedEffect
        if (state.keepScreenOn && inPlayer) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    LaunchedEffect(state.orientationLock) {
        activity?.requestedOrientation = when (state.orientationLock) {
            1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // a distinct composition group for each screen: without it, the native PlayerView
    // composed after a navigation did not accept touches until the activity restarted
    if (inPlayer) {
        androidx.compose.runtime.key("player") {
            PlayerScreen(state = state, systemBarPaddingDp = windowInsetsDp, onExit = {
                state.exo.pause()
                exitPlayer()
            })
        }
    } else {
        androidx.compose.runtime.key("library") {
            DemoLibrary(onOpen = { clip -> openClip(DEMO_CLIPS.indexOf(clip)) })
        }
    }
}
