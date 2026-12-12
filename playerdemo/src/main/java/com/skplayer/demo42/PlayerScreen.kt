package com.skplayer.demo42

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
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
    state: PlayerState,
    onExit: () -> Unit,
    systemBarPaddingDp: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val topBand = MX.topBand(landscape)
    val chromeHeight = MX.SeekRow + MX.Transport

    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val chromePx = with(density) { (chromeHeight + 4.dp).toPx() }

    // screen brightness is a window property, so it is applied here and not in the state
    val activity = context as? android.app.Activity
    LaunchedEffect(state.brightness) {
        activity?.window?.let { w ->
            w.attributes = w.attributes.apply { screenBrightness = state.brightness.coerceIn(0.02f, 1f) }
        }
    }

    // pause when the app leaves the foreground, like any player should
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) state.onPause()
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {

        // ---- video + zoom/pan ----
        Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
            val ratio = state.aspect.ratio
            Box(
                modifier = Modifier
                    .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize())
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
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            subtitleView?.setStyle(
                                CaptionStyleCompat(
                                    android.graphics.Color.WHITE,
                                    android.graphics.Color.TRANSPARENT,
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
                            setFractionalTextSize(0.048f * state.subtitleSize)
                            val h = view.height.coerceAtLeast(1)
                            setBottomPaddingFraction((chromePx / h).coerceIn(0f, 0.6f))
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
        val topPx = with(densityForTap) { topBand.toPx() }
        val overflowPx = with(densityForTap) { 40.dp.toPx() }
        val backPx = with(densityForTap) { 56.dp.toPx() }
        val navPx = with(densityForTap) { systemBarPaddingDp[3].dp.toPx() }
        val statusPx = with(densityForTap) { systemBarPaddingDp[1].dp.toPx() }
        val chromeTapResolver: (androidx.compose.ui.geometry.Offset, Float, Float) -> Boolean =
            { offset, wpx, hpx ->
                chromeTap(
                    state, offset.x, offset.y, wpx, hpx,
                    seekPx, transportPx, slotPx, lockPx, edgePx, clockPx,
                    topPx + statusPx, overflowPx, backPx, navPx, onExit,
                )
            }

        // ---- chrome ----
        // A plain alpha animation, not AnimatedVisibility: inside this Box the animated
        // content measured to zero height, so the bands drew (overflow) but their buttons
        // were never hit-testable. A graphicsLayer alpha keeps the same 220 ms fade.
        val chromeAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (state.chromeVisible && !state.locked) 1f else 0f,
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
    val statusInset = systemBarPaddingDp[1].dp
            val navInset = systemBarPaddingDp[3].dp
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
                Box(Modifier.align(Alignment.TopCenter).padding(top = statusInset)) {
                    TopBand(state, landscape, topBand, onExit)
                }
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = navInset)) {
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

        // ---- gesture feedback ----
        state.hudVolume?.let { if (!state.locked) VolumeHud(it, landscape) }
        state.hudBrightness?.let { if (!state.locked) BrightnessHud(it, landscape) }
        if (state.seekPreviewMs >= 0) {
            SeekHud(
                targetMs = state.seekPreviewMs,
                deltaSeconds = state.seekDeltaSeconds,
                durationMs = state.durationMs,
                landscape = landscape,
            )
        }
        state.doubleTapFlash?.let { flash -> DoubleTapFlashView(flash, landscape) }
        if (state.holdSpeed) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Pill(text = "2× speed", modifier = Modifier.padding(top = topBand + 16.dp))
            }
        }
        if (state.locked) UnlockChip { state.toggleLock() }

        // ---- drawer + dialogs ----
        DrawerOverlay(state)
        PlayerDialogs(state)

        // a content-sized toast: a full-screen overlay here would sit above the chrome
        // in the hit-test order and swallow transport taps
        state.toast?.let { message ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = chromeHeight + 24.dp)
            ) { Pill(text = message) }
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
) {
    // No IconButton here on purpose. On this platform a tap inside the band is delivered
    // to the gesture resolver (see ChromeTap.kt), and a second clickable on the same spot
    // made every toggle fire twice and cancel itself out. The box keeps the accessible
    // action for TalkBack via semantics; touch input goes through one resolver only.
    Box(
        Modifier
            .size(width, height)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = BrandText, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun TopBand(state: PlayerState, landscape: Boolean, height: Dp, onExit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(Brush.verticalGradient(listOf(ScrimTop, ScrimMid))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LabeledIcon("Back", 56.dp, 56.dp, onExit, Icons.Filled.ArrowBack)
        Text(
            text = state.clip.title,
            color = BrandText,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        LabeledIcon("Playlist", 48.dp, 48.dp, { state.showDialog(PlayerDialog.Queue) }, Icons.Filled.PlaylistPlay)
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Text(
                "HW", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(BrandPanel.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        if (landscape) {
            LabeledIcon("Subtitle", 48.dp, 48.dp, { state.showDialog(PlayerDialog.SubtitleTrack) }, Icons.Filled.Subtitles)
            LabeledIcon("Audio track", 48.dp, 48.dp, { state.showDialog(PlayerDialog.AudioTrack) }, Icons.Filled.VolumeUp)
        }
        LabeledIcon("More options", 40.dp, 48.dp, { state.openDrawer(null) }, Icons.Filled.MoreVert)
    }
}

@Composable
private fun BottomBand(state: PlayerState, landscape: Boolean, onExit: () -> Unit) {
    // Fixed 96 dp band (50 + 46) with both rows boxed explicitly: a Compose Column lets
    // a child report zero bounds when the parent is measured tight, and a zero-height
    // row still draws its icons but never receives a touch.
    Box(
        Modifier
            .fillMaxWidth()
            .height(MX.SeekRow + MX.Transport)
            .background(Brush.verticalGradient(listOf(ScrimMid, ScrimBottom)))
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(MX.SeekRow),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.showRemaining) "-" + PlayerState.format((state.durationMs - state.positionMs).coerceAtLeast(0))
                else PlayerState.format(if (state.seekPreviewMs >= 0) state.seekPreviewMs else state.positionMs),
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
                text = PlayerState.format(state.durationMs),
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
private fun TransportRow(state: PlayerState, landscape: Boolean, onExit: () -> Unit) {
    val slot = MX.slot(landscape)
    // One row for all six controls. The gaps are computed from the measured anchors:
    // lock 9.1 dp from the left, the trio centred on the screen (play at exactly 50 %),
    // and the seek pair 9.1 dp from the right. Different Rows inside a Box left the
    // centred group without a hit-testable box on this platform, even though it drew.
    BoxWithConstraints(Modifier.fillMaxWidth().height(MX.Transport)) {
        val w = maxWidth
        val trio = slot * 3
        val pair = MX.LockWidth * 2
        val leftGap = (w / 2 - trio / 2) - MX.Edge - MX.LockWidth
        val rightGap = (w - MX.Edge - pair) - (w / 2 + trio / 2)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(MX.Edge))
            LabeledIcon(
                if (state.locked) "Unlock screen" else "Lock screen",
                MX.LockWidth, MX.Transport, { android.util.Log.i("SKTAP", "lock"); state.toggleLock() },
                if (state.locked) Icons.Filled.LockOpen else Icons.Filled.Lock,
            )
            if (leftGap > 0.dp) Spacer(Modifier.width(leftGap))
            LabeledIcon("Previous", slot, MX.Transport, { state.seekTo(0) }, Icons.Filled.SkipPrevious)
            LabeledIcon(
                if (state.isPlaying) "Pause" else "Play",
                slot, MX.Transport, { android.util.Log.i("SKTAP", "play"); state.togglePlay() },
                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            )
            LabeledIcon("Next", slot, MX.Transport, { state.seekTo(state.durationMs) }, Icons.Filled.SkipNext)
            if (rightGap > 0.dp) Spacer(Modifier.width(rightGap))
            LabeledIcon("Rewind 10 seconds", MX.LockWidth, MX.Transport, { state.seekBy(-state.seekStepS) }, Icons.Filled.Replay10)
            LabeledIcon("Forward 10 seconds", MX.LockWidth, MX.Transport, { state.seekBy(state.seekStepS) }, Icons.Filled.Forward10)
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
                .background(BrandPanel.copy(alpha = 0.82f), RoundedCornerShape(10.dp)),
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
private fun SeekHud(targetMs: Long, deltaSeconds: Float, durationMs: Long, landscape: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .padding(top = MX.topBand(landscape) + 18.dp)
                .background(BrandPanel.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(PlayerState.format(targetMs), color = BrandText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "/ " + PlayerState.format(durationMs),
                    color = TextSecondary, fontSize = 12.sp,
                )
                if (deltaSeconds != 0f) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = (if (deltaSeconds > 0) "+" else "-") +
                            PlayerState.format((kotlin.math.abs(deltaSeconds) * 1000).toLong()),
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
private fun DoubleTapFlashView(flash: PlayerState.DoubleTapFlash, landscape: Boolean) {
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
                .background(BrandPanel.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (flash.zone == Zone.LEFT) Icons.Filled.Replay10 else Icons.Filled.Forward10,
                    contentDescription = null, tint = BrandText, modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(flash.text, color = BrandText, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun UnlockChip(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .padding(start = 24.dp)
                .size(48.dp)
                .background(BrandPanel.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
        ) {
            IconButton(onClick = onUnlock, modifier = Modifier.fillMaxSize()) {
                Icon(
                    Icons.Filled.LockOpen,
                    contentDescription = "Unlock screen",
                    tint = BrandText,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(BrandPanel.copy(alpha = 0.94f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = BrandText, fontSize = 13.sp)
    }
}
