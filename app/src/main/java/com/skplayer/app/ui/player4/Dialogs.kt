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
    val style = Player4Palette.activeStyle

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
        val surfaceColor = when (style) {
            PlayerStyle.PREMIUM_MODERN -> BrandPanel.copy(alpha = 0.90f)
            PlayerStyle.POWER_PLAYER -> BrandNavy.copy(alpha = 0.97f)
            PlayerStyle.CINEMATIC_MINIMAL -> BrandPanel.copy(alpha = 0.94f)
        }
        val borderColor = if (style == PlayerStyle.PREMIUM_MODERN) BrandCyan.copy(alpha = 0.28f) else Player4Palette.glassBorder
        val shape = when {
            useSideSheet && style == PlayerStyle.PREMIUM_MODERN -> RoundedCornerShape(20.dp)
            useSideSheet && style == PlayerStyle.POWER_PLAYER -> RoundedCornerShape(0.dp)
            useSideSheet -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
            else -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        }
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .align(if (useSideSheet) Alignment.CenterEnd else Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .then(
                        if (useSideSheet) {
                            Modifier
                                .padding(if (style == PlayerStyle.PREMIUM_MODERN) 10.dp else 0.dp)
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
                    .border(1.dp, borderColor, shape)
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
        PlayerDialog.AudioTrack,
        PlayerDialog.SubtitleTrack,
        PlayerDialog.Decoder,
        PlayerDialog.Settings -> TabbedInspectorSheet(state, dialog)

        PlayerDialog.Speed,
        PlayerDialog.AspectRatio,
        PlayerDialog.Queue -> TabbedPlaybackSheet(state, dialog)

        PlayerDialog.VideoZoom -> VideoZoomDialog(state)
        PlayerDialog.SoundBoost -> SoundBoostDialog(state)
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
        PlayerDialog.SubtitleStyle -> SubtitleStyleDialog(state)
        PlayerDialog.SubtitleSync -> SyncDialog(state, subtitle = true)
        PlayerDialog.AvSync -> SyncDialog(state, subtitle = false)
        PlayerDialog.VideoInfo, PlayerDialog.Properties -> VideoInfoDialog(state)
        PlayerDialog.SubtitlePanel -> SubtitleStyleDialog(state)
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
    val style = Player4Palette.activeStyle

    val surfaceColor = when (style) {
        PlayerStyle.PREMIUM_MODERN -> BrandPanel.copy(alpha = 0.90f)
        PlayerStyle.POWER_PLAYER -> BrandNavy.copy(alpha = 0.96f)
        PlayerStyle.CINEMATIC_MINIMAL -> BrandPanel.copy(alpha = 0.94f)
    }
    val borderColor = when (style) {
        PlayerStyle.PREMIUM_MODERN -> BrandCyan.copy(alpha = 0.30f)
        else -> Player4Palette.glassBorder
    }
    val shape = when {
        useSideSheet && style == PlayerStyle.PREMIUM_MODERN -> RoundedCornerShape(20.dp)
        useSideSheet && style == PlayerStyle.POWER_PLAYER -> RoundedCornerShape(0.dp)
        useSideSheet -> RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        else -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    }

    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize()) {
        // Scrim: tapping outside the sheet dismisses cleanly
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (useSideSheet) 0.28f else 0.48f))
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
                            .padding(if (style == PlayerStyle.PREMIUM_MODERN) 10.dp else 0.dp)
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
                .border(1.dp, borderColor, shape)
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

@Composable
private fun SheetTabBar(
    tabs: List<Pair<String, PlayerDialog>>,
    active: PlayerDialog,
    onSelect: (PlayerDialog) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { (label, target) ->
            val selected = active == target
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) BrandCyan.copy(alpha = 0.18f) else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) BrandCyan.copy(alpha = 0.55f) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .selectable(selected = selected, role = Role.Tab) { onSelect(target) }
                    .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) BrandCyan else TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Primary tabbed inspector: Audio | Subs | Decoder | Settings. */
@Composable
private fun TabbedInspectorSheet(state: Player4State, current: PlayerDialog) {
    val tabs = listOf(
        "Audio" to PlayerDialog.AudioTrack,
        "Subs" to PlayerDialog.SubtitleTrack,
        "Decoder" to PlayerDialog.Decoder,
        "Settings" to PlayerDialog.Settings,
    )
    val title = when (current) {
        PlayerDialog.AudioTrack -> "Audio Track"
        PlayerDialog.SubtitleTrack -> "Subtitles"
        PlayerDialog.Decoder -> "Decoder"
        else -> "Player Settings"
    }
    DialogShell(
        title = title,
        onClose = { state.dismissDialog() },
        headerExtra = {
            SheetTabBar(tabs = tabs, active = current) { next -> state.showDialog(next) }
        },
    ) {
        when (current) {
            PlayerDialog.AudioTrack -> AudioTrackTabContent(state)
            PlayerDialog.SubtitleTrack -> SubtitleTabContent(state)
            PlayerDialog.Decoder -> DecoderTabContent(state)
            else -> SettingsTabContent(state)
        }
    }
}

/** Secondary tabbed inspector: Speed | Aspect | Queue. */
@Composable
private fun TabbedPlaybackSheet(state: Player4State, current: PlayerDialog) {
    val tabs = listOf(
        "Speed" to PlayerDialog.Speed,
        "Aspect" to PlayerDialog.AspectRatio,
        "Queue" to PlayerDialog.Queue,
    )
    val title = when (current) {
        PlayerDialog.Speed -> "Playback Speed"
        PlayerDialog.AspectRatio -> "Aspect Ratio"
        else -> "Queue"
    }
    DialogShell(
        title = title,
        onClose = { state.dismissDialog() },
        headerExtra = {
            SheetTabBar(tabs = tabs, active = current) { next -> state.showDialog(next) }
        },
    ) {
        when (current) {
            PlayerDialog.Speed -> SpeedTabContent(state)
            PlayerDialog.AspectRatio -> AspectTabContent(state)
            else -> QueueTabContent(state)
        }
    }
}

@Composable
private fun AudioTrackTabContent(state: Player4State) {
    val savedForClip = state.isAudioTrackSavedForClip()
    val style = Player4Palette.activeStyle
    SettingsGroup("Audio tracks")
    if (state.audioGroups.isEmpty()) {
        Text(
            "No audio tracks in this clip",
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
    state.audioGroups.forEachIndexed { index, track ->
        val selected = state.selectedAudio == index
        val sub = buildList {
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
            cardStyle = style == PlayerStyle.PREMIUM_MODERN,
            onClick = { state.selectAudio(track) },
        )
    }
    SelectableTrackRow(
        label = "Disable",
        subtitle = if (state.selectedAudio == null) "Audio muted" else null,
        selected = state.selectedAudio == null,
        cardStyle = style == PlayerStyle.PREMIUM_MODERN,
        onClick = { state.selectAudio(null) },
    )

    // Inline Sound Boost + quick audio tools (available directly inside Audio tab)
    SettingsGroup("Sound Boost & Audio Tools")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Sound Boost", color = BrandText, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(
                if (state.boostDb > 0f) "+${state.boostDb.toInt()} dB" else "Off",
                color = if (state.boostDb > 0f) BrandCyan else TextSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = state.boostDb,
            onValueChange = { state.setBoostDb(it) },
            valueRange = 0f..SuperBoost.MAX_DB,
            steps = (SuperBoost.MAX_DB / SuperBoost.STEP_DB).toInt() - 1,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip("Equalizer", false, Modifier.weight(1f)) { state.showDialog(PlayerDialog.Equalizer) }
        Chip("Stereo", false, Modifier.weight(1f)) { state.showDialog(PlayerDialog.Stereo) }
        Chip("A/V Sync", state.audioOffsetMs != 0L, Modifier.weight(1f)) { state.showDialog(PlayerDialog.AvSync) }
    }
}

@Composable
private fun SubtitleTabContent(state: Player4State) {
    val style = Player4Palette.activeStyle
    val subDisabled = state.selectedSubtitle == null || state.debugSubtitlesDisabled()
    SettingsGroup("Subtitle tracks")
    SelectableTrackRow(
        label = "Off",
        subtitle = if (subDisabled) "Subtitles disabled" else null,
        selected = subDisabled,
        cardStyle = style == PlayerStyle.PREMIUM_MODERN,
        onClick = { state.selectSubtitle(null) },
    )
    if (state.subtitleGroups.isEmpty()) {
        Text(
            "No subtitle tracks detected. Sidecar .srt, .vtt or .ass files next to a video load automatically.",
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    } else {
        state.subtitleGroups.forEachIndexed { index, track ->
            val selected = !subDisabled && state.selectedSubtitle == index
            SelectableTrackRow(
                label = track.label,
                subtitle = friendlyMimeLabel(track.mimeType),
                selected = selected,
                cardStyle = style == PlayerStyle.PREMIUM_MODERN,
                onClick = { state.selectSubtitle(track) },
            )
        }
    }

    // Consolidated persisted subtitle styling & timing (UX-06)
    SettingsGroup("Typography & Timing")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Text size", color = BrandText, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${(state.subtitleSize * 100).roundToInt()}%", color = BrandCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = state.subtitleSize,
            onValueChange = { state.chooseSubtitleSize(it) },
            valueRange = 0.75f..1.6f,
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("White" to 0, "Yellow" to 1, "Cyan" to 2).forEach { (label, idx) ->
                Chip(label, state.subtitleColorIndex == idx, Modifier.weight(1f)) { state.chooseSubtitleColor(idx) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("No Box", state.subtitleBackgroundIndex == 0, Modifier.weight(1f)) { state.chooseSubtitleBackground(0) }
            Chip("Dark Box", state.subtitleBackgroundIndex == 1, Modifier.weight(1f)) { state.chooseSubtitleBackground(1) }
        }
    }
    ToggleOptionRow("Lift above controls", state.subtitleRaised) { state.subtitleRaised = !state.subtitleRaised }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Timing: " + (if (state.subtitleOffsetMs >= 0) "+" else "") + (state.subtitleOffsetMs / 1000.0) + " s",
            color = BrandText,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Chip("-0.1s", false) { state.nudgeSubtitleOffset(-100L) }
        Chip("+0.1s", false) { state.nudgeSubtitleOffset(100L) }
    }
}

@Composable
private fun DecoderTabContent(state: Player4State) {
    val preferSw = state.preferSoftwareDecoder
    val videoName = state.decoderName ?: "Initializing…"
    val audioName = state.audioDecoderName ?: "—"
    val audioFmt = state.exo.audioFormat
    val audioSummary = Player4MediaPolicy.audioSummary(
        audioFmt?.sampleMimeType,
        audioFmt?.channelCount ?: 0,
        audioFmt?.sampleRate ?: 0,
    )

    SettingsGroup("Active Engine")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BrandPanel2.copy(alpha = 0.72f))
            .border(1.dp, Player4Palette.glassBorder, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DecoderSpecLine(
            "Video Engine",
            state.decoderKind.label.replaceFirstChar { it.uppercase() },
            videoName,
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Player4Palette.glassBorder))
        DecoderSpecLine("Audio Engine", audioSummary, audioName)
    }

    SettingsGroup("Priority Selector")
    SelectableTrackRow(
        label = "Auto (Hardware first)",
        subtitle = "Recommended for battery & 4K",
        selected = !preferSw,
        cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN,
        onClick = {
            state.dismissDialog()
            if (preferSw) state.setPreferSoftwareDecoder(false)
        },
    )
    SelectableTrackRow(
        label = "Software first",
        subtitle = "Compatibility fallback mode",
        selected = preferSw,
        cardStyle = Player4Palette.activeStyle == PlayerStyle.PREMIUM_MODERN,
        onClick = {
            state.dismissDialog()
            if (!preferSw) state.setPreferSoftwareDecoder(true)
        },
    )
    Text(
        "Switching decoder priority rebuilds the player at the exact current position, preserving your audio track and subtitles.",
        color = TextSecondary,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

@Composable
private fun DecoderSpecLine(label: String, badge: String, component: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(badge, color = BrandText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = component,
            color = BrandCyan,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsTabContent(state: Player4State) {
    @Suppress("UNUSED_VARIABLE") val revisionKey = state.dialogRevision
    SettingsGroup("Controls")
    Text("Auto-hide controls", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(2000L to "2 s", 3500L to "3.5 s", 5000L to "5 s").forEach { (ms, label) ->
            Chip(label, state.autoHideMs == ms, Modifier.weight(1f)) { state.autoHideMs = ms }
        }
    }
    Text("Seek step", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15, 30).forEach { s ->
            Chip("${s}s", state.seekStepS == s, Modifier.weight(1f)) { state.seekStepS = s }
        }
    }
    Text("Orientation", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Auto", state.orientationLock == 0, Modifier.weight(1f)) { state.orientationLock = 0 }
        Chip("Portrait", state.orientationLock == 1, Modifier.weight(1f)) { state.orientationLock = 1 }
        Chip("Landscape", state.orientationLock == 2, Modifier.weight(1f)) { state.orientationLock = 2 }
    }

    SettingsGroup("Playback")
    ToggleOptionRow("Keep screen on", state.keepScreenOn) { state.keepScreenOn = !state.keepScreenOn }
    ToggleOptionRow("Auto play next", state.autoPlayNext) {
        state.autoPlayNext = !state.autoPlayNext
        state.showToast(if (state.autoPlayNext) "Auto play next on" else "Auto play next off")
    }
    ToggleOptionRow("Background audio", state.backgroundAudioEnabled()) {
        state.setBackgroundAudio(!state.backgroundAudioEnabled())
    }
    ToggleOptionRow("Resume playback", state.resumeEnabled) {
        state.resumeEnabled = !state.resumeEnabled
        state.showToast(if (state.resumeEnabled) "Resume on" else "Resume off")
    }
    OptionRow("Decoder engine", false, trailing = if (state.preferSoftwareDecoder) "Software ›" else "Auto ›") {
        state.showDialog(PlayerDialog.Decoder)
    }
    OptionRow("Subtitles & styling", false, trailing = "›") { state.showDialog(PlayerDialog.SubtitleTrack) }
    OptionRow("Reset pinch zoom", false) { state.resetZoom() }
    OptionRow("Premium tools", false, trailing = "›") { state.showDialog(PlayerDialog.PremiumTools) }
    OptionRow("Media information", false, trailing = "›") { state.showDialog(PlayerDialog.VideoInfo) }
}

@Composable
private fun SpeedTabContent(state: Player4State) {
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
        // UX-25: Centered 48 dp preset chips
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.5f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                val sel = kotlin.math.abs(state.speed - v) < 0.02f
                Chip(formatSpeedLabel(v), sel, Modifier.weight(1f)) { state.applySpeed(v) }
            }
        }
    }

    // Inline A-B Repeat right under Speed
    SettingsGroup("A - B Repeat")
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip(
            label = if (state.abStartMs >= 0) "A · ${Player4State.format(state.abStartMs)}" else "Set A",
            selected = state.abStartMs >= 0,
            modifier = Modifier.weight(1f),
        ) { state.setAbStart() }
        Chip(
            label = if (state.abEndMs > state.abStartMs) "B · ${Player4State.format(state.abEndMs)}" else "Set B",
            selected = state.abEndMs > state.abStartMs,
            modifier = Modifier.weight(1f),
        ) { state.setAbEnd() }
        Chip("Clear", false) { state.clearAb() }
    }
    Text(
        if (state.abStartMs >= 0 && state.abEndMs > state.abStartMs)
            "Looping ${Player4State.format(state.abStartMs)} – ${Player4State.format(state.abEndMs)}"
        else "Set point A and point B to loop a segment.",
        color = TextSecondary,
        fontSize = 12.sp,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
    )
}

@Composable
private fun AspectTabContent(state: Player4State) {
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
    // UX-24: Exclude dead AspectOption.CUSTOM (which duplicated DEFAULT)
    AspectOption.entries.filter { it != AspectOption.CUSTOM }.forEach { option ->
        OptionRow(option.label, state.aspect == option) {
            state.chooseAspect(option)
            state.showToast("Aspect: ${option.label}")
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

@Composable
private fun QueueTabContent(state: Player4State) {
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
                    maxLines = 1,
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
        sub == "ac3" -> "Dolby"
        sub == "eac3" || sub == "eac3-joc" -> "Dolby+"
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
