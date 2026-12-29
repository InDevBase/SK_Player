@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun Modifier.registerHit(
    hitRegistry: ChromeHitRegistry,
    id: ChromeActionId,
    slotKey: String = id.name,
): Modifier =
    this.onGloballyPositioned { coords ->
        val b = coords.boundsInRoot()
        hitRegistry.register(id, b.left, b.top, b.right, b.bottom, slotKey = slotKey)
    }

internal val TabularTimeStyle = TextStyle(
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
)

internal fun formatSpeedCompact(speed: Float): String {
    val clean = if (speed % 1f == 0f) speed.toInt().toString()
    else "%.2f".format(speed).trimEnd('0').trimEnd('.')
    return "${clean}×"
}

internal fun fitDisplayLabel(state: Player4State): String = when (state.zoomMode) {
    ZoomMode.CROP -> "Fill"
    ZoomMode.STRETCH -> "Stretch"
    ZoomMode.CUSTOM -> "${"%.1f".format(state.zoomScale)}×"
    else -> "Fit"
}

internal fun fitDisplayIcon(state: Player4State): ImageVector = when (state.zoomMode) {
    ZoomMode.CROP -> Icons.Rounded.CropFree
    ZoomMode.STRETCH -> Icons.Rounded.AspectRatio
    else -> Icons.Rounded.FitScreen
}

internal fun rewindIconFor(seconds: Int): ImageVector = when (SeekStepPresentation.iconKind(seconds)) {
    SeekStepIconKind.STEP_5 -> Icons.Rounded.Replay5
    SeekStepIconKind.STEP_10 -> Icons.Rounded.Replay10
    SeekStepIconKind.STEP_30 -> Icons.Rounded.Replay30
    SeekStepIconKind.GENERIC -> Icons.Rounded.FastRewind
}

internal fun forwardIconFor(seconds: Int): ImageVector = when (SeekStepPresentation.iconKind(seconds)) {
    SeekStepIconKind.STEP_5 -> Icons.Rounded.Forward5
    SeekStepIconKind.STEP_10 -> Icons.Rounded.Forward10
    SeekStepIconKind.STEP_30 -> Icons.Rounded.Forward30
    SeekStepIconKind.GENERIC -> Icons.Rounded.FastForward
}

@Composable
internal fun ChromeIconAction(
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
                role = Role.Button
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/**
 * Shared 48 dp precision timeline row with tabular numerals (`tnum`), TalkBack progress semantics,
 * and root-coordinate publishing for single-owner `PlayerGestures` `Mode.SEEK_ABS`.
 */
@Composable
internal fun SharedTimelineRow(
    state: Player4State,
    hitRegistry: ChromeHitRegistry,
    horizontalPadding: Dp = 4.dp,
    showFloatingBubble: Boolean = false,
) {
    val shownMs = if (state.seekPreviewMs >= 0) state.seekPreviewMs else state.positionMs
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showFloatingBubble && state.seekPreviewMs >= 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrandPanel.copy(alpha = 0.94f))
                        .border(1.dp, BrandCyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = Player4State.format(shownMs),
                        style = TabularTimeStyle,
                        color = BrandCyan,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
        // UX-12: Strictly 48 dp minimum touch row height for precision scrubbing.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = horizontalPadding)
                .onGloballyPositioned { c ->
                    state.seekRowTopPx = c.positionInRoot().y
                    state.seekRowHeightPx = c.size.height.toFloat()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .fillMaxHeight()
                    .registerHit(hitRegistry, ChromeActionId.TIME_ELAPSED)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Elapsed time"
                        onClick(label = "Toggle remaining time") { state.toggleRemaining(); true }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = if (state.showRemaining) "-" + Player4State.format((state.durationMs - shownMs).coerceAtLeast(0))
                    else Player4State.format(shownMs),
                    style = TabularTimeStyle,
                    color = BrandText,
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
                        role = Role.Button
                        contentDescription = "Total duration"
                        onClick(label = "Toggle remaining time") { state.toggleRemaining(); true }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = Player4State.format(state.durationMs),
                    style = TabularTimeStyle,
                    color = BrandText.copy(alpha = 0.86f),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Subtle non-intrusive badge displayed ONLY when a free user previews a Premium Player Style. */
@Composable
internal fun StylePreviewBadge(style: PlayerStyle) {
    if (!Player4Palette.isPreviewStyle) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(BrandCyan.copy(alpha = 0.22f))
            .border(1.dp, BrandCyan.copy(alpha = 0.70f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = "PREVIEW · ${style.shortName.uppercase()}",
            color = BrandCyan,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

/**
 * Shared style-adaptive gesture HUDs driven by the single [Player4State] gesture state:
 * - Cinematic Minimal: whisper-thin edge rails & sleek seek delta pill.
 * - Premium Modern: luminous frosted glass capsules & radial ripple.
 * - Professional Power Player: graduated tick-mark telemetry gauges & crisp timecode HUD.
 */
@Composable
internal fun PlayerGestureHuds(
    state: Player4State,
    landscape: Boolean,
    leftInset: Dp,
    topInset: Dp,
    rightInset: Dp,
    bottomInset: Dp,
    topBand: Dp,
) {
    val style = Player4Palette.activeStyle
    val hudLeftInset = leftInset.coerceAtLeast(16.dp)
    val hudRightInset = rightInset.coerceAtLeast(16.dp)

    state.hudBrightness?.let {
        if (!state.locked) {
            StyledVerticalHud(
                value = it,
                icon = Icons.Rounded.Brightness6,
                contentDescription = "Brightness",
                alignEnd = false,
                landscape = landscape,
                sideInset = hudLeftInset,
                style = style,
            )
        }
    }
    state.hudVolume?.let {
        if (!state.locked) {
            StyledVerticalHud(
                value = it,
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Volume",
                alignEnd = true,
                landscape = landscape,
                sideInset = hudRightInset,
                style = style,
            )
        }
    }
    if (state.seekPreviewMs >= 0) {
        StyledSeekHud(
            targetMs = state.seekPreviewMs,
            deltaSeconds = state.seekDeltaSeconds,
            durationMs = state.durationMs,
            landscape = landscape,
            statusInset = topInset,
            style = style,
        )
    }
    state.doubleTapFlash?.let { flash ->
        StyledDoubleTapFlash(flash, state.seekStepS, landscape, style)
    }
    if (state.holdSpeed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Pill(
                text = formatHoldSpeedLabel(state.premiumTools.hold),
                modifier = Modifier.padding(top = topInset + topBand + 16.dp),
            )
        }
    }
    state.hudZoom?.let { z ->
        if (!state.locked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Pill(
                    text = if (z <= 1.05f) "Fit" else "Zoom ${"%.1f".format(z)}×",
                    modifier = Modifier.padding(top = topInset + topBand + 16.dp),
                )
            }
        }
    }
    if (state.locked && state.unlockChipVisible) {
        StyledUnlockChip(
            onUnlock = { state.toggleLock() },
            navInset = bottomInset.coerceAtLeast(18.dp),
            leftInset = hudLeftInset,
            style = style,
        )
    }
}

@Composable
private fun StyledVerticalHud(
    value: Float,
    icon: ImageVector,
    contentDescription: String,
    alignEnd: Boolean,
    landscape: Boolean,
    sideInset: Dp,
    style: PlayerStyle,
) {
    val clamped = value.coerceIn(0f, 1f)
    val hudWidth = when (style) {
        PlayerStyle.CINEMATIC_MINIMAL -> 42.dp
        PlayerStyle.PREMIUM_MODERN -> 50.dp
        PlayerStyle.POWER_PLAYER -> 52.dp
    }
    val hudHeight = if (landscape) 168.dp else 188.dp
    val corner = when (style) {
        PlayerStyle.CINEMATIC_MINIMAL -> 21.dp
        PlayerStyle.PREMIUM_MODERN -> 25.dp
        PlayerStyle.POWER_PLAYER -> 10.dp
    }
    val bg = when (style) {
        PlayerStyle.CINEMATIC_MINIMAL -> BrandNavy.copy(alpha = 0.72f)
        PlayerStyle.PREMIUM_MODERN -> BrandPanel.copy(alpha = 0.84f)
        PlayerStyle.POWER_PLAYER -> BrandNavy.copy(alpha = 0.92f)
    }
    val border = when (style) {
        PlayerStyle.PREMIUM_MODERN -> BrandCyan.copy(alpha = 0.55f)
        else -> Player4Palette.glassBorder
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = sideInset)
                .width(hudWidth)
                .height(hudHeight)
                .clip(RoundedCornerShape(corner))
                .background(bg)
                .border(1.dp, border, RoundedCornerShape(corner))
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = BrandText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(8.dp))
            if (style == PlayerStyle.POWER_PLAYER) {
                // Graduated precision telemetry gauge (10 segments)
                val litCount = (clamped * 10f).toInt().coerceIn(0, 10)
                Column(
                    modifier = Modifier.weight(1f).width(14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
                ) {
                    for (seg in 10 downTo 1) {
                        val lit = seg <= litCount
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (lit) BrandCyan else Color.White.copy(alpha = 0.16f)),
                        )
                    }
                }
            } else {
                val trackW = if (style == PlayerStyle.CINEMATIC_MINIMAL) 3.5.dp else 6.dp
                Box(Modifier.weight(1f).width(trackW), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(trackW)))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(clamped)
                            .background(
                                if (style == PlayerStyle.PREMIUM_MODERN) {
                                    Brush.verticalGradient(listOf(BrandCyan, BrandBlue))
                                } else {
                                    Brush.verticalGradient(listOf(BrandCyan, BrandCyan))
                                },
                                RoundedCornerShape(trackW),
                            )
                            .align(Alignment.BottomCenter),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${(clamped * 100).toInt()}%",
                style = TabularTimeStyle,
                color = BrandText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StyledSeekHud(
    targetMs: Long,
    deltaSeconds: Float,
    durationMs: Long,
    landscape: Boolean,
    statusInset: Dp,
    style: PlayerStyle,
) {
    val corner = when (style) {
        PlayerStyle.PREMIUM_MODERN -> 22.dp
        PlayerStyle.POWER_PLAYER -> 10.dp
        PlayerStyle.CINEMATIC_MINIMAL -> 16.dp
    }
    val border = if (style == PlayerStyle.PREMIUM_MODERN) BrandCyan.copy(alpha = 0.50f) else Player4Palette.glassBorder
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .padding(top = statusInset + MX.topBand(landscape) + 16.dp)
                .clip(RoundedCornerShape(corner))
                .background(BrandPanel.copy(alpha = 0.90f))
                .border(1.dp, border, RoundedCornerShape(corner))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Player4State.format(targetMs),
                    style = TabularTimeStyle,
                    color = BrandText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "/ " + Player4State.format(durationMs),
                    style = TabularTimeStyle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
                if (deltaSeconds != 0f) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = (if (deltaSeconds > 0) "+" else "-") +
                            Player4State.format((kotlin.math.abs(deltaSeconds) * 1000).toLong()),
                        style = TabularTimeStyle,
                        color = BrandCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.width(168.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f))) {
                val frac = if (durationMs > 0) targetMs.toFloat() / durationMs else 0f
                Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(3.dp).background(BrandCyan))
            }
        }
    }
}

@Composable
private fun StyledDoubleTapFlash(
    flash: Player4State.DoubleTapFlash,
    seekStepS: Int,
    landscape: Boolean,
    style: PlayerStyle,
) {
    val alignment = when (flash.zone) {
        Zone.LEFT -> Alignment.CenterStart
        Zone.RIGHT -> Alignment.CenterEnd
        Zone.CENTRE -> Alignment.Center
    }
    val border = if (style == PlayerStyle.PREMIUM_MODERN) BrandCyan.copy(alpha = 0.65f) else Player4Palette.glassBorder
    Box(Modifier.fillMaxSize(), contentAlignment = alignment) {
        Box(
            Modifier
                .padding(horizontal = 28.dp)
                .size(if (landscape) 96.dp else 110.dp)
                .clip(CircleShape)
                .background(BrandPanel.copy(alpha = 0.84f))
                .border(1.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (flash.zone == Zone.LEFT) rewindIconFor(seekStepS) else forwardIconFor(seekStepS),
                    contentDescription = null,
                    tint = BrandText,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(flash.text, style = TabularTimeStyle, color = BrandCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Locked state unlock pill (UX-17: single merged TalkBack label "Unlock screen", >= 48 dp target).
 */
@Composable
private fun StyledUnlockChip(
    onUnlock: () -> Unit,
    navInset: Dp,
    leftInset: Dp,
    style: PlayerStyle,
) {
    val corner = if (style == PlayerStyle.POWER_PLAYER) 12.dp else 24.dp
    val label = if (style == PlayerStyle.PREMIUM_MODERN) "Unlock Screen" else "Unlock"
    Box(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = leftInset, bottom = navInset)
                .heightIn(min = 48.dp)
                .widthIn(min = 108.dp)
                .clip(RoundedCornerShape(corner))
                .background(BrandPanel.copy(alpha = 0.92f))
                .border(1.dp, BrandCyan.copy(alpha = 0.65f), RoundedCornerShape(corner))
                .clickable(role = Role.Button, onClick = onUnlock)
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = "Unlock screen"
                }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = BrandCyan,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                color = BrandText,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
