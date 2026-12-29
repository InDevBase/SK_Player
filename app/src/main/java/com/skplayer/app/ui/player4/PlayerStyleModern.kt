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
 * Concept 2 — Premium Modern ("Aurora Glass Islands") — Premium Exclusive Player Style.
 *
 * Sculpted floating translucent glass capsules inset comfortably from display cutouts and screen
 * edges, luminous accent halo center transport, and a floating 3-cluster bottom glass dock
 * (Playback · Tracks · Display) in landscape + sculpted two-tier glass thumb card in portrait.
 * Uses pure GPU-cheap alpha fills + crisp borders (zero expensive live blur) for 60 fps on
 * budget devices while adapting automatically to all 8 SK palettes.
 */
@Composable
internal fun PremiumModernChrome(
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
    val compactLandscape = landscape && screenWidthDp < 660
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 16.dp else 10.dp)
    val topSafeTop = topInset.coerceAtLeast(if (landscape) 12.dp else 10.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 14.dp else 16.dp)

    Box(Modifier.fillMaxSize()) {
        // Gentle ambient contrast dim behind floating islands
        Box(Modifier.fillMaxSize().background(BrandNavy.copy(alpha = 0.22f)))

        // 1. Inset Floating Glass Top Capsules
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
        ) {
            if (landscape) {
                ModernLandscapeTopIslands(state, hitRegistry, onExit)
            } else {
                ModernPortraitTopCapsule(state, hitRegistry, onExit)
            }
        }

        // 2. Sculpted Frosted Center Transport (landscape & vertical portrait)
        val horizontalInPortrait = PlayerResponsivePolicy.isHorizontalVideoInPortrait(
            landscape = landscape,
            videoWidth = state.videoWidth,
            videoHeight = state.videoHeight,
        )
        if (landscape || !horizontalInPortrait) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
            ) {
                ModernCenterTransport(state, landscape, hitRegistry)
            }
        }

        // 3. Floating Glass Bottom Dock (Landscape 3-Cluster Dock / Portrait Two-Tier Card)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            if (landscape) {
                ModernLandscapeGlassDock(state, compactLandscape, hitRegistry)
            } else {
                ModernPortraitGlassCard(state, includeTransport = horizontalInPortrait, hitRegistry = hitRegistry)
            }
        }
    }
}

@Composable
private fun ModernLandscapeTopIslands(
    state: Player4State,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val capsuleShape = RoundedCornerShape(26.dp)
    val decoderActive = state.decoderKind != DecoderInfo.Kind.UNKNOWN
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left Island: Back + Title + Queue count
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 360.dp)
                .heightIn(min = 50.dp)
                .clip(capsuleShape)
                .background(Player4Palette.glassFillStrong)
                .border(1.dp, Color.White.copy(alpha = 0.16f), capsuleShape)
                .padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChromeIconAction(
                id = ChromeActionId.BACK,
                label = "Back",
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                hitRegistry = hitRegistry,
                onClick = onExit,
                iconSize = 22.dp,
            )
            Column(Modifier.weight(1f, fill = false).padding(vertical = 6.dp)) {
                Text(
                    text = state.clip.title,
                    color = BrandText,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    if (state.entries.size > 1) {
                        Text(
                            text = "${state.queueIndex + 1} / ${state.entries.size}",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                    }
                    StylePreviewBadge(PlayerStyle.PREMIUM_MODERN)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        // Right Island: Tappable HW pill + PiP + Settings + More
        Row(
            modifier = Modifier
                .heightIn(min = 50.dp)
                .clip(capsuleShape)
                .background(Player4Palette.glassFillStrong)
                .border(1.dp, Color.White.copy(alpha = 0.16f), capsuleShape)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .registerHit(hitRegistry, ChromeActionId.DECODER)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = "Decoder ${state.decoderKind.label}"
                        onClick(label = "Decoder") { state.showDialog(PlayerDialog.Decoder); true }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (decoderActive) BrandCyan.copy(alpha = 0.22f) else BrandPanel2)
                        .border(1.dp, if (decoderActive) BrandCyan else Player4Palette.glassBorder, RoundedCornerShape(15.dp))
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.decoderBadgeText(),
                        color = if (decoderActive) BrandCyan else BrandText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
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
private fun ModernPortraitTopCapsule(
    state: Player4State,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val capsuleShape = RoundedCornerShape(26.dp)
    val decoderActive = state.decoderKind != DecoderInfo.Kind.UNKNOWN
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(capsuleShape)
            .background(Player4Palette.glassFillStrong)
            .border(1.dp, Color.White.copy(alpha = 0.16f), capsuleShape)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChromeIconAction(
            id = ChromeActionId.BACK,
            label = "Back",
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            hitRegistry = hitRegistry,
            onClick = onExit,
            iconSize = 22.dp,
        )
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            Text(
                text = state.clip.title,
                color = BrandText,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StylePreviewBadge(PlayerStyle.PREMIUM_MODERN)
        }
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .registerHit(hitRegistry, ChromeActionId.DECODER)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Decoder ${state.decoderKind.label}"
                    onClick(label = "Decoder") { state.showDialog(PlayerDialog.Decoder); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (decoderActive) BrandCyan.copy(alpha = 0.22f) else BrandPanel2)
                    .border(1.dp, if (decoderActive) BrandCyan else Player4Palette.glassBorder, RoundedCornerShape(13.dp))
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(state.decoderBadgeText(), color = if (decoderActive) BrandCyan else BrandText, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (state.pipSupported) {
            ChromeIconAction(
                id = ChromeActionId.PIP,
                label = "Picture-in-Picture",
                icon = Icons.Rounded.PictureInPictureAlt,
                hitRegistry = hitRegistry,
                onClick = { state.enterPip() },
                iconSize = 20.dp,
            )
        }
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
            iconSize = 20.dp,
        )
    }
}

@Composable
private fun ModernCenterTransport(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val hasQueue = state.entries.size > 1
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (landscape) 22.dp else 14.dp),
    ) {
        if (hasQueue) {
            FrostedCircleButton(
                id = ChromeActionId.PREV,
                label = "Previous",
                icon = Icons.Rounded.SkipPrevious,
                hitRegistry = hitRegistry,
                onClick = { state.previousClip() },
            )
        }
        FrostedCircleButton(
            id = ChromeActionId.REWIND,
            label = SeekStepPresentation.rewindLabel(state.seekStepS),
            icon = rewindIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(-state.seekStepS) },
        )
        // Luminous Aurora Halo Play/Pause Hero
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(BrandCyan.copy(alpha = 0.30f), BrandBlue.copy(alpha = 0.36f)),
                    ),
                )
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(BrandCyan, BrandBlue)),
                    shape = CircleShape,
                )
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
                tint = Color.White,
                modifier = Modifier.size(36.dp),
            )
        }
        FrostedCircleButton(
            id = ChromeActionId.FORWARD,
            label = SeekStepPresentation.forwardLabel(state.seekStepS),
            icon = forwardIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(state.seekStepS) },
        )
        if (hasQueue) {
            FrostedCircleButton(
                id = ChromeActionId.NEXT,
                label = "Next",
                icon = Icons.Rounded.SkipNext,
                hitRegistry = hitRegistry,
                onClick = { state.nextClip() },
            )
        }
    }
}

@Composable
private fun FrostedCircleButton(
    id: ChromeActionId,
    label: String,
    icon: ImageVector,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(Player4Palette.glassFillStrong)
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = BrandText, modifier = Modifier.size(24.dp))
    }
}

/** Floating rounded 3-cluster glass dock for Landscape (Playback · Tracks · Display). */
@Composable
private fun ModernLandscapeGlassDock(
    state: Player4State,
    compact: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val dockShape = RoundedCornerShape(22.dp)
    val speedLabel = formatSpeedCompact(state.speed)
    val audioLang = state.activeAudioLangShort()
    val audioLabel = if (state.audioGroups.size > 1 && audioLang != null) {
        if (compact) audioLang else state.activeAudioDisplayName().substringBefore(' ')
    } else "Audio"
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val fitLabel = fitDisplayLabel(state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(Player4Palette.glassFillStrong)
            .border(1.dp, Color.White.copy(alpha = 0.16f), dockShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        SharedTimelineRow(state, hitRegistry, horizontalPadding = 6.dp)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Cluster 1: Playback (Lock · Speed)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                DockClusterItem(
                    id = ChromeActionId.LOCK,
                    icon = if (state.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    label = if (compact) null else "Lock",
                    contentDesc = if (state.locked) "Unlock screen" else "Lock screen",
                    active = state.locked,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.toggleLock() },
                )
                DockClusterItem(
                    id = ChromeActionId.SPEED,
                    icon = null,
                    label = speedLabel,
                    contentDesc = "Playback speed $speedLabel",
                    active = kotlin.math.abs(state.speed - 1f) > 0.01f,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.Speed) },
                )
            }

            DockDivider()

            // Cluster 2: Tracks (Highlighted Audio capsule · Subs)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DockClusterItem(
                    id = ChromeActionId.AUDIO,
                    icon = Icons.Rounded.Audiotrack,
                    label = audioLabel,
                    contentDesc = "Audio track ${state.activeAudioDisplayName()}",
                    active = true,
                    highlighted = true,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.AudioTrack) },
                )
                DockClusterItem(
                    id = ChromeActionId.SUBTITLE,
                    icon = Icons.Rounded.Subtitles,
                    label = "Subs",
                    contentDesc = "Subtitle track",
                    active = subActive,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
                )
            }

            DockDivider()

            // Cluster 3: Display (Queue · Fit · Rotate)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                DockClusterItem(
                    id = ChromeActionId.PLAYLIST,
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = if (compact) null else "Queue",
                    contentDesc = "Queue",
                    active = false,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.showDialog(PlayerDialog.Queue) },
                )
                DockClusterItem(
                    id = ChromeActionId.FIT_FILL,
                    icon = fitDisplayIcon(state),
                    label = if (compact) null else fitLabel,
                    contentDesc = "Display mode $fitLabel",
                    active = state.zoomMode != ZoomMode.FIT,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.cycleFitFillZoom() },
                )
                DockClusterItem(
                    id = ChromeActionId.ROTATE,
                    icon = Icons.Rounded.ScreenRotation,
                    label = if (compact) null else "Rotate",
                    contentDesc = "Rotate screen",
                    active = false,
                    highlighted = false,
                    hitRegistry = hitRegistry,
                    onClick = { state.toggleManualOrientation(true) },
                )
            }
        }
    }
}

@Composable
private fun DockDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(22.dp)
            .background(Color.White.copy(alpha = 0.16f)),
    )
}

@Composable
private fun DockClusterItem(
    id: ChromeActionId,
    icon: ImageVector?,
    label: String?,
    contentDesc: String,
    active: Boolean,
    highlighted: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (highlighted) {
                        Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(BrandCyan.copy(alpha = 0.22f))
                            .border(1.dp, BrandCyan.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp)
                    } else {
                        Modifier.padding(horizontal = 8.dp)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = if (active || highlighted) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Sculpted two-tier frosted glass thumb card for Portrait. */
@Composable
private fun ModernPortraitGlassCard(
    state: Player4State,
    includeTransport: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val speedLabel = formatSpeedCompact(state.speed)
    val audioLang = state.activeAudioLangShort()
    val audioLabel = if (state.audioGroups.size > 1 && audioLang != null) audioLang else "Audio"
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val fitLabel = fitDisplayLabel(state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Player4Palette.glassFillStrong)
            .border(1.dp, Color.White.copy(alpha = 0.16f), cardShape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        SharedTimelineRow(state, hitRegistry, horizontalPadding = 4.dp)
        if (includeTransport) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ChromeIconAction(
                    id = ChromeActionId.PREV,
                    label = "Previous",
                    icon = Icons.Rounded.SkipPrevious,
                    hitRegistry = hitRegistry,
                    onClick = { state.previousClip() },
                    tint = if (state.entries.size > 1) BrandText else BrandText.copy(alpha = 0.42f),
                    iconSize = 24.dp,
                )
                ChromeIconAction(
                    id = ChromeActionId.REWIND,
                    label = SeekStepPresentation.rewindLabel(state.seekStepS),
                    icon = rewindIconFor(state.seekStepS),
                    hitRegistry = hitRegistry,
                    onClick = { state.seekBy(-state.seekStepS) },
                    iconSize = 25.dp,
                )
                // Signature filled Sapphire-Cyan Play/Pause Hero Pill
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.horizontalGradient(listOf(BrandBlue, BrandCyan)))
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
                    iconSize = 25.dp,
                )
                ChromeIconAction(
                    id = ChromeActionId.NEXT,
                    label = "Next",
                    icon = Icons.Rounded.SkipNext,
                    hitRegistry = hitRegistry,
                    onClick = { state.nextClip() },
                    tint = if (state.entries.size > 1) BrandText else BrandText.copy(alpha = 0.42f),
                    iconSize = 24.dp,
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
            Spacer(Modifier.height(4.dp))
        }

        // Tier 2: 5-action quick bar
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PortraitGlassAction(Modifier.weight(1f), ChromeActionId.AUDIO, Icons.Rounded.Audiotrack, audioLabel, state.audioGroups.size > 1, hitRegistry) {
                state.showDialog(PlayerDialog.AudioTrack)
            }
            PortraitGlassAction(Modifier.weight(1f), ChromeActionId.SUBTITLE, Icons.Rounded.Subtitles, "Subs", subActive, hitRegistry) {
                state.showDialog(PlayerDialog.SubtitleTrack)
            }
            PortraitGlassAction(Modifier.weight(1f), ChromeActionId.SPEED, Icons.Rounded.Speed, speedLabel, kotlin.math.abs(state.speed - 1f) > 0.01f, hitRegistry) {
                state.showDialog(PlayerDialog.Speed)
            }
            PortraitGlassAction(Modifier.weight(1f), ChromeActionId.FIT_FILL, fitDisplayIcon(state), fitLabel, state.zoomMode != ZoomMode.FIT, hitRegistry) {
                state.cycleFitFillZoom()
            }
            PortraitGlassAction(Modifier.weight(1f), ChromeActionId.ROTATE, Icons.Rounded.ScreenRotation, "Rotate", false, hitRegistry) {
                state.toggleManualOrientation(false)
            }
        }
    }
}

@Composable
private fun PortraitGlassAction(
    modifier: Modifier,
    id: ChromeActionId,
    icon: ImageVector,
    label: String,
    active: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = label
                onClick(label = label) { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (active) BrandCyan else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
