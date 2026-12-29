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
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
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
 * Concept 1 — Cinematic Minimal ("Obsidian Cinema") — Free & Default Player Style.
 *
 * Maximum immersion, minimum chrome: borderless palette-tinted edge scrims, whisper-quiet
 * metadata with a tappable HW/SW decoder badge, weightless center transport, 48 dp tabular
 * timeline, and a calm borderless 5-action bottom strip. Zero heavy 7-pill walls.
 */
@Composable
internal fun CinematicMinimalChrome(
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
    val compact = screenWidthDp < 380
    val horizontalInPortrait = PlayerResponsivePolicy.isHorizontalVideoInPortrait(
        landscape = landscape,
        videoWidth = state.videoWidth,
        videoHeight = state.videoHeight,
    )
    val topSafeStart = leftInset.coerceAtLeast(if (landscape) 14.dp else 6.dp)
    val topSafeEnd = rightInset.coerceAtLeast(if (landscape) 14.dp else 6.dp)
    val topSafeTop = topInset.coerceAtLeast(if (landscape) 8.dp else 10.dp)
    val bottomSafeStart = leftInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeEnd = rightInset.coerceAtLeast(if (landscape) 18.dp else 10.dp)
    val bottomSafeBottom = bottomInset.coerceAtLeast(if (landscape) 12.dp else 16.dp)

    Box(Modifier.fillMaxSize()) {
        // Subtle palette-tinted vignette & borderless edge scrims (zero hardcoded navy!)
        Box(Modifier.fillMaxSize().background(BrandNavy.copy(alpha = 0.20f)))
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(topSafeTop + if (landscape) 86.dp else 94.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Player4Palette.scrimEdge, Player4Palette.scrimMid, Color.Transparent),
                    ),
                ),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(
                    bottomSafeBottom + when {
                        landscape -> 132.dp
                        horizontalInPortrait -> 212.dp
                        else -> 144.dp
                    }
                )
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Player4Palette.scrimMid, Player4Palette.scrimEdge),
                    ),
                ),
        )

        // 1. Borderless Top Bar
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = topSafeStart, top = topSafeTop, end = topSafeEnd)
                .onGloballyPositioned { c ->
                    state.topBandBottomPx = c.positionInRoot().y + c.size.height
                },
        ) {
            MinimalTopBar(state, landscape, compact, hitRegistry, onExit)
        }

        // 2. Center Transport Deck (for landscape & 9:16 vertical portrait videos)
        if (landscape || !horizontalInPortrait) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = leftInset.coerceAtLeast(16.dp)),
            ) {
                MinimalTransportRow(state, landscape = landscape, hitRegistry = hitRegistry, theaterStyle = false)
            }
        }

        // 3. Borderless Bottom Dock (or lower Obsidian theatre canvas for 16:9 portrait)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = bottomSafeStart, end = bottomSafeEnd, bottom = bottomSafeBottom)
                .onGloballyPositioned { coords ->
                    state.chromeTopPx = coords.positionInRoot().y
                },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (horizontalInPortrait) {
                    // Calm lower theatre canvas: Scrubber -> Transport -> Minimal 5-action strip
                    SharedTimelineRow(state, hitRegistry, horizontalPadding = 4.dp)
                    Spacer(Modifier.height(10.dp))
                    MinimalTransportRow(state, landscape = false, hitRegistry = hitRegistry, theaterStyle = true)
                    Spacer(Modifier.height(14.dp))
                    MinimalBottomStrip(state, landscape = false, compact = compact, hitRegistry = hitRegistry)
                } else {
                    SharedTimelineRow(state, hitRegistry, horizontalPadding = 4.dp)
                    Spacer(Modifier.height(2.dp))
                    MinimalBottomStrip(state, landscape = landscape, compact = compact, hitRegistry = hitRegistry)
                }
            }
        }
    }
}

@Composable
private fun MinimalTopBar(
    state: Player4State,
    landscape: Boolean,
    compact: Boolean,
    hitRegistry: ChromeHitRegistry,
    onExit: () -> Unit,
) {
    val decoderActive = state.decoderKind != DecoderInfo.Kind.UNKNOWN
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
            iconSize = 24.dp,
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 2.dp, end = 6.dp),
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
            // Quiet cinema metadata + tappable HW/SW decoder trigger right under title (zero extra bar clutter)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 1.dp),
            ) {
                if (landscape) {
                    Text(
                        text = state.videoMetadataSubtitle(),
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (state.entries.size > 1) {
                    Text(
                        text = "${state.queueIndex + 1} / ${state.entries.size}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                StylePreviewBadge(PlayerStyle.CINEMATIC_MINIMAL)
            }
        }

        // Right-side quiet controls: Tappable HW/SW badge, PiP (when supported), Lock, More
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Tappable subtle HW/SW decoder pill (48 dp hit target)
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
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrandText.copy(alpha = 0.10f))
                        .border(
                            width = 1.dp,
                            color = if (decoderActive) BrandCyan.copy(alpha = 0.55f) else Player4Palette.glassBorder,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.decoderBadgeText(),
                        color = if (decoderActive) BrandCyan else BrandText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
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
                id = ChromeActionId.LOCK,
                label = if (state.locked) "Unlock screen" else "Lock screen",
                icon = if (state.locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                hitRegistry = hitRegistry,
                onClick = { state.toggleLock() },
                tint = if (state.locked) BrandCyan else BrandText,
                iconSize = 21.dp,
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
}

@Composable
private fun MinimalTransportRow(
    state: Player4State,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
    theaterStyle: Boolean,
) {
    val hasQueueNav = state.entries.size > 1
    val gap = if (landscape) 30.dp else 16.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        if (hasQueueNav) {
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
            iconSize = if (landscape) 32.dp else 28.dp,
            width = 52.dp,
            height = 52.dp,
        )
        // Center hero Play/Pause: weightless translucent disc in landscape, glowing cyan ring in portrait theatre
        Box(
            modifier = Modifier
                .size(if (landscape) 68.dp else 62.dp)
                .clip(CircleShape)
                .background(if (theaterStyle) BrandCyan.copy(alpha = 0.14f) else BrandNavy.copy(alpha = 0.34f))
                .border(
                    width = if (theaterStyle) 2.dp else 1.2.dp,
                    color = if (theaterStyle) BrandCyan else Color.White.copy(alpha = 0.34f),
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
                tint = BrandText,
                modifier = Modifier.size(if (landscape) 40.dp else 34.dp),
            )
        }
        ChromeIconAction(
            id = ChromeActionId.FORWARD,
            label = SeekStepPresentation.forwardLabel(state.seekStepS),
            icon = forwardIconFor(state.seekStepS),
            hitRegistry = hitRegistry,
            onClick = { state.seekBy(state.seekStepS) },
            iconSize = if (landscape) 32.dp else 28.dp,
            width = 52.dp,
            height = 52.dp,
        )
        if (hasQueueNav) {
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

/** Borderless 5-action bottom strip — calm, spacious, >= 48 dp touch targets, zero pill wall. */
@Composable
private fun MinimalBottomStrip(
    state: Player4State,
    landscape: Boolean,
    compact: Boolean,
    hitRegistry: ChromeHitRegistry,
) {
    val audioLang = state.activeAudioLangShort()
    val audioLabel = if (landscape) {
        if (state.audioGroups.size > 1 && audioLang != null) "Audio · ${state.activeAudioDisplayName().substringBefore(' ')}"
        else "Audio"
    } else {
        if (state.audioGroups.size > 1 && audioLang != null) "Audio $audioLang" else "Audio"
    }
    val subActive = state.selectedSubtitle != null && !state.debugSubtitlesDisabled()
    val subLabel = if (landscape) {
        if (subActive) "Subs · On" else "Subs · Off"
    } else {
        "Subs"
    }
    val speedLabel = formatSpeedCompact(state.speed)
    val fitLabel = fitDisplayLabel(state)

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (landscape) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
    ) {
        MinimalActionItem(
            modifier = Modifier.weight(1f),
            id = ChromeActionId.AUDIO,
            label = audioLabel,
            contentDesc = "Audio track ${state.activeAudioDisplayName()}",
            icon = Icons.Rounded.Audiotrack,
            active = state.audioGroups.size > 1,
            landscape = landscape,
            hitRegistry = hitRegistry,
            onClick = { state.showDialog(PlayerDialog.AudioTrack) },
        )
        MinimalActionItem(
            modifier = Modifier.weight(1f),
            id = ChromeActionId.SUBTITLE,
            label = subLabel,
            contentDesc = if (subActive) "Subtitles on" else "Subtitles off",
            icon = Icons.Rounded.Subtitles,
            active = subActive,
            landscape = landscape,
            hitRegistry = hitRegistry,
            onClick = { state.showDialog(PlayerDialog.SubtitleTrack) },
        )
        MinimalActionItem(
            modifier = Modifier.weight(1f),
            id = ChromeActionId.SPEED,
            label = speedLabel,
            contentDesc = "Playback speed $speedLabel",
            icon = Icons.Rounded.Speed,
            active = kotlin.math.abs(state.speed - 1f) > 0.01f,
            landscape = landscape,
            hitRegistry = hitRegistry,
            onClick = { state.showDialog(PlayerDialog.Speed) },
        )
        MinimalActionItem(
            modifier = Modifier.weight(1f),
            id = ChromeActionId.FIT_FILL,
            label = fitLabel,
            contentDesc = "Display mode $fitLabel",
            icon = fitDisplayIcon(state),
            active = state.zoomMode != ZoomMode.FIT,
            landscape = landscape,
            hitRegistry = hitRegistry,
            onClick = { state.cycleFitFillZoom() },
        )
        MinimalActionItem(
            modifier = Modifier.weight(1f),
            id = ChromeActionId.ROTATE,
            label = "Rotate",
            contentDesc = "Rotate screen",
            icon = Icons.Rounded.ScreenRotation,
            active = false,
            landscape = landscape,
            hitRegistry = hitRegistry,
            onClick = { state.toggleManualOrientation(landscape) },
        )
    }
}

@Composable
private fun MinimalActionItem(
    modifier: Modifier,
    id: ChromeActionId,
    label: String,
    contentDesc: String,
    icon: ImageVector,
    active: Boolean,
    landscape: Boolean,
    hitRegistry: ChromeHitRegistry,
    onClick: () -> Unit,
) {
    val tint = if (active) BrandCyan else BrandText.copy(alpha = 0.90f)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .registerHit(hitRegistry, id)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = contentDesc
                onClick(label = contentDesc) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (landscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    color = tint,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(3.dp))
                Text(
                    text = label,
                    color = if (active) BrandCyan else BrandText.copy(alpha = 0.80f),
                    fontSize = 10.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
