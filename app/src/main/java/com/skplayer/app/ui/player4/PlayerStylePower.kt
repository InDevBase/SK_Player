@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Concept 3 — Professional Power Player ("Studio Pro Deck") — Premium Exclusive Player Style.
 *
 * Cinema-monitor precision with matte architectural dark graphite surfaces, directly tappable
 * technical telemetry chips (`TA · 5.1`, `HW · 1080p`), wide split landscape bottom rail
 * (`Lock · 1.0× · Fit` | open center | `Audio · Subs · Rotate`), floating scrub timecode bubble,
 * and the signature Split-Ergonomic Portrait Deck (`2×3` quick-action tile strip) for 16:9 videos.
 */
@Composable
internal fun PowerPlayerChrome(
    state: Player4State,
    landscape: Boolean,
    screenWidthDp: Int,
    hitRegistry: ChromeHitRegistry,
    leftInset: Dp,
    topInset: Dp,
    rightInset: Dp,
    bottomInset: Dp,
    onExit: () -> Unit,
) {
    val horizontalInPortrait = PlayerResponsivePolicy.isHorizontalVideoInPortrait(
        landscape = landscape,
        videoWidth = state.videoWidth,
        videoHeight = state.videoHeight,
    )
    if (horizontalInPortrait) {
        PowerSplitPortraitDeck(
            state = state,
            hitRegistry = hitRegistry,
            leftInset = leftInset,
            topInset = topInset,
            rightInset = rightInset,
            bottomInset = bottomInset,
            onExit = onExit,
        )
        return
    }

    val compact = screenWidthDp < 640
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 14.dp else 8.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 14.dp else 8.dp)
    val topSafeTop = topInset.coerceAtLeast(8.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 12.dp else 16.dp)

    Box(Modifier.fillMaxSize()) {
        // Matte architectural edge scrims
        Box(Modifier.fillMaxSize().background(BrandNavy.copy(alpha = 0.22f)))
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topSafeTop + 98.dp)
                .background(
                    Brush.verticalGradient(listOf(Player4Palette.scrimEdge, Player4Palette.scrimMid, Color.Transparent)),
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomSafeBottom + 144.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Player4Palette.scrimMid, Player4Palette.scrimEdge)),
                ),
        )

        // 1. Editorial Top Header with directly tappable telemetry chips
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
        ) {
            PowerEditorialTopBar(state, landscape, hitRegistry, onExit)
        }

        // 2. Matte Circular Center Transport
        Box(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
        ) {
            PowerCenterTransport(state, landscape, hitRegistry)
        }

        // 3. Bottom Precision Timeline (with scrub bubble) + Wide Split Bottom Rail
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            Column(Modifier.fillMaxWidth()) {
                SharedTimelineRow(state, hitRegistry, horizontalPadding = 4.dp, showFloatingBubble = true)
                PowerSplitBottomRail(state, landscape, compact, hitRegistry)
            }
        }
    }
}

@Composable
private fun PowerEditorialTopBar(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val decoderActive = state.decoderKind != DecoderInfo.Kind.UNKNOWN
    val resLabel = minOf(state.videoWidth, state.videoHeight).takeIf { it > 0 }?.let { h ->
        when {
            h >= 2160 -> "4K"
            h >= 1440 -> "1440p"
            h >= 1080 -> "1080p"
            h >= 720 -> "720p"
            else -> "${h}p"
        }
    }
    val decoderChipText = if (resLabel != null) "${state.decoderBadgeText()} · $resLabel" else state.decoderBadgeText()

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        ChromeIconAction(
            id = ChromeActionId.BACK,
            label = "Back",
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            hitRegistry = hitRegistry,
            onClick = onExit,
            iconSize = 24.dp,
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 2.dp, end = 8.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.clip.title,
                    color = BrandText,
                    fontSize = if (landscape) 16.sp else 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                StylePreviewBadge(PlayerStyle.POWER_PLAYER)
            }
            // Directly tappable technical telemetry chips (TA · 5.1 -> Audio, HW · 1080p -> Decoder)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TelemetryChip(
                    id = ChromeActionId.AUDIO,
                    slotKey = "POWER_TOP_AUDIO",
                    text = state.activeAudioTelemetry(),
                    contentDesc = "Audio track ${state.activeAudioDisplayName()}",
                    accent = true,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                )
                TelemetryChip(
                    id = ChromeActionId.DECODER,
                    slotKey = "POWER_TOP_DECODER",
                    text = decoderChipText,
                    contentDesc = "Decoder ${state.decoderKind.label}",
                    accent = decoderActive && state.decoderKind == DecoderInfo.Kind.SOFTWARE,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.Decoder) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.pipSupported) {
                ChromeIconAction(
                    id = ChromeActionId.PIP,
                    label = "Picture-in-Picture",
                    icon = Icons.Rounded.PictureInPictureAlt,
                    hitRegistry = hitRegistry,
                    onClick = { state.enterPip() },
                    iconSize = 21.dp,
                )
            }
            ChromeIconAction(
                id = ChromeActionId.PLAYLIST,
                label = "Queue",
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.Queue) },
                iconSize = 22.dp,
            )
            ChromeIconAction(
                id = ChromeActionId.SETTINGS,
                label = "Player settings",
                icon = Icons.Rounded.Settings,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.Settings) },
                iconSize = 21.dp,
            )
            ChromeIconAction(
                id = ChromeActionId.MORE,
                label = "More options",
                icon = Icons.Rounded.MoreVert,
                hitRegistry = hitRegistry,
                onClick = { state.openDrawer(null) },
                iconSize = 21.dp,
            )
        }
    }
}

@Composable
private fun TelemetryChip(
    id: ChromeActionId,
    slotKey: String,
    text: String,
    contentDesc: String,
    accent: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(shape)
            .background(if (accent) BrandCyan.copy(alpha = 0.20f) else BrandPanel.copy(alpha = 0.84f))
            .border(1.dp, if (accent) BrandCyan.copy(alpha = 0.72f) else Player4Palette.glassBorder, shape)
            .registerHit(hitRegistry, id, slotKey = slotKey)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (accent) BrandCyan else BrandText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun PowerCenterTransport(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val hasQueue = state.entries.size > 1
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (landscape) 24.dp else 14.dp),
    ) {
        if (hasQueue) {
            ChromeIconAction(
                id = ChromeActionId.PREV,
                label = "Previous",
                icon = Icons.Rounded.SkipPrevious,
                hitRegistry = hitRegistry,
                onClick = { state.previousClip() },
                iconSize = 26.dp,
            )
        }
        ChromeIconAction(
            id = ChromeActionId.REWIND,
            label = SeekStepPresentation.rewindLabel(state.seekStepS),
            icon = rewindIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(-state.seekStepS) },
            iconSize = 28.dp,
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(BrandNavy.copy(alpha = 0.72f))
                .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                .registerHit(hitRegistry, ChromeActionId.PLAY_PAUSE)
                .semantics(mergeDescendants = true) {
                    val label = if (state.isPlaying) "Pause" else "Play"
                    role = Role.Button
                    contentDescription = label
                    onClick(label = label) { state.togglePlay(); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = BrandText,
                modifier = Modifier.size(34.dp),
            )
        }
        ChromeIconAction(
            id = ChromeActionId.FORWARD,
            label = SeekStepPresentation.forwardLabel(state.seekStepS),
            icon = forwardIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(state.seekStepS) },
            iconSize = 28.dp,
        )
        if (hasQueue) {
            ChromeIconAction(
                id = ChromeActionId.NEXT,
                label = "Next",
                icon = Icons.Rounded.SkipNext,
                hitRegistry = hitRegistry,
                onClick = { state.nextClip() },
                iconSize = 26.dp,
            )
        }
    }
}

/** Wide split landscape rail: Lock · Speed · Fit on left | generous open center | Audio · Subs · Rotate on right. */
@Composable
private fun PowerSplitBottomRail(
    state: Player4State,
    landscape: Boolean,
    compact: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val speedLabel = formatSpeedCompact(state.speed)
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val fitLabel = fitDisplayLabel(state)

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left thumb cluster: Lock · Speed · Fit
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
            PowerRailAction(
                id = ChromeActionId.LOCK,
                icon = if (state.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                label = if (compact) null else "Lock",
                contentDesc = if (state.locked) "Unlock screen" else "Lock screen",
                active = state.locked,
                hitRegistry = hitRegistry,
                onClick = { state.toggleLock() },
            )
            PowerRailAction(
                id = ChromeActionId.SPEED,
                icon = null,
                label = speedLabel,
                contentDesc = "Playback speed $speedLabel",
                active = kotlin.math.abs(state.speed - 1f) > 0.01f,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.Speed) },
            )
            PowerRailAction(
                id = ChromeActionId.FIT_FILL,
                icon = fitDisplayIcon(state),
                label = if (compact) null else fitLabel,
                contentDesc = "Display mode $fitLabel",
                active = state.zoomMode != ZoomMode.FIT,
                hitRegistry = hitRegistry,
                onClick = { state.cycleFitFillZoom() },
            )
        }

        // Open architectural negative space in center
        Spacer(Modifier.weight(1f))

        // Right thumb cluster: Audio · Subs · Rotate
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 6.dp)) {
            PowerRailAction(
                id = ChromeActionId.AUDIO,
                slotKey = "POWER_RAIL_AUDIO",
                icon = Icons.Rounded.Audiotrack,
                label = if (compact) null else "Audio",
                contentDesc = "Audio track ${state.activeAudioDisplayName()}",
                active = state.audioGroups.size > 1,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.AudioTrack) },
            )
            PowerRailAction(
                id = ChromeActionId.SUBTITLE,
                icon = Icons.Rounded.Subtitles,
                label = if (compact) null else "Subs",
                contentDesc = "Subtitle track",
                active = subActive,
                hitRegistry = hitRegistry,
                onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
            )
            PowerRailAction(
                id = ChromeActionId.ROTATE,
                icon = Icons.Rounded.ScreenRotation,
                label = if (compact) null else "Rotate",
                contentDesc = "Rotate screen",
                active = false,
                hitRegistry = hitRegistry,
                onClick = { state.toggleManualOrientation(landscape) },
            )
        }
    }
}

@Composable
private fun PowerRailAction(
    id: ChromeActionId,
    icon: ImageVector?,
    label: String?,
    contentDesc: String,
    active: Boolean,
    hitRegistry: ChromeHitRegistry,
    slotKey: String = id.name,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .registerHit(hitRegistry, id, slotKey = slotKey)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        if (!label.isNullOrBlank()) {
            if (icon != null) Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * Signature Concept 3 Split-Ergonomic Portrait Deck for 16:9 horizontal videos:
 * Upper video stage stays unobstructed; dark matte graphite deck below hosts Title,
 * tappable status chips, precision scrubber, 5-button transport, and a 2×3 quick-action tile grid.
 */
@Composable
private fun PowerSplitPortraitDeck(
    state: Player4State,
    hitRegistry: ChromeHitRegistry,
    leftInset: Dp,
    topInset: Dp,
    rightInset: Dp,
    bottomInset: Dp,
    onExit: () -> Unit,
) {
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val speedLabel = formatSpeedCompact(state.speed)
    val fitLabel = fitDisplayLabel(state)

    Box(Modifier.fillMaxSize()) {
        // Minimal top-left back button over upper frame safe inset
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(start = leftInset.coerceAtLeast(6.dp), top = topInset.coerceAtLeast(8.dp), end = rightInset.coerceAtLeast(6.dp))
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ChromeIconAction(
                id = ChromeActionId.BACK,
                label = "Back",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                hitRegistry = hitRegistry,
                onClick = onExit,
                iconSize = 24.dp,
            )
            StylePreviewBadge(PlayerStyle.POWER_PLAYER)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChromeIconAction(
                    id = ChromeActionId.LOCK,
                    label = if (state.locked) "Unlock screen" else "Lock screen",
                    icon = if (state.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    hitRegistry = hitRegistry,
                    onClick = { state.toggleLock() },
                    iconSize = 20.dp,
                )
                ChromeIconAction(
                    id = ChromeActionId.MORE,
                    label = "More options",
                    icon = Icons.Rounded.MoreVert,
                    hitRegistry = hitRegistry,
                    onClick = { state.openDrawer(null) },
                    iconSize = 22.dp,
                )
            }
        }

        // Matte Graphite Studio Pro Control Deck anchored to bottom thumb zone
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(BrandNavy.copy(alpha = 0.96f))
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Player4Palette.glassBorder))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = leftInset.coerceAtLeast(14.dp),
                        end = rightInset.coerceAtLeast(14.dp),
                        top = 12.dp,
                        bottom = bottomInset.coerceAtLeast(14.dp),
                    ),
            ) {
                // Title + Queue + Settings shortcut
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.clip.title,
                        color = BrandText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    ChromeIconAction(
                        id = ChromeActionId.PLAYLIST,
                        label = "Queue",
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Queue) },
                        iconSize = 21.dp,
                    )
                    ChromeIconAction(
                        id = ChromeActionId.SETTINGS,
                        label = "Player settings",
                        icon = Icons.Rounded.Settings,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Settings) },
                        iconSize = 20.dp,
                    )
                }

                // Tappable Telemetry Status Chips
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TelemetryChip(
                        id = ChromeActionId.AUDIO,
                        slotKey = "POWER_PORT_CHIP_AUDIO",
                        text = state.activeAudioTelemetry(),
                        contentDesc = "Audio track",
                        accent = true,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                    )
                    TelemetryChip(
                        id = ChromeActionId.SUBTITLE,
                        slotKey = "POWER_PORT_CHIP_SUB",
                        text = if (subActive) "Subs: On" else "Subs: Off",
                        contentDesc = "Subtitles",
                        accent = subActive,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
                    )
                    TelemetryChip(
                        id = ChromeActionId.DECODER,
                        slotKey = "POWER_PORT_CHIP_DEC",
                        text = state.decoderBadgeText(),
                        contentDesc = "Decoder",
                        accent = false,
                        hitRegistry = hitRegistry,
                        onClick = { state.showDialog(PlayerDialog.Decoder) },
                    )
                    if (state.pipSupported) {
                        TelemetryChip(
                            id = ChromeActionId.PIP,
                            slotKey = "POWER_PORT_CHIP_PIP",
                            text = "PiP",
                            contentDesc = "Picture-in-Picture",
                            accent = false,
                            hitRegistry = hitRegistry,
                            onClick = { state.enterPip() },
                        )
                    }
                }

                // Precision Timeline
                SharedTimelineRow(state, hitRegistry, horizontalPadding = 0.dp, showFloatingBubble = true)

                // 5-button Transport
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ChromeIconAction(
                        id = ChromeActionId.PREV,
                        label = "Previous",
                        icon = Icons.Rounded.SkipPrevious,
                        hitRegistry = hitRegistry,
                        onClick = { state.previousClip() },
                        tint = if (state.entries.size > 1) BrandText else BrandText.copy(alpha = 0.4f),
                    )
                    ChromeIconAction(
                        id = ChromeActionId.REWIND,
                        label = SeekStepPresentation.rewindLabel(state.seekStepS),
                        icon = rewindIconFor(state.seekStepS),
                        hitRegistry = hitRegistry,
                        onClick = { state.seekBy(-state.seekStepS) },
                        iconSize = 26.dp,
                    )
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(BrandCyan)
                            .registerHit(hitRegistry, ChromeActionId.PLAY_PAUSE)
                            .semantics(mergeDescendants = true) {
                                val label = if (state.isPlaying) "Pause" else "Play"
                                role = Role.Button
                                contentDescription = label
                                onClick(label = label) { state.togglePlay(); true }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Player4Palette.onCyan,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    ChromeIconAction(
                        id = ChromeActionId.FORWARD,
                        label = SeekStepPresentation.forwardLabel(state.seekStepS),
                        icon = forwardIconFor(state.seekStepS),
                        hitRegistry = hitRegistry,
                        onClick = { state.seekBy(state.seekStepS) },
                        iconSize = 26.dp,
                    )
                    ChromeIconAction(
                        id = ChromeActionId.NEXT,
                        label = "Next",
                        icon = Icons.Rounded.SkipNext,
                        hitRegistry = hitRegistry,
                        onClick = { state.nextClip() },
                        tint = if (state.entries.size > 1) BrandText else BrandText.copy(alpha = 0.4f),
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Signature 2×3 Quick-Action Tile Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.AUDIO,
                            slotKey = "POWER_TILE_AUDIO",
                            icon = Icons.Rounded.Audiotrack,
                            label = "Audio",
                            active = state.audioGroups.size > 1,
                            hitRegistry = hitRegistry,
                        ) { state.showDialog(PlayerDialog.AudioTrack) }
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.SUBTITLE,
                            slotKey = "POWER_TILE_SUB",
                            icon = Icons.Rounded.Subtitles,
                            label = "Subtitles",
                            active = subActive,
                            hitRegistry = hitRegistry,
                        ) { state.showDialog(PlayerDialog.SubtitleTrack) }
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.DECODER,
                            slotKey = "POWER_TILE_DEC",
                            icon = Icons.Rounded.Memory,
                            label = "Decoder",
                            active = state.decoderKind == DecoderInfo.Kind.SOFTWARE,
                            hitRegistry = hitRegistry,
                        ) { state.showDialog(PlayerDialog.Decoder) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.SPEED,
                            slotKey = "POWER_TILE_SPEED",
                            icon = Icons.Rounded.Speed,
                            label = "Speed · $speedLabel",
                            active = kotlin.math.abs(state.speed - 1f) > 0.01f,
                            hitRegistry = hitRegistry,
                        ) { state.showDialog(PlayerDialog.Speed) }
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.FIT_FILL,
                            slotKey = "POWER_TILE_FIT",
                            icon = fitDisplayIcon(state),
                            label = fitLabel,
                            active = state.zoomMode != ZoomMode.FIT,
                            hitRegistry = hitRegistry,
                        ) { state.cycleFitFillZoom() }
                        PowerDeckTile(
                            modifier = Modifier.weight(1f),
                            id = ChromeActionId.ROTATE,
                            slotKey = "POWER_TILE_ROTATE",
                            icon = Icons.Rounded.ScreenRotation,
                            label = "Rotate",
                            active = false,
                            hitRegistry = hitRegistry,
                        ) { state.toggleManualOrientation(false) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerDeckTile(
    modifier: Modifier,
    id: ChromeActionId,
    slotKey: String,
    icon: ImageVector,
    label: String,
    active: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val tint = if (active) BrandCyan else BrandText
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(if (active) BrandCyan.copy(alpha = 0.12f) else BrandPanel)
            .border(1.dp, if (active) BrandCyan.copy(alpha = 0.55f) else Player4Palette.glassBorder, shape)
            .registerHit(hitRegistry, id, slotKey = slotKey)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                onClick(label = label) { onClick(); true }
            }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = if (active) BrandCyan else TextSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
