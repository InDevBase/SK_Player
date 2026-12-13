package com.skplayer.demo42

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * SK Player 4.2 playback prototype.
 *
 * Two screens only: the demo library (a launcher, not a redesign of the approved home
 * screen) and the player. Everything the task asks for happens in the player.
 */
class MainActivity : ComponentActivity() {

    /** System-bar insets in px, measured here and handed to the composition. */
    private val barInsets = androidx.compose.runtime.mutableStateOf(intArrayOf(0, 0, 0, 0))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
}

@Composable
private fun AppRoot(
    systemBarPaddingDp: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    startClip: Int = -1,
    onOpenClip: (Int) -> Unit = {},
    onExitPlayer: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val scope = rememberCoroutineScope()
    val state = remember { PlayerState(context.applicationContext, scope) }
    val inPlayer = state.inPlayer

    // Library -> player navigation. It used to be an empty default lambda: tapping a row
    // in the library after Back did nothing, which read as "the player stopped taking
    // touches". Both directions are wired here now.
    val openClip: (Int) -> Unit = { index ->
        DEMO_CLIPS.getOrNull(index)?.let { clip ->
            state.open(clip)
            state.inPlayer = true
        }
    }
    val exitPlayer: () -> Unit = { state.inPlayer = false }

    // deep link: open a clip straight from the launcher intent (also used by the audit)
    LaunchedEffect(startClip) {
        if (startClip in DEMO_CLIPS.indices) {
            state.open(DEMO_CLIPS[startClip])
            state.inPlayer = true
        }
    }

    // Stable system-bar insets, read straight from the window metrics. Compose's own
    // WindowInsets resolve to 0 in this host, and a chrome band that sits under the
    // navigation bar is both invisible to touch and wrong on a real phone.
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val windowInsetsDp = remember(activity) {
        val px = if (android.os.Build.VERSION.SDK_INT >= 30 && activity != null) {
            val i = activity.windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.systemBars())
            intArrayOf(i.left, i.top, i.right, i.bottom)
        } else intArrayOf(0, 0, 0, 0)
        floatArrayOf(px[0] / density, px[1] / density, px[2] / density, px[3] / density)
    }

    // debug bridge: lets the audit harness put the player into an exact state
    DisposableEffect(Unit) {
        DebugBridge.handler = { cmd -> state.handleDebug(cmd) }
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

    // immersive while playing, normal chrome in the library
    LaunchedEffect(inPlayer) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (inPlayer) {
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
