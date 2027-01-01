@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val BoostAmber = Color(0xFFFFB020)

internal fun Modifier.registerHit(
    hitRegistry: ChromeHitRegistry,
    id: ChromeActionId,
    slotKey: String = id.name,
): Modifier =
    this.onGloballyPositioned { coords ->
        val b = coords.boundsInRoot()
        hitRegistry.register(id, b.left, b.top, b.right, b.bottom, slotKey = slotKey)
    }

internal val ChromeTextShadow = Shadow(
    color = Color.Black.copy(alpha = 0.65f),
    offset = Offset(0f, 1.5f),
    blurRadius = 5f,
)

internal val TabularTimeStyle = TextStyle(
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
    shadow = ChromeTextShadow,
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
    slotKey: String = id.name,
) {
    Box(
        Modifier
            .size(width.coerceAtLeast(48.dp), height.coerceAtLeast(48.dp))
            .registerHit(hitRegistry, id, slotKey = slotKey)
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
 * Compact truthful status indicator pill (Audio language/channels or HW/SW Decoder).
 * Styled to match the active [PlayerStyle] and strictly controlled by
 * `PlayerCustomization.showStatusIndicators`.
 */
@Composable
internal fun StatusIndicatorChip(
    id: ChromeActionId,
    slotKey: String,
    text: String,
    contentDesc: String,
    accent: Boolean,
    style: PlayerStyle,
    hitRegistry: ChromeHitRegistry,
    warning: Boolean = false,
    onClick: () -> Unit,
) {
    val corner = when (style) {
        PlayerStyle.POWER_PLAYER -> 6.dp
        PlayerStyle.PREMIUM_MODERN -> 12.dp
        PlayerStyle.CINEMATIC_MINIMAL -> 8.dp
    }
    val shape = RoundedCornerShape(corner)
    val bg = when {
        warning -> BoostAmber.copy(alpha = 0.20f)
        accent && style == PlayerStyle.CINEMATIC_MINIMAL -> BrandCyan.copy(alpha = 0.14f)
        accent -> BrandCyan.copy(alpha = 0.20f)
        style == PlayerStyle.CINEMATIC_MINIMAL -> BrandText.copy(alpha = 0.08f)
        else -> BrandPanel.copy(alpha = 0.82f)
    }
    val border = when {
        warning -> BoostAmber.copy(alpha = 0.72f)
        accent -> BrandCyan.copy(alpha = 0.65f)
        style == PlayerStyle.CINEMATIC_MINIMAL -> Color.White.copy(alpha = 0.16f)
        else -> Player4Palette.glassBorder
    }
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .registerHit(hitRegistry, id, slotKey = slotKey)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .border(1.dp, border, shape)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                color = when {
                    warning -> BoostAmber
                    accent -> BrandCyan
                    else -> BrandText.copy(alpha = 0.92f)
                },
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.35.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * Approved Top Bar shared across all three Player Styles:
 * - Left: Back + Video title + compact truthful Audio & Decoder status indicators (when enabled)
 * - Right: Audio, Subtitle, Playlist, Settings buttons (zero duplicates, 48 dp touch targets)
 *
 * Adapts cleanly to single-row layout in landscape / tablets (`>= 600 dp`) and a spacious
 * two-row header in compact portrait phones so the video title never clips to 3 characters.
 */
@Composable
internal fun ApprovedTopBarContent(
    state: Player4State,
    style: PlayerStyle,
    landscape: Boolean,
    screenWidthDp: Int,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val fontScale = LocalDensity.current.fontScale
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val audioActive = state.selectedAudio != null && state.audioGroups.size > 1
    val showIndicators = state.customization.showStatusIndicators

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val usableWidthDp = maxWidth.value
        val wide = PlayerChromeLayoutPolicy.useSingleRowTopBar(
            usableWidthDp = usableWidthDp,
            showStatusIndicators = showIndicators,
            fontScale = fontScale,
        )
        val decoderChipText = buildString {
            append(state.decoderBadgeText())
            val h = minOf(state.videoWidth, state.videoHeight).takeIf { it > 0 }
            if (h != null && wide) {
                append(" · ")
                append(
                    when {
                        h >= 2160 -> "4K"
                        h >= 1440 -> "1440p"
                        h >= 1080 -> "1080p"
                        h >= 720 -> "720p"
                        else -> "${h}p"
                    }
                )
            }
        }

        if (wide) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChromeIconAction(
                    id = ChromeActionId.BACK,
                    label = "Back",
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    hitRegistry = hitRegistry,
                    onClick = onExit,
                    iconSize = 23.dp,
                )
                Column(
                    modifier = Modifier.weight(1f).padding(start = 2.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = state.clip.title,
                            color = BrandText,
                            fontSize = 15.5.sp,
                            fontWeight = if (style == PlayerStyle.POWER_PLAYER) FontWeight.Bold else FontWeight.SemiBold,
                            style = TextStyle(shadow = ChromeTextShadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        StylePreviewBadge(style)
                    }
                    if (showIndicators) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusIndicatorChip(
                                id = ChromeActionId.AUDIO,
                                slotKey = "TOP_STATUS_AUDIO",
                                text = state.activeAudioTelemetry(),
                                contentDesc = "Audio status ${state.activeAudioDisplayName()}",
                                accent = audioActive,
                                warning = state.selectedAudio == null && state.hasUnsupportedAudioTracks && !state.isAudioExplicitlyDisabled(),
                                style = style,
                                hitRegistry = hitRegistry,
                                onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                            )
                            StatusIndicatorChip(
                                id = ChromeActionId.DECODER,
                                slotKey = "TOP_STATUS_DECODER",
                                text = decoderChipText,
                                contentDesc = "Decoder ${state.decoderKind.label}",
                                accent = state.decoderKind == DecoderInfo.Kind.SOFTWARE,
                                style = style,
                                hitRegistry = hitRegistry,
                                onClick = { state.showDialog(PlayerDialog.Decoder) },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChromeIconAction(
                        id = ChromeActionId.AUDIO,
                        slotKey = "TOP_BTN_AUDIO",
                        label = "Audio tracks",
                        icon = Icons.Rounded.Audiotrack,
                        tint = if (audioActive) BrandCyan else BrandText,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                        iconSize = 21.dp,
                    )
                    ChromeIconAction(
                        id = ChromeActionId.SUBTITLE,
                        slotKey = "TOP_BTN_SUBTITLE",
                        label = if (subActive) "Subtitles on" else "Subtitles",
                        icon = Icons.Rounded.Subtitles,
                        tint = if (subActive) BrandCyan else BrandText,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
                        iconSize = 21.dp,
                    )
                    ChromeIconAction(
                        id = ChromeActionId.PLAYLIST,
                        slotKey = "TOP_BTN_PLAYLIST",
                        label = "Playlist",
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Queue) },
                        iconSize = 23.dp,
                    )
                    ChromeIconAction(
                        id = ChromeActionId.SETTINGS,
                        slotKey = "TOP_BTN_SETTINGS",
                        label = "Player settings",
                        icon = Icons.Rounded.Settings,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Settings) },
                        iconSize = 21.dp,
                    )
                }
            }
        } else {
            // Compact Portrait / Cutout / Large-Font Two-Row Header: full-width Title + clean controls strip
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChromeIconAction(
                        id = ChromeActionId.BACK,
                        label = "Back",
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        hitRegistry = hitRegistry,
                        onClick = onExit,
                        iconSize = 23.dp,
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = state.clip.title,
                            color = BrandText,
                            fontSize = 15.sp,
                            fontWeight = if (style == PlayerStyle.POWER_PLAYER) FontWeight.Bold else FontWeight.SemiBold,
                            style = TextStyle(shadow = ChromeTextShadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StylePreviewBadge(style)
                    }
                    ChromeIconAction(
                        id = ChromeActionId.SETTINGS,
                        slotKey = "TOP_BTN_SETTINGS",
                        label = "Player settings",
                        icon = Icons.Rounded.Settings,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Settings) },
                        iconSize = 21.dp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (showIndicators) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusIndicatorChip(
                                id = ChromeActionId.AUDIO,
                                slotKey = "TOP_STATUS_AUDIO",
                                text = state.activeAudioTelemetry(),
                                contentDesc = "Audio status ${state.activeAudioDisplayName()}",
                                accent = audioActive,
                                warning = state.selectedAudio == null && state.hasUnsupportedAudioTracks && !state.isAudioExplicitlyDisabled(),
                                style = style,
                                hitRegistry = hitRegistry,
                                onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                            )
                            StatusIndicatorChip(
                                id = ChromeActionId.DECODER,
                                slotKey = "TOP_STATUS_DECODER",
                                text = state.decoderBadgeText(),
                                contentDesc = "Decoder ${state.decoderKind.label}",
                                accent = state.decoderKind == DecoderInfo.Kind.SOFTWARE,
                                style = style,
                                hitRegistry = hitRegistry,
                                onClick = { state.showDialog(PlayerDialog.Decoder) },
                            )
                        }
                    } else {
                        Spacer(Modifier.width(4.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChromeIconAction(
                            id = ChromeActionId.AUDIO,
                            slotKey = "TOP_BTN_AUDIO",
                            label = "Audio tracks",
                            icon = Icons.Rounded.Audiotrack,
                            tint = if (audioActive) BrandCyan else BrandText,
                            hitRegistry = hitRegistry,
                            onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                            iconSize = 21.dp,
                        )
                        ChromeIconAction(
                            id = ChromeActionId.SUBTITLE,
                            slotKey = "TOP_BTN_SUBTITLE",
                            label = if (subActive) "Subtitles on" else "Subtitles",
                            icon = Icons.Rounded.Subtitles,
                            tint = if (subActive) BrandCyan else BrandText,
                            hitRegistry = hitRegistry,
                            onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
                            iconSize = 21.dp,
                        )
                        ChromeIconAction(
                            id = ChromeActionId.PLAYLIST,
                            slotKey = "TOP_BTN_PLAYLIST",
                            label = "Playlist",
                            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            hitRegistry = hitRegistry,
                            onClick = { state.showDialog(PlayerDialog.Queue) },
                            iconSize = 23.dp,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Approved Primary Transport cluster:
 * `[Prev] · [-10s] · [Prominent Play/Pause] · [+10s] · [Next]`
 *
 * Play/Pause is ALWAYS centered and prominent. Optional Previous/Next and Seek buttons collapse
 * cleanly when disabled in Settings → Player Customization.
 */
@Composable
internal fun ApprovedTransportCluster(
    state: Player4State,
    style: PlayerStyle,
    hitRegistry: ChromeHitRegistry,
    inCenterOverlay: Boolean,
    gapDp: Dp = if (inCenterOverlay) 18.dp else 6.dp,
    playSizeDp: Dp = if (inCenterOverlay) 66.dp else 56.dp,
) {
    val custom = state.customization
    val hasQueue = state.entries.size > 1
    val playIconSize = if (inCenterOverlay) 36.dp else 31.dp
    val secondaryIconSize = if (inCenterOverlay) 28.dp else 25.dp

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gapDp),
    ) {
        if (custom.showPrevNext) {
            ChromeIconAction(
                id = ChromeActionId.PREV,
                label = "Previous",
                icon = Icons.Rounded.SkipPrevious,
                tint = if (hasQueue) BrandText else BrandText.copy(alpha = 0.42f),
                hitRegistry = hitRegistry,
                onClick = { state.previousClip() },
                iconSize = secondaryIconSize,
            )
        }
        if (custom.showSeekButtons) {
            ChromeIconAction(
                id = ChromeActionId.REWIND,
                label = SeekStepPresentation.rewindLabel(state.seekStepS),
                icon = rewindIconFor(state.seekStepS),
                hitRegistry = hitRegistry,
                onClick = { state.seekBy(-state.seekStepS) },
                iconSize = secondaryIconSize,
            )
        }
        StyleHeroPlayPauseButton(
            isPlaying = state.isPlaying,
            style = style,
            size = playSizeDp,
            iconSize = playIconSize,
            hitRegistry = hitRegistry,
            onToggle = { state.togglePlay() },
        )
        if (custom.showSeekButtons) {
            ChromeIconAction(
                id = ChromeActionId.FORWARD,
                label = SeekStepPresentation.forwardLabel(state.seekStepS),
                icon = forwardIconFor(state.seekStepS),
                hitRegistry = hitRegistry,
                onClick = { state.seekBy(state.seekStepS) },
                iconSize = secondaryIconSize,
            )
        }
        if (custom.showPrevNext) {
            ChromeIconAction(
                id = ChromeActionId.NEXT,
                label = "Next",
                icon = Icons.Rounded.SkipNext,
                tint = if (hasQueue) BrandText else BrandText.copy(alpha = 0.42f),
                hitRegistry = hitRegistry,
                onClick = { state.nextClip() },
                iconSize = secondaryIconSize,
            )
        }
    }
}

/** Visually prominent centered Play/Pause hero tailored to each of the 3 Player Styles. */
@Composable
internal fun StyleHeroPlayPauseButton(
    isPlaying: Boolean,
    style: PlayerStyle,
    size: Dp,
    iconSize: Dp,
    hitRegistry: ChromeHitRegistry,
    onToggle: () -> Unit,
) {
    val label = if (isPlaying) "Pause" else "Play"
    val buttonModifier = when (style) {
        PlayerStyle.POWER_PLAYER -> Modifier
            .size(size)
            .clip(CircleShape)
            .background(BrandCyan)
            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
        PlayerStyle.PREMIUM_MODERN -> Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(BrandCyan, BrandBlue)))
            .border(1.8.dp, Color.White.copy(alpha = 0.48f), CircleShape)
        PlayerStyle.CINEMATIC_MINIMAL -> Modifier
            .size(size)
            .clip(CircleShape)
            .background(BrandNavy.copy(alpha = 0.42f))
            .border(1.6.dp, Color.White.copy(alpha = 0.72f), CircleShape)
    }
    val iconTint = when (style) {
        PlayerStyle.POWER_PLAYER -> Player4Palette.onCyan
        PlayerStyle.PREMIUM_MODERN -> Color.White
        PlayerStyle.CINEMATIC_MINIMAL -> Color.White
    }
    Box(
        modifier = buttonModifier
            .registerHit(hitRegistry, ChromeActionId.PLAY_PAUSE)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                onClick(label = label) { onToggle(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Compact speed pill button (48 dp touch target) for the bottom-left cluster. */
@Composable
internal fun SpeedCompactAction(
    speed: Float,
    hitRegistry: ChromeHitRegistry,
    minWidth: Dp = 48.dp,
    onClick: () -> Unit,
) {
    val active = kotlin.math.abs(speed - 1f) > 0.01f
    val text = formatSpeedCompact(speed)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = minWidth.coerceAtLeast(48.dp))
            .registerHit(hitRegistry, ChromeActionId.SPEED)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "Playback speed $text"
                onClick(label = "Playback speed") { onClick(); true }
            }
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (active) BrandCyan else BrandText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(shadow = ChromeTextShadow),
            maxLines = 1,
        )
    }
}

/**
 * Approved Bottom Controls Row shared across all three Player Styles (`P1-01`).
 *
 * Uses `BoxWithConstraints` to measure **actual usable width after padding and display cutouts**
 * and delegates layout planning to [PlayerChromeLayoutPolicy.solveBottomControls]:
 * - Single-row centered layout is used ONLY when mathematically guaranteed to have zero overlap
 *   between Left, dead-center Transport, and Right clusters while keeping >= 48 dp touch targets
 *   and consistent icon sizes.
 * - Otherwise smoothly adapts to a spacious two-row layout (dead-center Transport above
 *   Left/Right utility row) across compact portrait, compact landscape with cutouts, and large
 *   accessibility font scales.
 */
@Composable
internal fun ApprovedBottomControlsRow(
    state: Player4State,
    style: PlayerStyle,
    landscape: Boolean,
    screenWidthDp: Int,
    hitRegistry: ChromeHitRegistry,
) {
    val custom = state.customization
    val bottomTransport = custom.controlsPosition == PlaybackControlsPosition.BOTTOM
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val plan = PlayerChromeLayoutPolicy.solveBottomControls(
            usableWidthDp = maxWidth.value,
            customization = custom,
            pipSupported = state.pipSupported,
            fontScale = fontScale,
        )
        val clusterGap = plan.clusterGapDp.dp

        @Composable
        fun LeftCluster() {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(clusterGap),
            ) {
                ChromeIconAction(
                    id = ChromeActionId.LOCK,
                    label = if (state.locked) "Unlock screen" else "Lock screen",
                    icon = if (state.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    tint = if (state.locked) BrandCyan else BrandText,
                    hitRegistry = hitRegistry,
                    onClick = { state.toggleLock() },
                    iconSize = 21.dp,
                )
                if (custom.showSpeed) {
                    SpeedCompactAction(
                        speed = state.speed,
                        hitRegistry = hitRegistry,
                        minWidth = plan.speedButtonMinWidthDp.dp,
                        onClick = { state.showDialog(PlayerDialog.Speed) },
                    )
                }
            }
        }

        @Composable
        fun RightCluster() {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(clusterGap),
            ) {
                if (custom.showRotate) {
                    ChromeIconAction(
                        id = ChromeActionId.ROTATE,
                        label = "Rotate screen",
                        icon = Icons.Rounded.ScreenRotation,
                        hitRegistry = hitRegistry,
                        onClick = { state.toggleManualOrientation(landscape) },
                        iconSize = 21.dp,
                    )
                }
                if (custom.showFit) {
                    ChromeIconAction(
                        id = ChromeActionId.FIT_FILL,
                        label = "Display mode ${fitDisplayLabel(state)}",
                        icon = fitDisplayIcon(state),
                        tint = if (state.zoomMode != ZoomMode.FIT) BrandCyan else BrandText,
                        hitRegistry = hitRegistry,
                        onClick = { state.cycleFitFillZoom() },
                        iconSize = 21.dp,
                    )
                }
                if (custom.showPip && state.pipSupported) {
                    ChromeIconAction(
                        id = ChromeActionId.PIP,
                        label = "Picture-in-Picture",
                        icon = Icons.Rounded.PictureInPictureAlt,
                        hitRegistry = hitRegistry,
                        onClick = { state.enterPip() },
                        iconSize = 21.dp,
                    )
                }
            }
        }

        if (plan.singleRow) {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.align(Alignment.CenterStart)) { LeftCluster() }
                if (bottomTransport) {
                    Box(Modifier.align(Alignment.Center)) {
                        ApprovedTransportCluster(
                            state = state,
                            style = style,
                            hitRegistry = hitRegistry,
                            inCenterOverlay = false,
                            gapDp = plan.transportGapDp.dp,
                            playSizeDp = plan.playSizeDp.dp,
                        )
                    }
                }
                Box(Modifier.align(Alignment.CenterEnd)) { RightCluster() }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (bottomTransport) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ApprovedTransportCluster(
                            state = state,
                            style = style,
                            hitRegistry = hitRegistry,
                            inCenterOverlay = false,
                            gapDp = plan.transportGapDp.dp,
                            playSizeDp = plan.playSizeDp.dp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LeftCluster()
                    RightCluster()
                }
            }
        }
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
                positionMsProvider = { state.positionMs },
                durationMsProvider = { state.durationMs },
                bufferedMsProvider = { state.bufferedMs },
                previewMsProvider = { state.seekPreviewMs },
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
 * - Professional Power Player: graduated tick-mark telemetry gauges & crisp timecode HUD.
 * - Premium Modern: luminous frosted glass capsules & gradient volume/brightness meters.
 * - Cinematic Minimal: whisper-thin edge rails & sleek seek delta pill.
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
                percent = (it.coerceIn(0f, 1f) * 100f).toInt(),
                maxPercent = 100,
                icon = Icons.Rounded.Brightness6,
                contentDescription = "Brightness",
                alignEnd = false,
                landscape = landscape,
                sideInset = hudLeftInset,
                style = style,
            )
        }
    }
    val volPct = state.hudVolumePercent ?: state.hudVolume?.let { (it.coerceIn(0f, 1f) * 100f).toInt() }
    if (volPct != null && !state.locked) {
        val cap = state.maxVolumePercent().coerceAtLeast(VolumeBoostPolicy.NORMAL_MAX_PERCENT)
        StyledVerticalHud(
            percent = volPct,
            maxPercent = cap,
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (volPct > 100) "Volume $volPct percent boosted" else "Volume $volPct percent",
            alignEnd = true,
            landscape = landscape,
            sideInset = hudRightInset,
            style = style,
        )
    }
    if (state.seekPreviewMs >= 0) {
        StyledSeekHud(
            targetMs = state.seekPreviewMs,
            deltaSeconds = state.seekDeltaSeconds,
            durationMs = state.durationMs,
            fineScrub = state.fineScrubActive,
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
    percent: Int,
    maxPercent: Int,
    icon: ImageVector,
    contentDescription: String,
    alignEnd: Boolean,
    landscape: Boolean,
    sideInset: Dp,
    style: PlayerStyle,
) {
    val safeMax = maxPercent.coerceAtLeast(100)
    val clampedPct = percent.coerceIn(0, safeMax)
    val fillFraction = (clampedPct.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    val boosted = clampedPct > VolumeBoostPolicy.NORMAL_MAX_PERCENT
    val activeAccent = if (boosted) BoostAmber else BrandCyan

    val hudWidth = when {
        boosted -> 58.dp
        style == PlayerStyle.CINEMATIC_MINIMAL -> 46.dp
        style == PlayerStyle.PREMIUM_MODERN -> 52.dp
        else -> 54.dp
    }
    val hudHeight = if (landscape) 174.dp else 196.dp
    val corner = when (style) {
        PlayerStyle.CINEMATIC_MINIMAL -> 22.dp
        PlayerStyle.PREMIUM_MODERN -> 25.dp
        PlayerStyle.POWER_PLAYER -> 10.dp
    }
    val bg = when (style) {
        PlayerStyle.CINEMATIC_MINIMAL -> BrandNavy.copy(alpha = 0.74f)
        PlayerStyle.PREMIUM_MODERN -> BrandPanel.copy(alpha = 0.86f)
        PlayerStyle.POWER_PLAYER -> BrandNavy.copy(alpha = 0.92f)
    }
    val border = when {
        boosted -> BoostAmber.copy(alpha = 0.85f)
        style == PlayerStyle.PREMIUM_MODERN -> BrandCyan.copy(alpha = 0.55f)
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
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = if (boosted) BoostAmber else BrandText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(6.dp))
            if (style == PlayerStyle.POWER_PLAYER) {
                val totalSegs = 10
                val litCount = (fillFraction * totalSegs).toInt().coerceIn(0, totalSegs)
                Column(
                    modifier = Modifier.weight(1f).width(14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
                ) {
                    for (seg in totalSegs downTo 1) {
                        val lit = seg <= litCount
                        val segIsBoostZone = safeMax > 100 && seg > totalSegs / 2
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        !lit -> Color.White.copy(alpha = 0.16f)
                                        segIsBoostZone -> BoostAmber
                                        else -> BrandCyan
                                    },
                                ),
                        )
                    }
                }
            } else {
                val trackW = if (style == PlayerStyle.CINEMATIC_MINIMAL) 4.dp else 6.dp
                Box(Modifier.weight(1f).width(trackW), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.20f), RoundedCornerShape(trackW)))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fillFraction)
                            .background(
                                when {
                                    boosted -> Brush.verticalGradient(listOf(BoostAmber, BrandCyan))
                                    style == PlayerStyle.PREMIUM_MODERN -> Brush.verticalGradient(listOf(BrandCyan, BrandBlue))
                                    else -> Brush.verticalGradient(listOf(BrandCyan, BrandCyan))
                                },
                                RoundedCornerShape(trackW),
                            )
                            .align(Alignment.BottomCenter),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (boosted) {
                Text(
                    text = "BOOST",
                    color = BoostAmber,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                )
            }
            Text(
                text = "$clampedPct%",
                style = TabularTimeStyle,
                color = if (boosted) BoostAmber else BrandText,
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
    fineScrub: Boolean,
    landscape: Boolean,
    statusInset: Dp,
    style: PlayerStyle,
) {
    val corner = when (style) {
        PlayerStyle.PREMIUM_MODERN -> 20.dp
        PlayerStyle.POWER_PLAYER -> 12.dp
        PlayerStyle.CINEMATIC_MINIMAL -> 16.dp
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .padding(top = statusInset + MX.topBand(landscape) + 16.dp)
                .clip(RoundedCornerShape(corner))
                .background(BrandPanel.copy(alpha = 0.92f))
                .border(0.5.dp, Player4Palette.glassBorder, RoundedCornerShape(corner))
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
                if (fineScrub) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "FINE 3×",
                        style = TabularTimeStyle,
                        color = BoostAmber,
                        fontSize = 10.sp,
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
