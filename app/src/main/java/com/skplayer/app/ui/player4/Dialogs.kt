@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.playback.StereoMode
import kotlin.math.roundToInt

/**
 * Clean, single-level categorized overflow sheet replacing the old 2-level nested drawer with
 * duplicated Settings/AV Sync rows and dead "not available" stubs (UX-07).
 *
 * Stacked above `playerGestures` in [PlayerScreen] so touches never fall through.
 */
@Composable
fun DrawerOverlay(state: Player4State) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val useSideSheet = PlayerResponsivePolicy.useSideSheet(landscape, configuration.screenWidthDp)
    val sheetWidth = PlayerResponsivePolicy.sideSheetWidthDp(configuration.screenWidthDp).dp

    if (state.drawerOpen) {
        BackHandler { state.closeDrawer() }
    }

    AnimatedVisibility(
        visible = state.drawerOpen,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(140)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { state.closeDrawer() },
                ),
        )
    }

    AnimatedVisibility(
        visible = state.drawerOpen,
        enter = if (useSideSheet) slideInHorizontally(tween(220)) { it } else slideInVertically(tween(220)) { it },
        exit = if (useSideSheet) slideOutHorizontally(tween(160)) { it } else slideOutVertically(tween(160)) { it },
    ) {
        // Unified calm balanced-graphite sheets (no harsh black boxes or neon outlines)
        val surfaceColor = BrandPanel.copy(alpha = 0.96f)
        val shape = when {
            useSideSheet -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
            else -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        }
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(if (useSideSheet) Alignment.CenterEnd else Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .then(
                        if (useSideSheet) {
                            Modifier
                                .width(sheetWidth)
                                .fillMaxHeight()
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = (configuration.screenHeightDp * 0.76f).dp)
                        }
                    )
                    .clip(shape)
                    .background(surfaceColor)
                    .border(0.5.dp, Player4Palette.glassBorder, shape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                if (!useSideSheet) {
                    Box(
                        Modifier
                            .padding(top = 8.dp)
                            .align(Alignment.CenterHorizontally)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f)),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 18.dp, end = 6.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Player Tools",
                        color = BrandText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    SheetCloseButton { state.closeDrawer() }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Player4Palette.glassBorder))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = useSideSheet)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                ) {
                    SettingsGroup("Playback")
                    DrawerActionRow(Icons.Rounded.Speed, "Playback speed", formatSpeedLabel(state.speed)) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Speed)
                    }
                    DrawerActionRow(
                        Icons.Rounded.Repeat,
                        "A-B Repeat",
                        if (state.abStartMs >= 0 && state.abEndMs > state.abStartMs) "Active" else null,
                    ) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.AbRepeat)
                    }
                    DrawerActionRow(
                        Icons.Rounded.RepeatOne,
                        "Loop one",
                        selected = state.loopMode == LoopMode.ONE,
                    ) {
                        state.chooseLoop(if (state.loopMode == LoopMode.ONE) LoopMode.OFF else LoopMode.ONE)
                    }
                    DrawerActionRow(
                        Icons.Rounded.Repeat,
                        "Loop all",
                        selected = state.loopMode == LoopMode.ALL,
                    ) {
                        state.chooseLoop(if (state.loopMode == LoopMode.ALL) LoopMode.OFF else LoopMode.ALL)
                    }
                    DrawerActionRow(
                        Icons.Rounded.Shuffle,
                        "Shuffle queue",
                        selected = state.shuffle,
                    ) {
                        state.toggleShuffle()
                    }
                    DrawerActionRow(
                        Icons.Rounded.Bedtime,
                        "Sleep timer",
                        if (state.sleepTimerMinutes > 0) "${state.sleepTimerMinutes} min" else "Off",
                    ) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.SleepTimer)
                    }

                    SettingsGroup("Audio & Subtitles")
                    DrawerActionRow(Icons.Rounded.Audiotrack, "Audio track", state.activeAudioDisplayName()) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.AudioTrack)
                    }
                    DrawerActionRow(
                        Icons.Rounded.GraphicEq,
                        "Sound boost",
                        if (state.boostDb > 0f) "+${state.boostDb.toInt()} dB" else "Off",
                    ) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.SoundBoost)
                    }
                    DrawerActionRow(Icons.Rounded.Equalizer, "Equalizer") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Equalizer)
                    }
                    DrawerActionRow(Icons.Rounded.Tune, "Stereo mode", state.stereoMode.label) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Stereo)
                    }
                    DrawerActionRow(
                        Icons.Rounded.Tune,
                        "A/V sync",
                        if (state.audioOffsetMs == 0L) "0 ms" else "+${state.audioOffsetMs} ms",
                    ) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.AvSync)
                    }
                    DrawerActionRow(Icons.Rounded.Subtitles, "Subtitles & styling") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.SubtitleTrack)
                    }

                    SettingsGroup("Display & Queue")
                    DrawerActionRow(Icons.Rounded.AspectRatio, "Aspect ratio & zoom", state.aspect.label) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.AspectRatio)
                    }
                    DrawerActionRow(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        "Queue",
                        "${state.queueIndex + 1} / ${state.entries.size}",
                    ) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Queue)
                    }
                    if (state.pipSupported) {
                        DrawerActionRow(Icons.Rounded.PictureInPictureAlt, "Picture-in-Picture") {
                            state.enterPip()
                        }
                    }

                    SettingsGroup("File & Settings")
                    DrawerActionRow(Icons.Rounded.Info, "Media information") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.VideoInfo)
                    }
                    DrawerActionRow(Icons.Rounded.Star, "Premium tools") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.PremiumTools)
                    }
                    DrawerActionRow(Icons.Rounded.Settings, "Player settings") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Settings)
                    }
                    DrawerActionRow(Icons.Rounded.Share, "Share") {
                        state.closeDrawer(); state.shareCurrent()
                    }
                    DrawerActionRow(Icons.Rounded.Edit, "Rename") {
                        state.closeDrawer(); state.showDialog(PlayerDialog.Rename)
                    }
                    // UX-04: Always confirm in-app before deleting a video from the player.
                    DrawerActionRow(Icons.Rounded.Delete, "Delete video", danger = true) {
                        state.closeDrawer(); state.showDialog(PlayerDialog.ConfirmDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionRow(
    icon: ImageVector,
    label: String,
    trailing: String? = null,
    selected: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val fg = when {
        danger -> Color(0xFFFF6B6B)
        selected -> BrandCyan
        else -> BrandText
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) fg else if (selected) BrandCyan else TextSecondary, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            color = fg,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                text = trailing,
                color = if (selected) BrandCyan else TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun PlayerDialogs(state: Player4State) {
    val dialog = state.dialog ?: return
    @Suppress("UNUSED_VARIABLE") val revisionKey = state.dialogRevision
    when (dialog) {
        PlayerDialog.AudioTrack -> AudioTrackDialog(state)
        PlayerDialog.AdvancedAudio -> AdvancedAudioDialog(state)
        PlayerDialog.SubtitleTrack -> SubtitleTrackDialog(state)
        PlayerDialog.Decoder -> DecoderDialog(state)
        PlayerDialog.Settings -> PlayerSettingsDialog(state)
        PlayerDialog.SettingsPlayback -> SettingsPlaybackDialog(state)
        PlayerDialog.SettingsGestures -> SettingsGesturesDialog(state)
        PlayerDialog.SettingsCustomization -> SettingsCustomizationDialog(state)
        PlayerDialog.SettingsAdvanced -> SettingsAdvancedDialog(state)

        PlayerDialog.Speed -> SpeedDialog(state)
        PlayerDialog.AspectRatio -> AspectRatioDialog(state)
        PlayerDialog.Queue -> QueueDialog(state)

        PlayerDialog.VideoZoom -> VideoZoomDialog(state)
        PlayerDialog.SoundBoost -> AdvancedAudioDialog(state)
        PlayerDialog.Equalizer -> EqualizerDialog(state)
        PlayerDialog.PremiumTools -> PremiumPlayerDialog(state)
        PlayerDialog.Stereo -> DialogShell("Stereo mode · PCM 16-bit", { state.dismissDialog() }) {
            StereoMode.entries.forEach { mode ->
                OptionRow(mode.label, state.stereoMode == mode) {
                    state.stereoMode = mode
                    state.dismissDialog()
                }
            }
        }
        PlayerDialog.SubtitleStyle, PlayerDialog.SubtitlePanel -> SubtitleStyleDialog(state)
        PlayerDialog.SubtitleSync -> SyncDialog(state, subtitle = true)
        PlayerDialog.AvSync -> SyncDialog(state, subtitle = false)
        PlayerDialog.VideoInfo, PlayerDialog.Properties -> VideoInfoDialog(state)
        PlayerDialog.SleepTimer -> SleepTimerDialog(state)
        PlayerDialog.AbRepeat -> AbRepeatDialog(state)
        PlayerDialog.Rename -> RenameDialog(state)
        PlayerDialog.ConfirmDelete -> ConfirmDeleteDialog(state)
        is PlayerDialog.SpecOnly -> SpecDialog(dialog.title, dialog.detail) { state.dismissDialog() }
    }
}

/**
 * Unified responsive sheet container (UX-02):
 * - Landscape & tablets: translucent right-anchored side sheet (video stays visible on left).
 * - Portrait phones: rounded bottom sheet in thumb reach with top drag handle.
 * - Adapts surface styling to the active [PlayerStyle] (Minimal / Modern / Power).
 * - Stacked directly above `playerGestures` inside [PlayerScreen] — no blocking modal box!
 */
@Composable
internal fun DialogShell(
    title: String,
    onClose: () -> Unit,
    headerExtra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScopeHolder.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val useSideSheet = PlayerResponsivePolicy.useSideSheet(landscape, configuration.screenWidthDp)
    val sheetWidth = PlayerResponsivePolicy.sideSheetWidthDp(configuration.screenWidthDp).dp

    // Unified calm balanced-graphite sheets across all 3 styles (clean, restrained, unobstructed)
    val surfaceColor = BrandPanel.copy(alpha = 0.96f)
    val shape = when {
        useSideSheet -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        else -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    }

    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize()) {
        // Scrim: tapping outside the sheet dismisses cleanly
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (useSideSheet) 0.26f else 0.44f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                )
                .semantics { contentDescription = "Close $title" },
        )

        Column(
            modifier = Modifier
                .align(if (useSideSheet) Alignment.CenterEnd else Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .then(
                    if (useSideSheet) {
                        Modifier
                            .width(sheetWidth)
                            .fillMaxHeight()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = (configuration.screenHeightDp * 0.74f).dp)
                    }
                )
                .clip(shape)
                .background(surfaceColor)
                .border(0.5.dp, Player4Palette.glassBorder, shape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            if (!useSideSheet) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                )
            }
            if (headerExtra != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { headerExtra() }
                    SheetCloseButton(onClose)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .padding(start = 18.dp, end = 6.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        color = BrandText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    SheetCloseButton(onClose)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Player4Palette.glassBorder))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = useSideSheet)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 4.dp, bottom = 16.dp),
            ) {
                ColumnScopeHolder.content()
            }
        }
    }
}

@Composable
private fun SheetCloseButton(onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClose)
            .semantics { contentDescription = "Close" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

/** Lightweight focused Audio track selector (applies immediately & dismisses). */
@Composable
private fun AudioTrackDialog(state: Player4State) {
    val savedForClip = state.isAudioTrackSavedForClip()
    val cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN
    val audioExplicitlyDisabled = state.isAudioExplicitlyDisabled()
    val unsupportedNotice = state.unsupportedAudioNotice()
    DialogShell("Audio", onClose = { state.dismissDialog() }) {
        if (state.audioGroups.isEmpty()) {
            Text(
                "No audio tracks in this clip",
                color = TextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        if (unsupportedNotice != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BoostAmber.copy(alpha = 0.14f))
                    .border(1.dp, BoostAmber.copy(alpha = 0.40f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = unsupportedNotice,
                    color = BoostAmber,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }
        }
        state.audioGroups.forEachIndexed { index, track ->
            val selected = state.selectedAudio == index && track.supported
            val sub = buildList {
                if (!track.supported) add("Unsupported on this device")
                if (selected && savedForClip) add("Saved for this video")
                if (track.channelCount > 0) {
                    add(
                        when (track.channelCount) {
                            1 -> "Mono"
                            2 -> "Stereo"
                            6 -> "5.1 Surround"
                            8 -> "7.1 Surround"
                            else -> "${track.channelCount} ch"
                        }
                    )
                }
                friendlyMimeLabel(track.mimeType)?.let { add(it) }
            }.joinToString(" · ").takeIf { it.isNotEmpty() }
            SelectableTrackRow(
                label = track.label,
                subtitle = sub,
                selected = selected,
                cardStyle = cardStyle,
                onClick = { state.selectAudio(track) },
            )
        }
        SelectableTrackRow(
            label = "Disable audio",
            subtitle = when {
                audioExplicitlyDisabled -> "Audio muted"
                state.audioGroups.isNotEmpty() && state.audioGroups.none { it.supported } ->
                    "No playable audio decoder on this device"
                else -> null
            },
            selected = audioExplicitlyDisabled || (state.selectedAudio == null && state.audioGroups.all { it.supported }),
            cardStyle = cardStyle,
            onClick = { state.selectAudio(null) },
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(1.dp)
                .background(Player4Palette.glassBorder),
        )
        SettingsNavRow(
            title = "Advanced audio settings",
            subtitle = buildString {
                append(if (state.volumeBoostEnabled) "Volume boost on" else "Volume boost off")
                append(" · Equalizer · Stereo · A/V sync")
            },
            onClick = { state.showDialog(PlayerDialog.AdvancedAudio) },
        )
    }
}

/** Focused Advanced Audio sheet: Volume Boost (0–200%), Equalizer, Stereo, and A/V Sync. */
@Composable
private fun AdvancedAudioDialog(state: Player4State) {
    val boostActive = state.volumeBoostEnabled && state.audioRouteSafety.boostPermitted && state.boostAvailable
    DialogShell("Advanced audio", onClose = { state.dismissDialog() }) {
        SettingsGroup("Volume Boost (0–200%)")
        ToggleOptionRow("Allow volume boost up to 200%", state.volumeBoostEnabled) {
            state.setVolumeBoostEnabled(!state.volumeBoostEnabled)
        }
        val statusText = when {
            !state.volumeBoostEnabled -> "Normal system volume only (0–100%). Default off for hearing safety."
            state.audioRouteSafety == AudioRouteSafety.UNSAFE_EXTERNAL_DEVICE ->
                "Paused while headphones, USB, Bluetooth, or external audio are connected."
            state.audioRouteSafety == AudioRouteSafety.UNSAFE_UNKNOWN_ROUTE ->
                "Paused — built-in speaker route could not be verified on this device."
            !state.boostAvailable -> "Unavailable on this output: ${state.audioFxError() ?: "start playback first"}."
            state.volumePercent > 100 -> "Active at ${state.volumePercent}% (+${"%.1f".format(state.boostDb)} dB · ${"%.2f".format(SuperBoost.gainFactor(state.boostDb))}×)"
            else -> "Ready · Swipe volume up past 100% or adjust below (built-in speaker only)."
        }
        Text(
            text = statusText,
            color = if (state.volumePercent > 100) BoostAmber else TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        if (boostActive) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Current volume", color = BrandText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(
                        "${state.volumePercent}%",
                        color = if (state.volumePercent > 100) BoostAmber else BrandCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = state.volumePercent.toFloat().coerceIn(0f, 200f),
                    onValueChange = { state.setVolumePercent(it.roundToInt(), showHud = false) },
                    valueRange = 0f..200f,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(100, 135, 170, 200).forEach { pct ->
                        val sel = kotlin.math.abs(state.volumePercent - pct) <= 5
                        Chip("$pct%", sel, Modifier.weight(1f)) {
                            state.setVolumePercent(pct, showHud = true)
                        }
                    }
                }
                if (SuperBoost.clippingRisk(state.boostDb)) {
                    Text(
                        "High boost (+${"%.1f".format(state.boostDb)} dB): capped at +${SuperBoost.MAX_DB.toInt()} dB with no DSP limiter — lower volume if audio distorts.",
                        color = BoostAmber,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (state.boostDb > 0f) {
                    Spacer(Modifier.height(6.dp))
                    OptionRow("Reset boost to 100%", false) { state.resetVolumeBoost() }
                }
            }
        }

        SettingsGroup("Audio Processing")
        SettingsNavRow(
            "Equalizer",
            when {
                state.eqAvailable -> "5-band EQ & presets"
                state.processOwned -> "Managed by background audio engine"
                else -> "Unavailable on current session"
            },
        ) {
            state.showDialog(PlayerDialog.Equalizer)
        }
        SettingsNavRow("Stereo mode", state.stereoMode.label) {
            state.showDialog(PlayerDialog.Stereo)
        }
        SettingsNavRow(
            "A/V sync",
            if (state.audioOffsetMs == 0L) "0 ms" else "+${state.audioOffsetMs} ms",
        ) {
            state.showDialog(PlayerDialog.AvSync)
        }
    }
}

/** Lightweight focused Subtitle track selector (applies immediately & dismisses). */
@Composable
private fun SubtitleTrackDialog(state: Player4State) {
    val cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN
    val subDisabled = state.selectedSubtitle == null || state.debugSubtitlesDisabled()
    DialogShell("Subtitles", onClose = { state.dismissDialog() }) {
        SelectableTrackRow(
            label = "Off",
            subtitle = if (subDisabled) "Subtitles disabled" else null,
            selected = subDisabled,
            cardStyle = cardStyle,
            onClick = { state.selectSubtitle(null) },
        )
        if (state.subtitleGroups.isEmpty()) {
            Text(
                "No subtitle tracks detected. Sidecar .srt, .vtt or .ass files next to a video load automatically.",
                color = TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        } else {
            state.subtitleGroups.forEachIndexed { index, track ->
                val selected = !subDisabled && state.selectedSubtitle == index
                SelectableTrackRow(
                    label = track.label,
                    subtitle = friendlyMimeLabel(track.mimeType),
                    selected = selected,
                    cardStyle = cardStyle,
                    onClick = { state.selectSubtitle(track) },
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(1.dp)
                .background(Player4Palette.glassBorder),
        )
        SettingsNavRow(
            title = "Advanced subtitle settings",
            subtitle = "Size ${(state.subtitleSize * 100).roundToInt()}% · Colours · Timing sync",
            onClick = { state.showDialog(PlayerDialog.SubtitleStyle) },
        )
    }
}

/** Lightweight focused Decoder selector (Auto / Hardware / Software + truthful active readout). */
@Composable
private fun DecoderDialog(state: Player4State) {
    val activeLabel = when (state.decoderKind) {
        DecoderInfo.Kind.HARDWARE -> "Hardware active"
        DecoderInfo.Kind.SOFTWARE -> "Software active"
        DecoderInfo.Kind.UNKNOWN -> "Initializing…"
    }
    val cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN

    DialogShell("Decoder", onClose = { state.dismissDialog() }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BrandPanel2.copy(alpha = 0.72f))
                .border(1.dp, Player4Palette.glassBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Active decoder", color = TextSecondary, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Text(
                activeLabel,
                color = if (state.decoderKind == DecoderInfo.Kind.HARDWARE) BrandCyan else BrandText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        DecoderMode.entries.forEach { mode ->
            SelectableTrackRow(
                label = mode.label,
                subtitle = mode.summary,
                selected = state.decoderMode == mode,
                cardStyle = cardStyle,
                onClick = { state.setDecoderMode(mode) },
            )
        }
        Text(
            "Media3 automatically falls back if a stream is unsupported by a hardware codec. Switching HW/SW preserves your exact position, audio, and subtitles.",
            color = TextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .height(1.dp)
                .background(Player4Palette.glassBorder),
        )
        SettingsNavRow(
            title = "Technical codec info",
            subtitle = state.decoderName ?: "Codec name, resolution & audio format",
            onClick = { state.showDialog(PlayerDialog.VideoInfo) },
        )
    }
}

/** Simplified 4-section Player Settings menu (Playback · Gestures · Player customization · Advanced). */
@Composable
private fun PlayerSettingsDialog(state: Player4State) {
    val custom = state.customization
    DialogShell("Player Settings", onClose = { state.dismissDialog() }) {
        SettingsNavRow(
            title = "Playback",
            subtitle = "Speed ${formatSpeedLabel(state.speed)} · Resume · Orientation · Sleep",
            onClick = { state.showDialog(PlayerDialog.SettingsPlayback) },
        )
        SettingsNavRow(
            title = "Gestures",
            subtitle = "Seek ${state.seekStepS}s · Auto-hide ${state.autoHideMs / 1000.0}s · Volume boost",
            onClick = { state.showDialog(PlayerDialog.SettingsGestures) },
        )
        SettingsNavRow(
            title = "Player customization",
            subtitle = "Controls: ${custom.controlsPosition.label} · Show/hide buttons",
            onClick = { state.showDialog(PlayerDialog.SettingsCustomization) },
        )
        SettingsNavRow(
            title = "Advanced settings",
            subtitle = "Decoder: ${state.decoderMode.shortLabel} · Codec info · Audio & Subs",
            onClick = { state.showDialog(PlayerDialog.SettingsAdvanced) },
        )
    }
}

@Composable
private fun SettingsPlaybackDialog(state: Player4State) {
    DialogShell("Playback", onClose = { state.dismissDialog() }) {
        Text("Orientation", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Auto", state.orientationLock == 0, Modifier.weight(1f)) { state.orientationLock = 0 }
            Chip("Portrait", state.orientationLock == 1, Modifier.weight(1f)) { state.orientationLock = 1 }
            Chip("Landscape", state.orientationLock == 2, Modifier.weight(1f)) { state.orientationLock = 2 }
        }
        ToggleOptionRow("Resume playback", state.resumeEnabled) {
            state.resumeEnabled = !state.resumeEnabled
            state.showToast(if (state.resumeEnabled) "Resume on" else "Resume off")
        }
        ToggleOptionRow("Auto play next", state.autoPlayNext) {
            state.autoPlayNext = !state.autoPlayNext
            state.showToast(if (state.autoPlayNext) "Auto play next on" else "Auto play next off")
        }
        ToggleOptionRow("Background audio", state.backgroundAudioEnabled()) {
            state.setBackgroundAudio(!state.backgroundAudioEnabled())
        }
        ToggleOptionRow("Keep screen on", state.keepScreenOn) { state.keepScreenOn = !state.keepScreenOn }
        SettingsNavRow("Playback speed", formatSpeedLabel(state.speed)) {
            state.showDialog(PlayerDialog.Speed)
        }
        SettingsNavRow("Aspect ratio & display", "${state.aspect.label} · ${fitDisplayLabel(state)}") {
            state.showDialog(PlayerDialog.AspectRatio)
        }
        SettingsNavRow(
            "A-B Repeat",
            if (state.abStartMs >= 0 && state.abEndMs > state.abStartMs) "Active" else "Off",
        ) {
            state.showDialog(PlayerDialog.AbRepeat)
        }
        SettingsNavRow(
            "Sleep timer",
            if (state.sleepTimerMinutes > 0) "${state.sleepTimerMinutes} min" else "Off",
        ) {
            state.showDialog(PlayerDialog.SleepTimer)
        }
    }
}

@Composable
private fun SettingsGesturesDialog(state: Player4State) {
    DialogShell("Gestures", onClose = { state.dismissDialog() }) {
        Text("Double-tap & seek button step", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30).forEach { s ->
                Chip("${s}s", state.seekStepS == s, Modifier.weight(1f)) { state.seekStepS = s }
            }
        }
        Text("Auto-hide controls", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2000L to "2 s", 3500L to "3.5 s", 5000L to "5 s").forEach { (ms, label) ->
                Chip(label, state.autoHideMs == ms, Modifier.weight(1f)) { state.autoHideMs = ms }
            }
        }
        ToggleOptionRow("Volume gesture boost (up to 200%)", state.volumeBoostEnabled) {
            state.setVolumeBoostEnabled(!state.volumeBoostEnabled)
        }
        OptionRow("Reset pinch zoom", false) {
            state.resetZoom()
            state.dismissDialog()
        }
        Text(
            "Left vertical swipe adjusts brightness. Right vertical swipe adjusts volume. Horizontal swipe seeks. Pinch to zoom.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SettingsCustomizationDialog(state: Player4State) {
    val custom = state.customization
    DialogShell("Player customization", onClose = { state.dismissDialog() }) {
        SettingsGroup("Playback control position")
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaybackControlsPosition.entries.forEach { pos ->
                Chip(pos.label, custom.controlsPosition == pos, Modifier.weight(1f)) {
                    state.updateCustomization { it.copy(controlsPosition = pos) }
                }
            }
        }
        SettingsGroup("Visible controls")
        ToggleOptionRow("Rotate button", custom.showRotate) {
            state.updateCustomization { it.copy(showRotate = !it.showRotate) }
        }
        ToggleOptionRow("Fit / Fill button", custom.showFit) {
            state.updateCustomization { it.copy(showFit = !it.showFit) }
        }
        ToggleOptionRow("Picture-in-Picture button", custom.showPip) {
            state.updateCustomization { it.copy(showPip = !it.showPip) }
        }
        ToggleOptionRow("Speed button", custom.showSpeed) {
            state.updateCustomization { it.copy(showSpeed = !it.showSpeed) }
        }
        ToggleOptionRow("Previous / Next buttons", custom.showPrevNext) {
            state.updateCustomization { it.copy(showPrevNext = !it.showPrevNext) }
        }
        ToggleOptionRow("10s Rewind / Forward buttons", custom.showSeekButtons) {
            state.updateCustomization { it.copy(showSeekButtons = !it.showSeekButtons) }
        }
        ToggleOptionRow("Audio & Decoder status indicators", custom.showStatusIndicators) {
            state.updateCustomization { it.copy(showStatusIndicators = !it.showStatusIndicators) }
        }
        Spacer(Modifier.height(6.dp))
        OptionRow("Reset to default", false) { state.resetCustomization() }
        Text(
            "Essential controls (Play/Pause, Lock, Seek bar, Audio, Subtitles, Playlist, Settings) remain reachable at all times.",
            color = TextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SettingsAdvancedDialog(state: Player4State) {
    DialogShell("Advanced settings", onClose = { state.dismissDialog() }) {
        SettingsNavRow("Decoder", "${state.decoderMode.label} (${state.decoderBadgeText()})") {
            state.showDialog(PlayerDialog.Decoder)
        }
        SettingsNavRow("Advanced audio", if (state.volumeBoostEnabled) "Boost enabled · EQ · A/V sync" else "Volume boost · EQ · A/V sync") {
            state.showDialog(PlayerDialog.AdvancedAudio)
        }
        SettingsNavRow("Advanced subtitles", "Style, size, colours & timing") {
            state.showDialog(PlayerDialog.SubtitleStyle)
        }
        SettingsNavRow("Technical codec info", state.decoderName ?: "Video & audio stream specs") {
            state.showDialog(PlayerDialog.VideoInfo)
        }
        SettingsNavRow("Premium tools", if (state.premiumTools.active) "Video profiles, hold speed & diagnostics" else "Preview Premium options") {
            state.showDialog(PlayerDialog.PremiumTools)
        }
        SettingsGroup("Video file")
        OptionRow("Share video", false) { state.dismissDialog(); state.shareCurrent() }
        OptionRow("Rename video", false) { state.showDialog(PlayerDialog.Rename) }
        OptionRow("Delete video", false) { state.showDialog(PlayerDialog.ConfirmDelete) }
    }
}

@Composable
internal fun SettingsNavRow(
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = BrandText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SpeedDialog(state: Player4State) {
    DialogShell("Playback Speed", onClose = { state.dismissDialog() }) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Speed", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    formatSpeedLabel(state.speed),
                    color = BrandCyan,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = state.speed,
                onValueChange = { state.applySpeed(it) },
                valueRange = Behaviour.SPEED_MIN..Behaviour.SPEED_MAX,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.5f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                    val sel = kotlin.math.abs(state.speed - v) < 0.02f
                    Chip(formatSpeedLabel(v), sel, Modifier.weight(1f)) { state.applySpeed(v) }
                }
            }
        }
    }
}

@Composable
private fun AspectRatioDialog(state: Player4State) {
    DialogShell("Aspect Ratio", onClose = { state.dismissDialog() }) {
        SettingsGroup("Display Mode")
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                ZoomMode.FIT to "Fit",
                ZoomMode.CROP to "Fill",
                ZoomMode.STRETCH to "Stretch",
                ZoomMode.FULL to "100%",
            ).forEach { (mode, label) ->
                Chip(label, state.zoomMode == mode, Modifier.weight(1f)) {
                    state.chooseZoomMode(mode)
                    state.showToast("Display: $label")
                }
            }
        }
        SettingsGroup("Aspect Ratio")
        AspectOption.entries.filter { it != AspectOption.CUSTOM }.forEach { option ->
            OptionRow(option.label, state.aspect == option) {
                state.chooseAspect(option)
                state.showToast("Aspect: ${option.label}")
                state.dismissDialog()
            }
        }
        val applyAll = !state.ephemeralSession && state.prefs.aspectForAll == state.aspect.name
        ToggleOptionRow("Apply to all videos", applyAll) {
            val next = !applyAll
            state.setAspectForAll(if (next) state.aspect else null)
            if (!state.ephemeralSession) {
                state.showToast(
                    if (next) "Applying ${state.aspect.label} to all videos" else "Aspect applies to this video only",
                )
            }
        }
    }
}

@Composable
private fun QueueDialog(state: Player4State) {
    DialogShell("Playlist", onClose = { state.dismissDialog() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${state.entries.size} item${if (state.entries.size == 1) "" else "s"}",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Chip(
                label = when (state.loopMode) {
                    LoopMode.OFF -> "Loop Off"
                    LoopMode.ONE -> "Loop One"
                    LoopMode.ALL -> "Loop All"
                },
                selected = state.loopMode != LoopMode.OFF,
            ) {
                val next = when (state.loopMode) {
                    LoopMode.OFF -> LoopMode.ALL
                    LoopMode.ALL -> LoopMode.ONE
                    LoopMode.ONE -> LoopMode.OFF
                }
                state.chooseLoop(next)
            }
            Chip("Shuffle", state.shuffle) { state.toggleShuffle() }
        }
        state.entries.forEachIndexed { index, clip ->
            val playingNow = clip.key == state.clip.key
            SelectableTrackRow(
                label = "${index + 1}. ${clip.title}",
                subtitle = if (playingNow) "Now playing" else clip.description.takeIf { it.isNotBlank() },
                selected = playingNow,
                cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN,
                onClick = {
                    state.playQueueItem(index)
                    state.dismissDialog()
                },
            )
        }
    }
}

/** Tiny receiver so the shell can host arbitrary rows without a BoxScope clash. */
object ColumnScopeHolder

@Composable
internal fun SelectableTrackRow(
    label: String,
    subtitle: String? = null,
    selected: Boolean,
    cardStyle: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        selected && cardStyle -> BrandCyan.copy(alpha = 0.16f)
        cardStyle -> BrandPanel2.copy(alpha = 0.55f)
        selected -> BrandCyan.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .heightIn(min = 50.dp)
            .clip(shape)
            .background(bg)
            .border(
                width = if (selected || cardStyle) 1.dp else 0.dp,
                color = if (selected) BrandCyan.copy(alpha = 0.65f) else if (cardStyle) Player4Palette.glassBorder else Color.Transparent,
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (selected) BrandCyan else BrandText,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = if (selected) BrandCyan.copy(alpha = 0.85f) else TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = BrandCyan,
                modifier = Modifier.padding(start = 8.dp).size(20.dp),
            )
        }
    }
}

@Composable
internal fun OptionRow(
    label: String,
    selected: Boolean,
    trailing: String? = null,
    info: Boolean = false,
    onClick: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(
                if (info) Modifier
                else Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            )
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (selected) BrandCyan else BrandText,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(
                trailing,
                color = TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = BrandCyan,
                modifier = Modifier.padding(start = 8.dp).size(20.dp),
            )
        }
    }
}

@Composable
internal fun ToggleOptionRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 18.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = BrandText,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun VideoZoomDialog(state: Player4State) {
    DialogShell("Video zoom", { state.dismissDialog() }) {
        ZoomMode.entries.forEach { mode ->
            OptionRow(mode.label, state.zoomMode == mode) {
                state.chooseZoomMode(mode)
                state.showToast("Zoom: ${mode.label}")
                state.dismissDialog()
            }
        }
    }
}

@Composable
private fun SleepTimerDialog(state: Player4State) {
    DialogShell("Sleep Timer", { state.dismissDialog() }) {
        val remaining = state.sleepRemainingMs()
        if (remaining > 0L) {
            Text(
                "Pauses in " + SleepTimerPolicy.remainingMinutesCeil(remaining) + " min (works in background audio)",
                color = BrandCyan,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }
        listOf(0, 15, 30, 45, 60, 90).forEach { minutes ->
            OptionRow(
                if (minutes == 0) "Off" else "$minutes min",
                state.sleepTimerMinutes == minutes,
            ) { state.setSleepTimer(minutes); state.dismissDialog() }
        }
    }
}

@Composable
private fun SpecDialog(title: String, detail: String, onClose: () -> Unit) {
    DialogShell(title, onClose) {
        Text(detail, color = TextSecondary, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

/** UX-25: Rename with Cancel button and inline validation error. */
@Composable
private fun RenameDialog(state: Player4State) {
    var text by remember { mutableStateOf(state.clip.title) }
    var error by remember { mutableStateOf<String?>(null) }
    DialogShell("Rename video", { state.dismissDialog() }) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; error = null },
            singleLine = true,
            label = { Text("File name", color = TextSecondary) },
            isError = error != null,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        )
        if (error != null) {
            Text(error.orEmpty(), color = Color(0xFFFF6B6B), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BrandPanel2)
                    .clickable(role = Role.Button) { state.dismissDialog() },
                contentAlignment = Alignment.Center,
            ) { Text("Cancel", color = BrandText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BrandCyan)
                    .clickable(role = Role.Button) {
                        val validation = com.skplayer.app.ui.b2.B2LibraryPolicy.renameError(text)
                        if (validation != null) {
                            error = validation
                        } else if (state.renameCurrent(text)) {
                            state.dismissDialog()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text("Rename", color = Player4Palette.onCyan, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** UX-04: Explicit in-app confirmation sheet before deleting a video from the player. */
@Composable
private fun ConfirmDeleteDialog(state: Player4State) {
    DialogShell("Delete video?", { state.dismissDialog() }) {
        Text(
            state.clip.title,
            color = BrandText,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        Text(
            "This permanently deletes this video from your device. This action cannot be undone.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BrandPanel2)
                    .clickable(role = Role.Button) { state.dismissDialog() },
                contentAlignment = Alignment.Center,
            ) { Text("Cancel", color = BrandText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFC62828))
                    .clickable(role = Role.Button) {
                        state.dismissDialog()
                        state.deleteCurrent()
                    },
                contentAlignment = Alignment.Center,
            ) { Text("Delete", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun AbRepeatDialog(state: Player4State) {
    DialogShell("A - B Repeat", { state.dismissDialog() }) {
        OptionRow(
            "Set A", false,
            trailing = if (state.abStartMs >= 0) Player4State.format(state.abStartMs) else "not set",
        ) { state.setAbStart() }
        OptionRow(
            "Set B", false,
            trailing = if (state.abEndMs > state.abStartMs) Player4State.format(state.abEndMs) else "not set",
        ) { state.setAbEnd() }
        OptionRow("Clear", false, trailing = "off") { state.clearAb() }
        Text(
            if (state.abStartMs >= 0 && state.abEndMs > state.abStartMs)
                "Looping ${Player4State.format(state.abStartMs)} – ${Player4State.format(state.abEndMs)}"
            else "Playback loops between the two marks once both are set.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SettingsGroup(title: String) {
    Text(
        title.uppercase(),
        color = BrandCyan,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        modifier = Modifier
            .padding(start = 18.dp, top = 14.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
internal fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) BrandCyan else BrandPanel2)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Player4Palette.onCyan else BrandText,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SyncDialog(state: Player4State, subtitle: Boolean) {
    val title = if (subtitle) "Subtitle timing" else "A/V offset"
    val value = if (subtitle) state.subtitleOffsetMs else state.audioOffsetMs
    val step = if (subtitle) 100L else 50L
    DialogShell(title, onClose = { state.dismissDialog() }) {
        Text(
            if (subtitle) "Positive values show subtitles later." else "Positive values delay the audio.",
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        Text(
            text = if (subtitle) {
                (if (value >= 0) "+" else "") + value / 1000.0 + " s"
            } else {
                (if (value >= 0) "+" else "") + value + " ms"
            },
            color = BrandCyan,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // G7-06: the renderer can only delay audio (negative audio delay is a no-op).
            (if (subtitle) listOf(-5L, -1L, 1L, 5L) else listOf(1L, 2L, 4L, 10L)).forEach { n ->
                val delta = n * step
                val label = if (delta > 0) "+$delta" else "$delta"
                Chip(label, false, Modifier.weight(1f)) {
                    if (subtitle) state.nudgeSubtitleOffset(delta) else state.nudgeAudioOffset(delta)
                }
            }
        }
        OptionRow("Reset", false, trailing = "0") {
            if (subtitle) state.nudgeSubtitleOffset(-state.subtitleOffsetMs)
            else state.nudgeAudioOffset(-state.audioOffsetMs)
        }
        Text(
            "Applied at the next seek or stream start.",
            color = TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PremiumPlayerDialog(state: Player4State) {
    val tools = state.premiumTools
    DialogShell("Premium tools", { state.dismissDialog() }) {
        if (!tools.active) {
            Text(
                "Open Settings → SK Player Premium to unlock custom gestures, video profiles, saved EQ presets, and diagnostics.",
                color = BrandText,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(18.dp),
            )
            return@DialogShell
        }
        val hold = remember { androidx.compose.runtime.mutableFloatStateOf(tools.hold) }
        val drag = remember { androidx.compose.runtime.mutableIntStateOf(tools.drag) }
        OptionRow("Long press speed", false, "${hold.floatValue}×") {
            hold.floatValue = when (hold.floatValue) { 1.25f -> 1.5f; 1.5f -> 2f; else -> 1.25f }
            tools.hold = hold.floatValue
        }
        OptionRow("Full-width swipe", false, "${drag.intValue} s") {
            drag.intValue = when (drag.intValue) { 30 -> 60; 60 -> 120; else -> 30 }
            tools.drag = drag.intValue
        }
        OptionRow("Save profile for this video", false) {
            state.saveProfile(true)
            state.dismissDialog()
        }
        OptionRow("Remove video profile", false) {
            state.saveProfile(false)
            state.dismissDialog()
        }
        Text(
            "Profiles remember speed, aspect ratio and stereo mode. Save custom presets in Audio → Equalizer.",
            color = TextSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        val report = remember { mutableStateOf(state.streamBoostDiagnostics()) }
        OptionRow("Playback diagnostics", false, "Refresh") { report.value = state.streamBoostDiagnostics() }
        val fields = report.value.split(' ').associate { it.substringBefore('=') to it.substringAfter('=') }
        val labels = listOf(
            "sbVid" to "Video dimensions", "sbVidMime" to "Video format", "sbFrames" to "Frames rendered",
            "sbDrops" to "Frames dropped", "sbUnder" to "Audio underruns", "sbSyncN" to "Sync samples",
            "sbSyncAvgMs" to "Mean A/V offset (ms)", "sbBuf" to "Buffered (ms)",
            "sbBwKbps" to "Peak bandwidth (kbps)", "sbNet" to "Reconnect attempts", "sbCache" to "Cache active",
        )
        labels.forEach { (key, title) ->
            val value = if (key == "sbSyncAvgMs" && fields["sbSyncN"] == "0") null else fields[key]
            OptionRow(title, false, value ?: "—", info = true)
        }
    }
}

private fun friendlyMimeLabel(mime: String?): String? {
    val sub = mime?.substringAfter('/')?.lowercase() ?: return null
    return when {
        sub.contains("mp4a") || sub == "aac" -> "AAC"
        sub == "ac3" -> "AC-3 (Dolby Digital)"
        sub == "eac3" -> "E-AC-3 (Dolby Digital Plus)"
        sub == "eac3-joc" -> "E-AC-3 Atmos"
        sub == "ac4" -> "AC-4"
        sub == "vnd.dts" -> "DTS"
        sub == "vnd.dts.hd" -> "DTS-HD"
        sub == "true-hd" -> "Dolby TrueHD"
        sub == "opus" -> "Opus"
        sub == "mpeg" -> "MP3"
        sub == "flac" -> "FLAC"
        sub == "vorbis" -> "Vorbis"
        sub.contains("subrip") || sub.contains("media3-cues") -> "SRT"
        sub == "vtt" -> "VTT"
        sub.contains("ssa") || sub.contains("ass") -> "ASS"
        else -> sub.uppercase()
    }
}

private fun formatSpeedLabel(speed: Float): String {
    val clean = if (speed % 1f == 0f) speed.toInt().toString()
    else "%.2f".format(speed).trimEnd('0').trimEnd('.')
    return "${clean}×"
}
