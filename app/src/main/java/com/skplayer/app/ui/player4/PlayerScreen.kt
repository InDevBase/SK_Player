@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.res.Configuration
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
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
 * ONE [Player4State] owner, and ONE [PlayerDialogs] / [DrawerOverlay] sheet host while switching
 * presentation chrome seamlessly across all three owner-approved styles:
 * - [PlayerStyle.CINEMATIC_MINIMAL] (Free & Default)
 * - [PlayerStyle.PREMIUM_MODERN] (Premium)
 * - [PlayerStyle.POWER_PLAYER] (Premium)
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
    // Actual bottom dock height fallback for first-frame subtitle padding before measurement.
    val chromeHeight = 104.dp + if (landscape) 14.dp else 18.dp

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = LocalDensity.current
    val chromePx = with(density) { (chromeHeight + systemBarPaddingDp[3].dp).toPx() }
    val subSidePx = with(density) { MX.SubtitleSideInset.toPx().toInt() }
    val subClearancePx = with(density) { 8.dp.toPx() }
    val screenHeightPx = with(density) {
        configuration.screenHeightDp.dp.toPx().coerceAtLeast(1f)
    }
    val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (PipPolicy.chromeVisible(state.chromeVisible, state.locked, pipActive)) 1f else 0f,
        animationSpec = tween(MX.HUD_FADE_MS),
        label = "chromeAlpha",
    )
    val chromeShowing = !pipActive && (state.chromeVisible || chromeAlpha > 0.01f)

    // Screen brightness is a window property, applied here and restored on dispose.
    val activity = context as? android.app.Activity
    LaunchedEffect(state.brightness, state.brightnessTouched) {
        if (!state.brightnessTouched) return@LaunchedEffect
        val target = state.brightness.coerceIn(0.02f, 1f)
        activity?.window?.let { w ->
            if (kotlin.math.abs(w.attributes.screenBrightness - target) >= 0.01f) {
                w.attributes = w.attributes.apply { screenBrightness = target }
                // Android 11 (API 30) PhoneWindow.setAttributes() resets insetsFlags.behavior
                // unless BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE is re-asserted.
                androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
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

    val appliedSubStyle = remember { intArrayOf(-1) }
    val leftInset = systemBarPaddingDp[0].dp
    val statusInset = systemBarPaddingDp[1].dp
    val rightInset = systemBarPaddingDp[2].dp
    val navInset = systemBarPaddingDp[3].dp

    // In portrait mode for 16:9 horizontal videos, reserve upper unobstructed stage above the
    // lower control deck when chrome is shown, while keeping the exact same AndroidView node.
    val horizontalInPortrait = PlayerResponsivePolicy.isHorizontalVideoInPortrait(
        landscape = landscape,
        videoWidth = state.videoWidth,
        videoHeight = state.videoHeight,
    )
    val portraitDeckReserveBottom = when {
        !chromeShowing || !horizontalInPortrait -> 0.dp
        activeStyle == PlayerStyle.POWER_PLAYER -> 320.dp
        activeStyle == PlayerStyle.PREMIUM_MODERN -> 210.dp
        else -> 196.dp
    }
    val portraitDeckReserveTop = if (chromeShowing && horizontalInPortrait) statusInset + 56.dp else 0.dp

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        // ---- 1. Single shared Media3 video surface + zoom/pan ----
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = portraitDeckReserveTop, bottom = portraitDeckReserveBottom)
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
                    .graphicsLayer(
                        scaleX = state.zoomScale,
                        scaleY = state.zoomScale,
                        translationX = state.panX,
                        translationY = state.panY,
                        transformOrigin = TransformOrigin.Center,
                    ),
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
                            subtitleView?.setStyle(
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
                                )
                            )
                        }
                    },
                    update = { view ->
                        view.player = state.exo
                        view.resizeMode = when (state.zoomMode) {
                            ZoomMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            ZoomMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            ZoomMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            ZoomMode.FULL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                            ZoomMode.CUSTOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        view.subtitleView?.apply {
                            val styleKey = state.subtitleColorIndex * 10 + state.subtitleBackgroundIndex
                            if (appliedSubStyle[0] != styleKey) {
                                appliedSubStyle[0] = styleKey
                                setStyle(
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
                                    )
                                )
                            }
                            setFractionalTextSize(0.048f * state.subtitleSize)
                            val vh = if (state.videoHeightPx > 0f) state.videoHeightPx else screenHeightPx
                            val bottom = if (state.videoBottomPx > 0f) state.videoBottomPx else screenHeightPx
                            val navPx = with(density) { systemBarPaddingDp[3].dp.toPx() }
                            val raisePx = if (state.subtitleRaised) with(density) { 24.dp.toPx() } else 0f
                            val fraction = PlayerMath.subtitleBottomPaddingFraction(
                                chromeShowing = chromeShowing,
                                videoBottomPx = bottom,
                                measuredChromeTopPx = state.chromeTopPx,
                                fallbackChromeHeightPx = chromePx,
                                screenHeightPx = screenHeightPx,
                                navInsetPx = navPx,
                                clearancePx = subClearancePx,
                                raisePx = raisePx,
                                videoHeightPx = vh,
                            )
                            setBottomPaddingFraction(fraction)
                            setPadding(subSidePx, 0, subSidePx, 0)
                            if (kotlin.math.abs(state.subtitlePadFraction - fraction) > 0.0005f) {
                                state.subtitlePadFraction = fraction
                            }
                        }
                    },
                )
            }
        }

        // ---- 2. Single shared hit registry across all three presentation styles ----
        // Clear synchronously during composition BEFORE layout/onGloballyPositioned runs so
        // switching style/orientation/lock never wipes newly registered bounds post-layout.
        val hitRegistry = state.hitRegistry
        remember(landscape, state.pipSupported, state.locked, activeStyle) {
            hitRegistry.clear()
            state.chromeTopPx = 0f
            true
        }
        val chromeTapResolver: (androidx.compose.ui.geometry.Offset, Float, Float) -> Boolean =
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

        // ---- 3. Interchangeable Player Chrome (Minimal / Modern / Power) ----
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

        // ---- 4. Single unified gesture + touch surface ----
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(state, state.chromeVisible, scope, chromeTapResolver),
        )

        // ---- 5. Buffering indicator ----
        if (state.isBuffering && !pipActive) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = BrandCyan,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp),
                )
            }
        }

        // ---- 6. Gesture HUDs, Unlock Pill, Sheets & Toasts (strictly ABOVE playerGestures) ----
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

            state.toast?.let { message ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = navInset.coerceAtLeast(18.dp) + chromeHeight + 24.dp),
                ) { Pill(text = message) }
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BrandPanel.copy(alpha = 0.92f))
            .border(1.dp, Player4Palette.glassBorder, RoundedCornerShape(20.dp))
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
