@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.res.Configuration
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

        // Measured hit registry: every visible chrome control publishes its exact root bounds via
        // onGloballyPositioned so visual layout and touch hit-testing can never drift apart across
        // orientations, DPIs, font scales, or display cutouts.
        val hitRegistry = remember { ChromeHitRegistry() }
        LaunchedEffect(landscape, state.pipSupported) {
            hitRegistry.clear()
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

        // ---- redesigned original SK Player cinematic chrome ----
        val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (PipPolicy.chromeVisible(state.chromeVisible, state.locked, pipActive)) 1f else 0f,
            animationSpec = tween(MX.HUD_FADE_MS),
            label = "chromeAlpha",
        )
        val leftInset = systemBarPaddingDp[0].dp
        val statusInset = systemBarPaddingDp[1].dp
        val rightInset = systemBarPaddingDp[2].dp
        val navInset = systemBarPaddingDp[3].dp

        if (chromeAlpha > 0.01f) {
            val topSafeStart = leftInset.coerceAtLeast(if (landscape) 12.dp else 6.dp)
            val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 12.dp else 6.dp)
            val topSafeTop = statusInset.coerceAtLeast(if (landscape) 8.dp else 10.dp)
            val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 16.dp else 8.dp)
            val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 16.dp else 8.dp)
            val bottomSafeBottom = navInset.coerceAtLeast(if (landscape) 12.dp else 18.dp)

            Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
                // Subtle cinematic vignette + smooth multi-stop top/bottom scrims so icons remain
                // crisp over bright scenes without hard boxy rectangles.
                Box(Modifier.fillMaxSize().background(Color(0x33040810)))
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topSafeTop + if (landscape) 80.dp else 88.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xCC050A12), Color(0x66050A12), Color.Transparent),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(bottomSafeBottom + if (landscape) 122.dp else 132.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0x70050A12), Color(0xE0050A12)),
                            ),
                        ),
                )

                // 1. Top Bar: Back + Title/Queue + Truthful Decoder Pill + Aspect (land) + PiP + More
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                        .onGloballyPositioned { c ->
                            state.topBandBottomPx = c.positionInRoot().y + c.size.height
                        },
                ) {
                    TopChromeBar(state, landscape, hitRegistry, onExit)
                }

                // 2. Center Cinematic Transport Deck: Prev · Rewind · Play/Pause · Forward · Next
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .padding(start = leftInset.coerceAtLeast(12.dp), end = rightInset.coerceAtLeast(12.dp)),
                ) {
                    CenterTransportDeck(state, landscape, hitRegistry)
                }

                // 3. Bottom Cinematic Dock: Precision Seek Timeline + 7-Action Quick Utility Bar
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                        .onGloballyPositioned { coords ->
                            state.chromeTopPx = coords.positionInRoot().y
                        },
                ) {
                    BottomChromeDock(state, landscape, hitRegistry)
                }
            }
        }

        // ---- gestures (single unified touch + gesture surface) ----
        Box(
            Modifier
                .fillMaxSize()
                .playerGestures(state, state.chromeVisible, scope, chromeTapResolver),
        )

        // ---- buffering indicator (PlayerView disables its own spinner) ----
        if (state.isBuffering && !pipActive) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    color = BrandCyan,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp),
                )
            }
        }

        if (!pipActive) {
            // ---- gesture feedback ----
            val hudLeftInset = leftInset.coerceAtLeast(16.dp)
            val hudRightInset = rightInset.coerceAtLeast(16.dp)
            val hudStatusInset = statusInset
            val hudNavInset = navInset
            state.hudVolume?.let { if (!state.locked) VolumeHud(it, landscape, hudLeftInset) }
            state.hudBrightness?.let { if (!state.locked) BrightnessHud(it, landscape, hudRightInset) }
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
                        modifier = Modifier.padding(top = hudStatusInset + topBand + 18.dp),
                    )
                }
            }
            state.hudZoom?.let { z ->
                if (!state.locked) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Pill(
                            text = if (z <= 1.05f) "Fit" else "Zoom ${"%.1f".format(z)}×",
                            modifier = Modifier.padding(top = hudStatusInset + topBand + 18.dp),
                        )
                    }
                }
            }
            if (state.locked && state.unlockChipVisible) {
                UnlockChip(
                    onUnlock = { state.toggleLock() },
                    navInset = hudNavInset.coerceAtLeast(18.dp),
                    leftInset = hudLeftInset,
                )
            }

            // ---- drawer + dialogs ----
            DrawerOverlay(state)
            PlayerDialogs(state)

            state.toast?.let { message ->
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = hudNavInset.coerceAtLeast(18.dp) + chromeHeight + 24.dp),
                ) { Pill(text = message) }
            }
        }
    }
}

private fun Modifier.registerHit(hitRegistry: ChromeHitRegistry, id: ChromeActionId): Modifier =
    this.onGloballyPositioned { coords ->
        val b = coords.boundsInRoot()
        hitRegistry.register(id, b.left, b.top, b.right, b.bottom)
    }

private val GlassFill = Color(0x780B1320)
private val GlassFillStrong = Color(0xB80B1320)
private val GlassBorder = Color(0x2EFFFFFF)

@Composable
private fun ChromeIconAction(
    id: ChromeActionId,
    label: String,
    icon: ImageVector,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
    tint: Color = BrandText,
    iconSize: Dp = 22.dp,
    width: Dp = 48.dp,
    height: Dp = 48.dp,
) {
    Box(
        Modifier
            .size(width.coerceAtLeast(48.dp), height.coerceAtLeast(48.dp))
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun TopChromeBar(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val topActions = PlayerChromePolicy.topActions(landscape = landscape, pipSupported = state.pipSupported)
    val decoderActive = state.decoderKind != DecoderInfo.Kind.UNKNOWN
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChromeIconAction(
            id = ChromeActionId.BACK,
            label = "Back",
            icon = Icons.Filled.ArrowBack,
            hitRegistry = hitRegistry,
            onClick = onExit,
            iconSize = 24.dp,
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 2.dp, end = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = state.clip.title,
                color = BrandText,
                fontSize = if (landscape) 15.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.entries.size > 1) {
                Text(
                    text = "${state.queueIndex + 1} / ${state.entries.size}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            topActions.forEach { act ->
                when (act) {
                    ChromeActionId.DECODER -> {
                        val badge = state.decoderBadgeText()
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .registerHit(hitRegistry, ChromeActionId.DECODER)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "Decoder ${state.decoderKind.label}"
                                    onClick(label = "Decoder") { state.showDialog(PlayerDialog.Decoder); true }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(GlassFill)
                                    .border(
                                        width = 1.dp,
                                        color = if (decoderActive) BrandCyan.copy(alpha = 0.65f) else GlassBorder,
                                        shape = RoundedCornerShape(15.dp),
                                    )
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = badge,
                                    color = if (decoderActive) BrandCyan else BrandText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp,
                                )
                            }
                        }
                    }
                    ChromeActionId.ASPECT_RATIO -> ChromeIconAction(
                        id = ChromeActionId.ASPECT_RATIO,
                        label = "Aspect ratio",
                        icon = Icons.Filled.AspectRatio,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.AspectRatio) },
                        tint = if (state.aspect != AspectOption.DEFAULT) BrandCyan else BrandText,
                    )
                    ChromeActionId.PIP -> ChromeIconAction(
                        id = ChromeActionId.PIP,
                        label = "Picture-in-Picture",
                        icon = Icons.Filled.PictureInPictureAlt,
                        hitRegistry = hitRegistry,
                        onClick = { state.enterPip() },
                    )
                    ChromeActionId.MORE -> ChromeIconAction(
                        id = ChromeActionId.MORE,
                        label = "More options",
                        icon = Icons.Filled.MoreVert,
                        hitRegistry = hitRegistry,
                        onClick = { state.openDrawer(null) },
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun CenterTransportDeck(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val hasQueueNav = state.entries.size > 1
    val gap = if (landscape) 22.dp else 12.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        CenterCircleButton(
            id = ChromeActionId.PREV,
            label = "Previous",
            icon = Icons.Filled.SkipPrevious,
            hitRegistry = hitRegistry,
            onClick = { state.previousClip() },
            tint = if (hasQueueNav) BrandText else BrandText.copy(alpha = 0.42f),
        )
        CenterCircleButton(
            id = ChromeActionId.REWIND,
            label = SeekStepPresentation.rewindLabel(state.seekStepS),
            icon = rewindIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(-state.seekStepS) },
        )
        // Elevated Play/Pause hero circle centered on screen
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(GlassFillStrong)
                .border(1.5.dp, BrandCyan.copy(alpha = 0.85f), CircleShape)
                .registerHit(hitRegistry, ChromeActionId.PLAY_PAUSE)
                .semantics(mergeDescendants = true) {
                    val label = if (state.isPlaying) "Pause" else "Play"
                    contentDescription = label
                    onClick(label = label) { state.togglePlay(); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = BrandText,
                modifier = Modifier.size(34.dp),
            )
        }
        CenterCircleButton(
            id = ChromeActionId.FORWARD,
            label = SeekStepPresentation.forwardLabel(state.seekStepS),
            icon = forwardIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(state.seekStepS) },
        )
        CenterCircleButton(
            id = ChromeActionId.NEXT,
            label = "Next",
            icon = Icons.Filled.SkipNext,
            hitRegistry = hitRegistry,
            onClick = { state.nextClip() },
            tint = if (hasQueueNav) BrandText else BrandText.copy(alpha = 0.42f),
        )
    }
}

@Composable
private fun CenterCircleButton(
    id: ChromeActionId,
    label: String,
    icon: ImageVector,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
    tint: Color = BrandText,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(GlassFill)
            .border(1.dp, GlassBorder, CircleShape)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun BottomChromeDock(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val speedLabel = formatSpeedCompact(state.speed)
    val audioLang = state.activeAudioLangShort()
    val subtitleActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val fitLabel = when (state.zoomMode) {
        ZoomMode.CROP -> "Fill"
        ZoomMode.STRETCH -> "Stretch"
        ZoomMode.CUSTOM -> "${"%.1f".format(state.zoomScale)}×"
        else -> "Fit"
    }
    val fitIcon = when (state.zoomMode) {
        ZoomMode.CROP -> Icons.Filled.CropFree
        ZoomMode.STRETCH -> Icons.Filled.AspectRatio
        else -> Icons.Filled.FitScreen
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Row 1: Precision Timeline
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = if (landscape) 4.dp else 6.dp)
                .onGloballyPositioned { c ->
                    state.seekRowTopPx = c.positionInRoot().y
                    state.seekRowHeightPx = c.size.height.toFloat()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shownMs = if (state.seekPreviewMs >= 0) state.seekPreviewMs else state.positionMs
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .fillMaxHeight()
                    .registerHit(hitRegistry, ChromeActionId.TIME_ELAPSED)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Elapsed time"
                        onClick(label = "Toggle remaining time") { state.toggleRemaining(); true }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = if (state.showRemaining) "-" + Player4State.format((state.durationMs - shownMs).coerceAtLeast(0))
                    else Player4State.format(shownMs),
                    color = BrandText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            SeekBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                bufferedMs = state.bufferedMs,
                previewMs = state.seekPreviewMs,
                onScrubStart = { state.onSeekStart() },
                onScrub = { state.onSeekMove(0f, it) },
                onScrubEnd = { state.onSeekEnd(it) },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .onGloballyPositioned { c ->
                        val b = c.boundsInRoot()
                        state.seekBarLeftPx = b.left
                        state.seekBarRightPx = b.right
                    },
            )
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .fillMaxHeight()
                    .registerHit(hitRegistry, ChromeActionId.TIME_TOTAL)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Total duration"
                        onClick(label = "Toggle remaining time") { state.toggleRemaining(); true }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = Player4State.format(state.durationMs),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Row 2: Evenly spaced 7-action utility bar (Lock, Speed, Audio, Subtitles, Queue, Fit/Fill, Rotate)
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (landscape) Arrangement.spacedBy(8.dp) else Arrangement.SpaceEvenly,
        ) {
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.LOCK,
                label = "Lock",
                contentDesc = if (state.locked) "Unlock screen" else "Lock screen",
                icon = if (state.locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                landscape = landscape,
                active = state.locked,
                hitRegistry = hitRegistry,
                onClick = { state.toggleLock() },
            )
            UtilityTextControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.SPEED,
                badge = speedLabel,
                label = "Speed",
                contentDesc = "Playback speed $speedLabel",
                landscape = landscape,
                active = kotlin.math.abs(state.speed - 1f) > 0.01f,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.Speed) },
            )
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.AUDIO,
                label = if (landscape && audioLang != null) "Audio · $audioLang" else "Audio",
                contentDesc = "Audio track",
                icon = Icons.Filled.Audiotrack,
                landscape = landscape,
                active = state.audioGroups.size > 1,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.AudioTrack) },
            )
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.SUBTITLE,
                label = if (landscape) "Subtitles" else "Subs",
                contentDesc = "Subtitle track",
                icon = Icons.Filled.Subtitles,
                landscape = landscape,
                active = subtitleActive,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
            )
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.PLAYLIST,
                label = if (landscape) "Playlist" else "Queue",
                contentDesc = "Playlist",
                icon = Icons.Filled.PlaylistPlay,
                landscape = landscape,
                active = false,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.Queue) },
            )
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.FIT_FILL,
                label = fitLabel,
                contentDesc = "Display mode $fitLabel",
                icon = fitIcon,
                landscape = landscape,
                active = state.zoomMode != ZoomMode.FIT,
                hitRegistry = hitRegistry,
                onClick = { state.cycleFitFillZoom() },
            )
            UtilityControl(
                modifier = Modifier.weight(1f),
                id = ChromeActionId.ROTATE,
                label = "Rotate",
                contentDesc = "Rotate screen",
                icon = Icons.Filled.ScreenRotation,
                landscape = landscape,
                active = false,
                hitRegistry = hitRegistry,
                onClick = { state.toggleManualOrientation(landscape) },
            )
        }
    }
}

@Composable
private fun UtilityControl(
    modifier: Modifier,
    id: ChromeActionId,
    label: String,
    contentDesc: String,
    icon: ImageVector,
    landscape: Boolean,
    active: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText
    Box(
        modifier = modifier
            .height(52.dp)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (landscape) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(GlassFill)
                    .border(
                        width = 1.dp,
                        color = if (active) BrandCyan.copy(alpha = 0.55f) else GlassBorder,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (active) BrandCyan else TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun UtilityTextControl(
    modifier: Modifier,
    id: ChromeActionId,
    badge: String,
    label: String,
    contentDesc: String,
    landscape: Boolean,
    active: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText
    Box(
        modifier = modifier
            .height(52.dp)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (landscape) {
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(GlassFill)
                    .border(
                        width = 1.dp,
                        color = if (active) BrandCyan.copy(alpha = 0.55f) else GlassBorder,
                        shape = RoundedCornerShape(18.dp),
                    )
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = badge,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = badge,
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    color = if (active) BrandCyan else TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun formatSpeedCompact(speed: Float): String {
    val clean = if (speed % 1f == 0f) speed.toInt().toString()
    else "%.2f".format(speed).trimEnd('0').trimEnd('.')
    return "${clean}×"
}

@Composable
private fun VolumeHud(value: Float, landscape: Boolean, sideInset: Dp) = VerticalHud(
    value = value,
    icon = Icons.Filled.VolumeUp,
    contentDescription = "Volume",
    alignEnd = false,
    landscape = landscape,
    sideInset = sideInset,
)

@Composable
private fun BrightnessHud(value: Float, landscape: Boolean, sideInset: Dp) = VerticalHud(
    value = value,
    icon = Icons.Filled.Brightness6,
    contentDescription = "Brightness",
    alignEnd = true,
    landscape = landscape,
    sideInset = sideInset,
)

@Composable
private fun VerticalHud(
    value: Float,
    icon: ImageVector,
    contentDescription: String,
    alignEnd: Boolean,
    landscape: Boolean,
    sideInset: Dp,
) {
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = sideInset)
                .width(50.dp)
                .height(if (landscape) 168.dp else 184.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandPanel.copy(alpha = 0.88f))
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.weight(1f).width(5.dp).padding(top = 12.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(3.dp)))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(value.coerceIn(0f, 1f))
                        .background(BrandCyan, RoundedCornerShape(3.dp))
                        .align(Alignment.BottomCenter),
                )
            }
            Icon(icon, contentDescription = contentDescription, tint = BrandText, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).size(20.dp))
            Text(
                text = "${(value * 100).toInt()}%",
                color = BrandText,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 10.dp),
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
                .clip(RoundedCornerShape(14.dp))
                .background(BrandPanel.copy(alpha = 0.90f))
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Player4State.format(targetMs), color = BrandText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "/ " + Player4State.format(durationMs),
                    color = TextSecondary, fontSize = 12.sp,
                )
                if (deltaSeconds != 0f) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = (if (deltaSeconds > 0) "+" else "-") +
                            Player4State.format((kotlin.math.abs(deltaSeconds) * 1000).toLong()),
                        color = BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(164.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f))) {
                val frac = if (durationMs > 0) targetMs.toFloat() / durationMs else 0f
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(3.dp).background(BrandCyan))
            }
        }
    }
}

/** Double-tap feedback ripple and cumulative delta badge. */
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
                .padding(horizontal = 28.dp)
                .size(if (landscape) 96.dp else 112.dp)
                .clip(CircleShape)
                .background(BrandPanel.copy(alpha = 0.84f))
                .border(1.dp, GlassBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (flash.zone == Zone.LEFT) rewindIconFor(seekStepS) else forwardIconFor(seekStepS),
                    contentDescription = null, tint = BrandText, modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(flash.text, color = BrandCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Locked state: clean frosted Unlock pill at bottom-start, safely inside cutouts & nav inset. */
@Composable
private fun UnlockChip(onUnlock: () -> Unit, navInset: Dp, leftInset: Dp) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = leftInset, bottom = navInset)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(BrandPanel.copy(alpha = 0.90f))
                .border(1.dp, BrandCyan.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
        ) {
            IconButton(
                onClick = onUnlock,
                modifier = Modifier.height(48.dp).widthIn(min = 104.dp).padding(horizontal = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Filled.LockOpen,
                        contentDescription = "Unlock screen",
                        tint = BrandCyan,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Unlock",
                        color = BrandText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(BrandPanel.copy(alpha = 0.90f))
            .border(1.dp, GlassBorder, RoundedCornerShape(20.dp))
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
