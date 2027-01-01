@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView

/**
 * Unified SK Player 4.2 Playback Surface.
 *
 * Hosts ONE Media3 [PlayerView], ONE [ChromeHitRegistry], ONE [Modifier.playerGestures] surface,
 * ONE [Player4State] owner, and ONE [PlayerDialogs] / [DrawerOverlay] sheet host while isolating
 * video rendering, brightness window IPCs, chrome overlays, and 60–120 Hz gesture HUDs into
 * independent recomposition scopes for buttery, jank-free interaction across all three styles:
 * - [PlayerStyle.POWER_PLAYER] (Free & Default)
 * - [PlayerStyle.PREMIUM_MODERN] (Premium)
 * - [PlayerStyle.CINEMATIC_MINIMAL] (Premium)
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    state: Player4State,
    onExit: () -> Unit,
    systemBarPaddingDp: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    /** True while the activity is in Picture-in-Picture: the chrome must stand down. */
    pipActive: Boolean = false,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenWidthDp = configuration.screenWidthDp
    val activeStyle = Player4Palette.activeStyle
    val topBand = MX.topBand(landscape)
    val chromeHeight = 104.dp + if (landscape) 14.dp else 18.dp

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val chromePx = with(density) { (chromeHeight + systemBarPaddingDp[3].dp).toPx() }
    val subSidePx = with(density) { MX.SubtitleSideInset.toPx().toInt() }
    val subClearancePx = with(density) { 12.dp.toPx() }
    val configScreenHeightPx = with(density) {
        configuration.screenHeightDp.dp.toPx().coerceAtLeast(1f)
    }
    // R2-03: Measure the actual fullscreen root Box height in the SAME coordinate space as
    // `coords.positionInRoot().y` (unlike configuration.screenHeightDp which excludes system bars).
    var rootHeightPx by remember { mutableFloatStateOf(0f) }
    val screenHeightPx = if (rootHeightPx > 0f) rootHeightPx else configScreenHeightPx
    val navPx = with(density) { systemBarPaddingDp[3].dp.toPx() }

    val leftInset = systemBarPaddingDp[0].dp
    val statusInset = systemBarPaddingDp[1].dp
    val rightInset = systemBarPaddingDp[2].dp
    val navInset = systemBarPaddingDp[3].dp

    // Pause when leaving foreground unless process-owned background audio is active.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state.processOwned) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                state.onPause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // Isolated window-brightness side effect so brightness drags never recompose PlayerScreen.
    PlayerBrightnessEffect(state = state, activity = context as? android.app.Activity)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { size ->
                val h = size.height.toFloat()
                if (h > 0f && kotlin.math.abs(rootHeightPx - h) > 0.5f) {
                    rootHeightPx = h
                }
            },
    ) {

        // ---- 1. Isolated Media3 video stage (GPU draw-phase zoom/pan via lambda graphicsLayer) ----
        PlayerVideoStage(
            state = state,
        )

        // ---- 1.5. Dedicated un-zoomed Subtitle overlay strictly bounded ABOVE chrome (R2-03) ----
        PlayerSubtitleOverlay(
            state = state,
            pipActive = pipActive,
            fallbackChromePx = chromePx,
            screenHeightPx = screenHeightPx,
            leftInset = leftInset,
            topInset = statusInset,
            rightInset = rightInset,
            navPx = navPx,
            clearancePx = subClearancePx,
        )

        // ---- 2. Isolated chrome layer (all 3 styles) ----
        PlayerChromeHost(
            state = state,
            activeStyle = activeStyle,
            landscape = landscape,
            screenWidthDp = screenWidthDp,
            fontScale = density.fontScale,
            pipActive = pipActive,
            leftInset = leftInset,
            statusInset = statusInset,
            rightInset = rightInset,
            navInset = navInset,
            onExit = onExit,
        )

        // ---- 3. Single unified gesture + touch surface ----
        val hitRegistry = state.hitRegistry
        val chromeTapResolver: (androidx.compose.ui.geometry.Offset, Float, Float) -> Boolean =
            remember(state, hitRegistry, landscape, onExit) {
                { offset, _, _ ->
                    resolveChromeTap(
                        state = state,
                        x = offset.x,
                        y = offset.y,
                        hitRegistry = hitRegistry,
                        landscape = landscape,
                        onExit = onExit,
                    )
                }
            }
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(state, state.chromeVisible, scope, chromeTapResolver),
        )

        // ---- 4. Isolated buffering indicator ----
        PlayerBufferingIndicator(state = state, pipActive = pipActive)

        // ---- 5. Isolated Gesture HUDs, Unlock Pill, Sheets & Toasts (strictly ABOVE playerGestures) ----
        if (!pipActive) {
            PlayerGestureHuds(
                state = state,
                landscape = landscape,
                leftInset = leftInset,
                topInset = statusInset,
                rightInset = rightInset,
                bottomInset = navInset,
                topBand = topBand,
            )

            DrawerOverlay(state)
            PlayerDialogs(state)

            PlayerToastHost(
                state = state,
                bottomPadding = navInset.coerceAtLeast(18.dp) + chromeHeight + 24.dp,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * Isolated brightness window-attribute side effect. Throttles synchronous
 * `WindowManager.updateViewLayout` IPCs during continuous drags (`>= 32 ms` & `>= 0.015f` delta)
 * so vertical brightness swipes stay silky smooth without stalling the UI thread.
 */
@Composable
private fun PlayerBrightnessEffect(
    state: Player4State,
    activity: android.app.Activity?,
) {
    val lastAppliedAtMs = remember { longArrayOf(0L) }
    val lastAppliedVal = remember { floatArrayOf(-1f) }
    LaunchedEffect(state.brightness, state.brightnessTouched) {
        if (!state.brightnessTouched) return@LaunchedEffect
        val target = state.brightness.coerceIn(0.02f, 1f)
        val now = SystemClock.elapsedRealtime()
        val delta = kotlin.math.abs(lastAppliedVal[0] - target)
        if (lastAppliedVal[0] >= 0f && delta < 0.015f) return@LaunchedEffect
        val wait = 32L - (now - lastAppliedAtMs[0])
        if (wait > 0L) kotlinx.coroutines.delay(wait)
        activity?.window?.let { w ->
            if (kotlin.math.abs(w.attributes.screenBrightness - target) >= 0.01f) {
                w.attributes = w.attributes.apply { screenBrightness = target }
                // Android 11 (API 30) PhoneWindow.setAttributes() resets insetsFlags.behavior
                // unless BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE is re-asserted.
                androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            lastAppliedVal[0] = target
            lastAppliedAtMs[0] = SystemClock.elapsedRealtime()
        }
    }
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }
}

/**
 * Isolated Media3 video stage. Reads `zoomScale`, `panX`, and `panY` strictly inside the lambda
 * [graphicsLayer] draw phase so pinch-to-zoom and panning never recompose or trigger `AndroidView`
 * updates, and stays completely insulated from gesture HUD / scrub-preview recompositions.
 */
@OptIn(UnstableApi::class)
@Composable
private fun PlayerVideoStage(
    state: Player4State,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val ratio = state.aspect.ratio
        Box(
            modifier = Modifier
                .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize())
                .onGloballyPositioned { c ->
                    state.videoBottomPx = c.positionInRoot().y + c.size.height
                    state.videoHeightPx = c.size.height.toFloat()
                }
                .graphicsLayer {
                    scaleX = state.zoomScale
                    scaleY = state.zoomScale
                    translationX = state.panX
                    translationY = state.panY
                    transformOrigin = TransformOrigin.Center
                },
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        state.debugPlayerView = this
                        useController = false
                        isClickable = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        // R2-03: Subtitles render in sibling PlayerSubtitleOverlay outside video zoom/pan.
                        subtitleView?.visibility = android.view.View.GONE
                    }
                },
                update = { view ->
                    if (view.player !== state.exo) {
                        view.player = state.exo
                    }
                    val targetResize = when (state.zoomMode) {
                        ZoomMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        ZoomMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        ZoomMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        ZoomMode.FULL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                        ZoomMode.CUSTOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    if (view.resizeMode != targetResize) {
                        view.resizeMode = targetResize
                    }
                    if (view.subtitleView?.visibility != android.view.View.GONE) {
                        view.subtitleView?.visibility = android.view.View.GONE
                    }
                },
            )
        }
    }
}

/**
 * Dedicated un-zoomed SubtitleView overlay strictly constrained to the safe region ABOVE the
 * bottom chrome deck (`R2-03`).
 *
 * By bounding the SubtitleView's own layout height above `chromeTopPx`, ALL caption formats
 * (SRT, `mov_text`/Tx3g, WebVTT, ASS, multiline Tamil/English, accessibility font scales) stay
 * 100% readable above controls and never scale or drift under pinch-to-zoom (`1.0×..4.0×`).
 */
@OptIn(UnstableApi::class)
@Composable
private fun PlayerSubtitleOverlay(
    state: Player4State,
    pipActive: Boolean,
    fallbackChromePx: Float,
    screenHeightPx: Float,
    leftInset: Dp,
    topInset: Dp,
    rightInset: Dp,
    navPx: Float,
    clearancePx: Float,
) {
    val appliedSubStyle = remember { intArrayOf(-1) }
    val appliedTextSize = remember { floatArrayOf(-1f) }
    val appliedCues = remember { arrayOfNulls<List<androidx.media3.common.text.Cue>>(1) }
    val chromeShowing = PipPolicy.chromeVisible(state.chromeVisible, state.locked, pipActive)
    val density = LocalDensity.current
    val raisePx = if (state.subtitleRaised) with(density) { 28.dp.toPx() } else 0f
    val safeBottomPx = PlayerMath.subtitleSafeBottomInsetPx(
        chromeShowing = chromeShowing,
        measuredChromeTopPx = state.chromeTopPx,
        fallbackChromeHeightPx = fallbackChromePx,
        screenHeightPx = screenHeightPx,
        navInsetPx = navPx,
        clearancePx = clearancePx,
        raisePx = raisePx,
    )
    val safeBottomDp = with(density) { safeBottomPx.toDp() }
    val safeTopDp = if (chromeShowing && state.topBandBottomPx > 0f) {
        with(density) { (state.topBandBottomPx + clearancePx).toDp() }
    } else {
        topInset + 8.dp
    }
    val fraction = (safeBottomPx / screenHeightPx.coerceAtLeast(1f)).coerceIn(0f, 0.62f)
    if (kotlin.math.abs(state.subtitlePadFraction - fraction) > 0.0005f) {
        state.subtitlePadFraction = fraction
    }
    val cues = state.activeCues

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = leftInset.coerceAtLeast(16.dp),
                end = rightInset.coerceAtLeast(16.dp),
                top = safeTopDp,
                bottom = safeBottomDp,
            ),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                androidx.media3.ui.SubtitleView(ctx).apply {
                    isClickable = false
                    isFocusable = false
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    setApplyEmbeddedFontSizes(false)
                    setBottomPaddingFraction(0.03f)
                }
            },
            update = { view ->
                val styleKey = state.subtitleColorIndex * 10 + state.subtitleBackgroundIndex
                if (appliedSubStyle[0] != styleKey) {
                    appliedSubStyle[0] = styleKey
                    view.setStyle(
                        CaptionStyleCompat(
                            when (state.subtitleColorIndex) {
                                1 -> android.graphics.Color.YELLOW
                                2 -> android.graphics.Color.CYAN
                                else -> android.graphics.Color.WHITE
                            },
                            if (state.subtitleBackgroundIndex == 1) android.graphics.Color.BLACK
                            else android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                            CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                            android.graphics.Color.BLACK,
                            null,
                        ),
                    )
                }
                val fontScale = density.fontScale.coerceIn(1f, 1.5f)
                val targetTextSize = 0.052f * state.subtitleSize * fontScale
                if (kotlin.math.abs(appliedTextSize[0] - targetTextSize) > 0.0005f) {
                    appliedTextSize[0] = targetTextSize
                    view.setFractionalTextSize(targetTextSize)
                }
                if (appliedCues[0] != cues) {
                    appliedCues[0] = cues
                    view.setCues(cues)
                }
            },
        )
    }
}

@Composable
private fun PlayerChromeHost(
    state: Player4State,
    activeStyle: PlayerStyle,
    landscape: Boolean,
    screenWidthDp: Int,
    fontScale: Float,
    pipActive: Boolean,
    leftInset: Dp,
    statusInset: Dp,
    rightInset: Dp,
    navInset: Dp,
    onExit: () -> Unit,
) {
    val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (PipPolicy.chromeVisible(state.chromeVisible, state.locked, pipActive)) 1f else 0f,
        animationSpec = tween(MX.HUD_FADE_MS),
        label = "chromeAlpha",
    )
    val hitRegistry = state.hitRegistry
    remember(
        landscape,
        screenWidthDp,
        fontScale,
        state.pipSupported,
        state.locked,
        activeStyle,
        state.customization,
    ) {
        hitRegistry.clear()
        state.chromeTopPx = 0f
        true
    }
    if (chromeAlpha > 0.01f) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
            when (activeStyle) {
                PlayerStyle.CINEMATIC_MINIMAL -> CinematicMinimalChrome(
                    state = state,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                    leftInset = leftInset,
                    topInset = statusInset,
                    rightInset = rightInset,
                    bottomInset = navInset,
                    onExit = onExit,
                )
                PlayerStyle.PREMIUM_MODERN -> PremiumModernChrome(
                    state = state,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                    leftInset = leftInset,
                    topInset = statusInset,
                    rightInset = rightInset,
                    bottomInset = navInset,
                    onExit = onExit,
                )
                PlayerStyle.POWER_PLAYER -> PowerPlayerChrome(
                    state = state,
                    landscape = landscape,
                    screenWidthDp = screenWidthDp,
                    hitRegistry = hitRegistry,
                    leftInset = leftInset,
                    topInset = statusInset,
                    rightInset = rightInset,
                    bottomInset = navInset,
                    onExit = onExit,
                )
            }
        }
    }
}

@Composable
private fun PlayerBufferingIndicator(state: Player4State, pipActive: Boolean) {
    if (state.isBuffering && !pipActive) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = BrandCyan,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun PlayerToastHost(
    state: Player4State,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    state.toast?.let { message ->
        Box(modifier = modifier.padding(bottom = bottomPadding)) {
            Pill(text = message)
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BrandPanel.copy(alpha = 0.94f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, color = BrandText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

/** Formats the active hold-to-speed multiplier cleanly (e.g. 2.0 -> "2× speed", 1.25 -> "1.25× speed"). */
internal fun formatHoldSpeedLabel(speed: Float): String {
    val label = if (speed % 1f == 0f) speed.toInt().toString()
    else speed.toString().trimEnd('0').trimEnd('.')
    return "${label}× speed"
}

/** Pure mapping from user-selected seek step (5/10/15/30 s) to consistent icon kind and labels. */
internal enum class SeekStepIconKind { STEP_5, STEP_10, STEP_30, GENERIC }

internal object SeekStepPresentation {
    fun iconKind(seconds: Int): SeekStepIconKind = when (seconds) {
        5 -> SeekStepIconKind.STEP_5
        10 -> SeekStepIconKind.STEP_10
        30 -> SeekStepIconKind.STEP_30
        else -> SeekStepIconKind.GENERIC
    }

    fun rewindLabel(seconds: Int): String = "Rewind $seconds seconds"
    fun forwardLabel(seconds: Int): String = "Forward $seconds seconds"
}
