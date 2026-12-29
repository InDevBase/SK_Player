@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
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
 * The playback surface.
 *
 * Layout follows the measured reference exactly (see [MX]): a 56 dp toolbar, then at the
 * bottom a 50 dp seek row over a 46 dp transport row whose six slots are
 * `lock | prev | play | next | seek- | seek+`, with play on the screen centre.
 * In landscape the toolbar is 48 dp and grows two extra actions, exactly like the
 * reference does.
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
    val topBand = MX.topBand(landscape)
    val chromeHeight = MX.SeekRow + MX.Transport

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    // no extra gap: MX's subtitle box ends exactly on the chrome edge (723 px with the
    // chrome up in landscape, 1542 px in portrait), so the reserved space is the bands
    // themselves and nothing else
    // reserved space = the two bands plus the navigation inset, so the subtitle bottom
    // lands on the chrome edge (MX: 1542 px in portrait, 702 px in landscape)
    val chromePx = with(density) { (chromeHeight + systemBarPaddingDp[3].dp).toPx() }
    // The padding fraction must use the display height, not the view's height at the
    // moment of the update: during the first layout frames the PlayerView is still short,
    // which clamped the fraction to 0.6 and parked the subtitle near the middle.
    val subSidePx = with(density) { MX.SubtitleSideInset.toPx().toInt() }
    val subOverlapPx = with(density) { 8.dp.toPx() }
    val screenHeightPx = with(density) {
        configuration.screenHeightDp.dp.toPx().coerceAtLeast(1f)
    }

    // screen brightness is a window property, so it is applied here and not in the state
    val activity = context as? android.app.Activity
    LaunchedEffect(state.brightness, state.brightnessTouched) {
        // G6-04: an untouched player must open at the system brightness, not at the 0.5 default
        // the window override used to force on every visit.
        if (!state.brightnessTouched) return@LaunchedEffect
        val target = state.brightness.coerceIn(0.02f, 1f)
        activity?.window?.let { w ->
            if (kotlin.math.abs(w.attributes.screenBrightness - target) >= 0.01f) {
                w.attributes = w.attributes.apply { screenBrightness = target }
                // Android 11 (API 30) PhoneWindow.setAttributes() resets insetsFlags.behavior
                // to BEHAVIOR_SHOW_BARS_BY_TOUCH, spawning nav_input_consumer and dropping the
                // next gesture unless BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE is re-asserted.
                androidx.core.view.WindowInsetsControllerCompat(w, w.decorView).systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
    // Audit G1-07: the window brightness override belongs to the player only. Leaving it set
    // dimmed the library at 50 % for the rest of the session.
    DisposableEffect(activity) {
        onDispose {
            activity?.window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    // Pause when the app leaves the foreground — except in background-audio mode, where the
    // whole point is that the process-owned engine keeps going (GLM G4-01). The screen saves its
    // position either way, so returning resumes where the user left off.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state.processOwned) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                // G20-03: onPause() itself skips a process-owned engine too.
                state.onPause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // G5-12: remembers the caption style actually applied, so the update lambda does not rebuild
    // it on every recomposition.
    val appliedSubStyle = androidx.compose.runtime.remember { intArrayOf(-1) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        // ---- video + zoom/pan ----
        Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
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
                    )
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            state.debugPlayerView = this
                            useController = false
                            // A native child view is dispatched before the Compose canvas,
                            // so a clickable PlayerView swallowed every tap meant for the
                            // chrome (play/lock/seek became dead after a relayout). Not
                            // clickable => touches fall through to the Compose layer.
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
                            // G4-03: the factory runs once, so a style picked in the dialog never
                            // reached a live caption. G5-12: only rebuild it when the choice
                            // really changed, not on every recomposition.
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
                            val h = view.height.coerceAtLeast(1)
                            // reserve exactly the pixels the bands cover under the video:
                            // the band top is measured at layout, so the subtitle bottom
                            // lands on the chrome edge in portrait and landscape alike
                            val vh = if (state.videoHeightPx > 0f) state.videoHeightPx else screenHeightPx
                            val bottom = if (state.videoBottomPx > 0f) state.videoBottomPx else screenHeightPx
                            // G5-06: with the chrome hidden the caption drops into the space the
                            // band freed, instead of staying parked at the stale measured edge.
                            // G8-04: both branches used to compute the same edge, so hiding the
                            // chrome never moved the caption. Hidden chrome keeps only the
                            // navigation inset as reserve.
                            val top = if (state.chromeVisible && state.chromeTopPx > 0f) state.chromeTopPx
                            else screenHeightPx - with(density) { systemBarPaddingDp[3].dp.toPx() }
                            // the reference's subtitle box ends 21 px inside the band
                            // (569-723 with the chrome up), so the reserve is 8 dp short
                            val raisePx = if (state.subtitleRaised) with(density) { 24.dp.toPx() } else 0f
                            val fraction = PlayerMath.subtitlePadFraction(bottom, top, subOverlapPx + raisePx, vh)
                            setBottomPaddingFraction(fraction)
                            // 36 dp side inset, measured in both orientations
                            setPadding(subSidePx, 0, subSidePx, 0)
                            // Only publish when it really moved: this update lambda runs on every
                            // recomposition and used to write snapshot state each time.
                            if (kotlin.math.abs(state.subtitlePadFraction - fraction) > 0.0005f) {
                                state.subtitlePadFraction = fraction
                            }
                        }
                    },
                )
            }
        }

        // Resolved once per composition, outside the pointer lambda, so the tap handler
        // needs no @Composable context. The rects include the system insets because the
        // bands are laid out inside them.
        val densityForTap = androidx.compose.ui.platform.LocalDensity.current
        val seekPx = with(densityForTap) { MX.SeekRow.toPx() }
        val transportPx = with(densityForTap) { MX.Transport.toPx() }
        val slotPx = with(densityForTap) { MX.slot(landscape).toPx() }
        val lockPx = with(densityForTap) { MX.LockWidth.toPx() }
        val edgePx = with(densityForTap) { MX.Edge.toPx() }
        val clockPx = with(densityForTap) { MX.ClockBox.toPx() }
        val seekInsetPx = with(densityForTap) { MX.SeekInset.toPx() }
        val actionPx = with(densityForTap) { MX.ToolbarAction.toPx() }
        val topPx = with(densityForTap) { topBand.toPx() }
        val overflowPx = with(densityForTap) { 48.dp.toPx() }   // the hit box, not the visual box
        val backPx = with(densityForTap) { 56.dp.toPx() }
        val leftInsetPx = with(densityForTap) { systemBarPaddingDp[0].dp.toPx() }
        val statusPx = with(densityForTap) { systemBarPaddingDp[1].dp.toPx() }
        val rightInsetPx = with(densityForTap) { systemBarPaddingDp[2].dp.toPx() }
        val navPx = with(densityForTap) { systemBarPaddingDp[3].dp.toPx() }
        // G4-09: publish the seek row's geometry so a drag that starts on the bar can scrub to the
        // finger instead of moving by the 60 s window the free-surface gesture uses.
        val chromeTapResolver: (androidx.compose.ui.geometry.Offset, Float, Float) -> Boolean =
            { offset, wpx, hpx ->
                // G8-05: the seek row is the top part of the band; the layout publisher below
                // must not disagree with this number.
                state.seekRowTopPx = hpx - navPx - seekPx - transportPx
                state.seekRowHeightPx = seekPx
                state.seekBarLeftPx = leftInsetPx + seekInsetPx + clockPx
                state.seekBarRightPx = wpx - rightInsetPx - seekInsetPx - clockPx
                chromeTap(
                    state, offset.x, offset.y, wpx, hpx,
                    seekPx, transportPx, slotPx, lockPx, edgePx, clockPx, seekInsetPx,
                    actionPx, overflowPx, backPx, topPx + statusPx, navPx,
                    seekButtonsVisible = !landscape || state.landscapeSeekButtons,
                    landscape = landscape,
                    onExit = onExit,
                    leftInsetPx = leftInsetPx,
                    rightInsetPx = rightInsetPx,
                )
            }

        // ---- chrome ----
        // A plain alpha animation, not AnimatedVisibility: inside this Box the animated
        // content measured to zero height, so the bands drew (overflow) but their buttons
        // were never hit-testable. A graphicsLayer alpha keeps the same 220 ms fade.
        val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (PipPolicy.chromeVisible(state.chromeVisible, state.locked, pipActive)) 1f else 0f,
            animationSpec = tween(MX.HUD_FADE_MS),
            label = "chromeAlpha",
        )
        if (chromeAlpha > 0.01f) {
            // Two independent anchors. A Column with a weighted spacer measured the
            // transport row at zero height inside AnimatedVisibility: the icons still
            // drew (overflow) but no touch reached them, which the audit caught as
            // zero-bounds accessibility nodes.
            // The bands live inside the system insets, exactly like the reference: when a
            // bar is visible the chrome moves up by that inset instead of hiding under it
            // (measured: MX's bands shift by 126 px between A01 and A03).
            val leftInset = systemBarPaddingDp[0].dp
            val statusInset = systemBarPaddingDp[1].dp
            val rightInset = systemBarPaddingDp[2].dp
            val navInset = systemBarPaddingDp[3].dp
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = leftInset, top = statusInset, end = rightInset)
                        // G9-04: the toolbar's own height, so the gesture layer can leave it alone.
                        .onGloballyPositioned { c ->
                            state.topBandBottomPx = c.positionInRoot().y + c.size.height
                        }
                ) {
                    TopBand(state, landscape, topBand, onExit)
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = leftInset, end = rightInset, bottom = navInset)
                        // measured, not derived from the insets: the subtitle reserves the
                        // space that is really covered, whatever the system bars report
                        .onGloballyPositioned { coords ->
                            state.chromeTopPx = coords.positionInRoot().y
                            // G5-07: publish the seek row here, at layout, not from the tap
                            // resolver - otherwise the first drag on the bar was still relative.
                            state.seekRowTopPx = coords.positionInRoot().y
                            state.seekRowHeightPx = seekPx
                            state.seekBarLeftPx = coords.positionInRoot().x + seekInsetPx + clockPx
                            state.seekBarRightPx = coords.positionInRoot().x + coords.size.width - seekInsetPx - clockPx
                        }
                ) {
                    BottomBand(state, landscape, onExit)
                }
            }
        }

        // ---- gestures (Compose, not a native view) ----
        // The gesture surface covers the video only. The bands own their own taps: when
        // it covered them, every tap was delivered twice (once to the resolver, once to
        // the button) and the toggles cancelled each other out.
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(state, state.chromeVisible, scope, chromeTapResolver)
        )

        // ---- buffering indicator (PlayerView disables its own spinner) ----
        if (state.isBuffering && !pipActive) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = BrandCyan,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(40.dp),
                )
            }
        }

        if (!pipActive) {
            // ---- gesture feedback ----
            val hudStatusInset = systemBarPaddingDp[1].dp
            val hudNavInset = systemBarPaddingDp[3].dp
            state.hudVolume?.let { if (!state.locked) VolumeHud(it, landscape) }
            state.hudBrightness?.let { if (!state.locked) BrightnessHud(it, landscape) }
            if (state.seekPreviewMs >= 0) {
                SeekHud(
                    targetMs = state.seekPreviewMs,
                    deltaSeconds = state.seekDeltaSeconds,
                    durationMs = state.durationMs,
                    landscape = landscape,
                    statusInset = hudStatusInset,
                )
            }
            state.doubleTapFlash?.let { flash -> DoubleTapFlashView(flash, state.seekStepS, landscape) }
            if (state.holdSpeed) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Pill(
                        text = formatHoldSpeedLabel(state.premiumTools.hold),
                        modifier = Modifier.padding(top = hudStatusInset + topBand + 16.dp),
                    )
                }
            }
            state.hudZoom?.let { z ->
                if (!state.locked) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Pill(
                            text = if (z <= 1.05f) "Fit" else "Zoom ${"%.1f".format(z)}×",
                            modifier = Modifier.padding(top = hudStatusInset + topBand + 16.dp),
                        )
                    }
                }
            }
            if (state.locked && state.unlockChipVisible) {
                UnlockChip({ state.toggleLock() }, navInset = hudNavInset)
            }

            // ---- drawer + dialogs ----
            DrawerOverlay(state)
            PlayerDialogs(state)

            // a content-sized toast: a full-screen overlay here would sit above the chrome
            // in the hit-test order and swallow transport taps
            state.toast?.let { message ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = hudNavInset + chromeHeight + 24.dp)
                ) { Pill(text = message) }
            }
        }
    }
}

/**
 * A button whose accessibility node is the touch target itself.
 *
 * `IconButton(modifier = Modifier.semantics { ... })` reports a zero-sized node on this
 * Compose version, which would leave TalkBack without a focus rectangle. Wrapping the
 * button in a sized Box that carries the semantics gives the node the real 56 x 46 /
 * 48 x 48 box, which is also what the geometry audit measures.
 */
@Composable
fun LabeledIcon(
    label: String,
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconSize: Dp = 24.dp,
    // the accessible/touch target is `width`; the icon may sit in a narrower visual box
    visualWidth: Dp = width,
) {
    // No IconButton here on purpose. On this platform a tap inside the band is delivered
    // to the gesture resolver (see ChromeTap.kt), and a second clickable on the same spot
    // made every toggle fire twice and cancel itself out. The box keeps the accessible
    // action for TalkBack via semantics; touch input goes through one resolver only.
    Box(
        Modifier
            // G9-02: `.size()` fixes the constraints, so a later heightIn could not grow the box.
            // The control itself is the 48 dp touch target.
            .size(width, height.coerceAtLeast(48.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(visualWidth, height), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = BrandText, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
private fun TopBand(state: Player4State, landscape: Boolean, height: Dp, onExit: () -> Unit) {
    val barActions = TopBarPolicy.actionsFor(landscape)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(listOf(Tokens.ScrimTop, Tokens.ScrimMid)))
    ) {
        // Visual boxes stay aligned with ChromeTap.kt hit regions via shared TopBarPolicy.
        val d = androidx.compose.ui.platform.LocalDensity.current
        val lay = with(d) { toolbarLayout(maxWidth.toPx(), 56.dp.toPx(), density, barActions.size) }
        val actionW = with(d) { lay.actionWidthPx.toDp() }
        val overflowHit = with(d) { lay.overflowHitWidthPx.toDp() }
        val overflowVisual = with(d) { lay.overflowVisualWidthPx.toDp() }
        Row(
            Modifier.fillMaxSize().padding(end = overflowVisual),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabeledIcon("Back", 56.dp, height, onExit, Icons.Filled.ArrowBack, MX.IconPrimary)
            Text(
                text = state.clip.title,
                color = BrandText,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            barActions.forEach { act ->
                when (act) {
                    TopBarAction.QUEUE -> LabeledIcon(
                        act.label, actionW, height,
                        { state.showDialog(PlayerDialog.Queue) }, Icons.Filled.PlaylistPlay, MX.IconSecondary,
                    )
                    TopBarAction.DECODER -> LabeledIcon(
                        act.label, actionW, height,
                        { state.showDialog(PlayerDialog.Decoder) }, Icons.Filled.Memory, MX.IconSecondary,
                    )
                    TopBarAction.SUBTITLE -> LabeledIcon(
                        act.label, actionW, height,
                        { state.showDialog(PlayerDialog.SubtitleTrack) }, Icons.Filled.Subtitles, MX.IconSecondary,
                    )
                    TopBarAction.AUDIO -> LabeledIcon(
                        act.label, actionW, height,
                        { state.showDialog(PlayerDialog.AudioTrack) }, Icons.Filled.VolumeUp, MX.IconSecondary,
                    )
                    TopBarAction.FIT_FILL -> LabeledIcon(
                        act.label, actionW, height,
                        { state.cycleFitFillZoom() },
                        when (state.zoomMode) {
                            ZoomMode.CROP -> Icons.Filled.CropFree
                            ZoomMode.STRETCH -> Icons.Filled.AspectRatio
                            else -> Icons.Filled.FitScreen
                        },
                        MX.IconSecondary,
                    )
                    TopBarAction.ROTATE -> LabeledIcon(
                        act.label, actionW, height,
                        { state.toggleManualOrientation(landscape) }, Icons.Filled.ScreenRotation, MX.IconSecondary,
                    )
                }
            }
        }
        // overflow: 48 dp hit box ending on the frame edge, 40 dp visual inside it
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .size(overflowHit, height)
                .semantics(mergeDescendants = true) {
                    contentDescription = "More options"
                    onClick(label = "More options") { state.openDrawer(null); true }
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.size(overflowVisual, height), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreVert, contentDescription = null, tint = BrandText, modifier = Modifier.size(MX.IconSecondary))
            }
        }
    }
}

@Composable
private fun BottomBand(state: Player4State, landscape: Boolean, onExit: () -> Unit) {
    // Fixed 96 dp band (50 + 46) with both rows boxed explicitly: a Compose Column lets
    // a child report zero bounds when the parent is measured tight, and a zero-height
    // row still draws its icons but never receives a touch.
    Box(
        Modifier
            .fillMaxWidth()
            .height(MX.SeekRow + MX.Transport)
            .background(Brush.verticalGradient(listOf(Tokens.ScrimMid, Tokens.ScrimBottom)))
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(MX.SeekRow)
                .padding(horizontal = MX.SeekInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shownMs = if (state.seekPreviewMs >= 0) state.seekPreviewMs else state.positionMs
            Text(
                text = if (state.showRemaining) "-" + Player4State.format((state.durationMs - shownMs).coerceAtLeast(0))
                else Player4State.format(shownMs),
                color = BrandText,
                fontSize = 12.sp,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(MX.ClockBox).padding(end = 6.dp),
            )
            SeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                bufferedMs = state.bufferedMs,
                previewMs = state.seekPreviewMs,
                onScrubStart = { state.onSeekStart() },
                onScrub = { state.onSeekMove(0f, it) },
                onScrubEnd = { state.onSeekEnd(it) },
                modifier = Modifier.weight(1f),
            )
            Text(
                text = Player4State.format(state.durationMs),
                color = BrandText,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.width(MX.ClockBox).padding(start = 6.dp),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(MX.Transport)
        ) {
            TransportRow(state, landscape, onExit)
        }
    }
}

@Composable
private fun TransportRow(state: Player4State, landscape: Boolean, onExit: () -> Unit) {
    val slot = MX.slot(landscape)
    val showSeekPair = !landscape || state.landscapeSeekButtons
    // One row for all six controls. The gaps are computed from the measured anchors:
    // lock 9.1 dp from the left, the trio centred on the screen (play at exactly 50 %),
    // and the seek pair 9.1 dp from the right. Different Rows inside a Box left the
    // centred group without a hit-testable box on this platform, even though it drew.
    BoxWithConstraints(Modifier.fillMaxWidth().height(MX.Transport)) {
        // Use the exact same geometry solver as chromeTap() so drawn controls and touch hit-boxes
        // always match on every width (320 dp narrow portrait through wide landscape).
        val g = TransportLayout.compute(
            width = maxWidth.value,
            slot = slot.value,
            lockW = MX.LockWidth.value,
            edge = MX.Edge.value,
            showSeekPair = showSeekPair,
        )
        val effSlot = g.slotW.dp
        val lockBtnW = g.lockBtnW.dp
        val seekBtnW = g.seekBtnW.dp
        val leftGap = g.leftGap.dp
        val rightGap = g.rightGap.dp
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(MX.Edge))
            LabeledIcon(
                if (state.locked) "Unlock screen" else "Lock screen",
                lockBtnW, MX.Transport, { TapLog.d("lock"); state.toggleLock() },
                if (state.locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
            )
            if (leftGap > 0.dp) Spacer(Modifier.width(leftGap))
            LabeledIcon("Previous", effSlot, MX.Transport, { state.previousClip() }, Icons.Filled.SkipPrevious, MX.IconPrimary)
            LabeledIcon(
                if (state.isPlaying) "Pause" else "Play",
                effSlot, MX.Transport, { TapLog.d("play"); state.togglePlay() },
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                MX.IconPlay,
            )
            LabeledIcon("Next", effSlot, MX.Transport, { state.nextClip() }, Icons.Filled.SkipNext)
            // MX's landscape row stops after `next`: no -10/+10 buttons. SK follows that
            // by default and keeps the pair available as an opt-in preference.
            if (showSeekPair) {
                if (rightGap > 0.dp) Spacer(Modifier.width(rightGap))
                LabeledIcon(
                    SeekStepPresentation.rewindLabel(state.seekStepS),
                    seekBtnW,
                    MX.Transport,
                    { state.seekBy(-state.seekStepS) },
                    rewindIconFor(state.seekStepS),
                )
                LabeledIcon(
                    SeekStepPresentation.forwardLabel(state.seekStepS),
                    seekBtnW,
                    MX.Transport,
                    { state.seekBy(state.seekStepS) },
                    forwardIconFor(state.seekStepS),
                )
            }
            Spacer(Modifier.width(MX.Edge))
        }
    }
}

@Composable
private fun TransportButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    width: Dp,
    onClick: () -> Unit,
) {
    LabeledIcon(label, width, MX.Transport, onClick, icon)
}

@Composable
private fun VolumeHud(value: Float, landscape: Boolean) = VerticalHud(
    value = value,
    icon = Icons.Filled.VolumeUp,
    contentDescription = "Volume",
    alignEnd = false,
    landscape = landscape,
)

@Composable
private fun BrightnessHud(value: Float, landscape: Boolean) = VerticalHud(
    value = value,
    icon = Icons.Filled.Brightness6,
    contentDescription = "Brightness",
    alignEnd = true,
    landscape = landscape,
)

/** The measured HUD: 47.6 x 182 dp at the screen edge, 4.6 dp bar, icon under it. */
@Composable
private fun VerticalHud(
    value: Float,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    alignEnd: Boolean,
    landscape: Boolean,
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = MX.HudInset)
                .width(MX.HudWidth)
                .height(MX.HudHeight)
                .background(BrandPanel.copy(alpha = Tokens.HudSurface), RoundedCornerShape(10.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).width(MX.HudBar).padding(top = 8.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxSize().background(TrackRest, RoundedCornerShape(3.dp)))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(value.coerceIn(0f, 1f))
                        .background(BrandCyan, RoundedCornerShape(3.dp))
                        .align(Alignment.BottomCenter)
                )
            }
            Icon(icon, contentDescription = contentDescription, tint = BrandText, modifier = Modifier.padding(8.dp).size(23.dp))
            Text(
                text = "${(value * 100).toInt()}%",
                color = BrandText, fontSize = 10.sp,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

/** Seek feedback: the target time, the delta and a thin line, top centre. */
@Composable
private fun SeekHud(
    targetMs: Long,
    deltaSeconds: Float,
    durationMs: Long,
    landscape: Boolean,
    statusInset: Dp = 0.dp,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .padding(top = statusInset + MX.topBand(landscape) + 18.dp)
                .background(BrandPanel.copy(alpha = Tokens.HudCard), RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Player4State.format(targetMs), color = BrandText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "/ " + Player4State.format(durationMs),
                    color = TextSecondary, fontSize = 12.sp,
                )
                if (deltaSeconds != 0f) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = (if (deltaSeconds > 0) "+" else "-") +
                            Player4State.format((kotlin.math.abs(deltaSeconds) * 1000).toLong()),
                        color = BrandCyan, fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(160.dp).height(2.dp).background(TrackRest)) {
                val frac = if (durationMs > 0) targetMs.toFloat() / durationMs else 0f
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(2.dp).background(BrandCyan))
            }
        }
    }
}

/** MX answers a double tap with a ripple and a label on the side that was tapped. */
@Composable
private fun DoubleTapFlashView(flash: Player4State.DoubleTapFlash, seekStepS: Int, landscape: Boolean) {
    val alignment = when (flash.zone) {
        Zone.LEFT -> Alignment.CenterStart
        Zone.RIGHT -> Alignment.CenterEnd
        Zone.CENTRE -> Alignment.Center
    }
    Box(Modifier.fillMaxSize(), contentAlignment = alignment) {
        Box(
            Modifier
                .padding(horizontal = 24.dp)
                .size(if (landscape) 96.dp else 120.dp)
                .background(BrandPanel.copy(alpha = Tokens.RippleDisc), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (flash.zone == Zone.LEFT) rewindIconFor(seekStepS) else forwardIconFor(seekStepS),
                    contentDescription = null, tint = BrandText, modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(flash.text, color = BrandText, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Locked state: one chip, in the same slot the lock button occupies in the transport row
 * (MX measures 24,833-173,954 in landscape). It used to sit at the left centre, 356 px
 * above the reference position.
 */
@Composable
private fun UnlockChip(onUnlock: () -> Unit, navInset: Dp) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navPx = with(density) { navInset.toPx() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = MX.Edge, bottom = navInset)
                // G6-10 / G9-02: coerceAtLeast(48.dp) inside size() so the 48 dp touch floor
                // actually takes effect (a trailing heightIn cannot override a fixed size).
                .size(MX.LockWidth, MX.Transport.coerceAtLeast(48.dp))
                .background(BrandPanel.copy(alpha = Tokens.UnlockChip), RoundedCornerShape(12.dp))
        ) {
            IconButton(onClick = onUnlock, modifier = Modifier.fillMaxSize()) {
                Icon(
                    Icons.Filled.LockOpen,
                    contentDescription = "Unlock screen",
                    tint = BrandText,
                    modifier = Modifier.size(MX.IconPrimary),
                )
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(BrandPanel.copy(alpha = Tokens.Toast), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = BrandText, fontSize = 13.sp)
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

private fun rewindIconFor(seconds: Int) = when (SeekStepPresentation.iconKind(seconds)) {
    SeekStepIconKind.STEP_5 -> Icons.Filled.Replay5
    SeekStepIconKind.STEP_10 -> Icons.Filled.Replay10
    SeekStepIconKind.STEP_30 -> Icons.Filled.Replay30
    SeekStepIconKind.GENERIC -> Icons.Filled.FastRewind
}

private fun forwardIconFor(seconds: Int) = when (SeekStepPresentation.iconKind(seconds)) {
    SeekStepIconKind.STEP_5 -> Icons.Filled.Forward5
    SeekStepIconKind.STEP_10 -> Icons.Filled.Forward10
    SeekStepIconKind.STEP_30 -> Icons.Filled.Forward30
    SeekStepIconKind.GENERIC -> Icons.Filled.FastForward
}
