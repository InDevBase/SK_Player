@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import com.skplayer.app.playback.StereoMode
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/** Right-anchored overflow drawer: 196 dp wide, 48 dp rows, sections in the measured order. */
@Composable
fun DrawerOverlay(state: Player4State) {
    AnimatedVisibility(
        visible = state.drawerOpen,
        enter = slideInHorizontally(tween(220)) { it },
        exit = slideOutHorizontally(tween(180)) { it },
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = Tokens.DrawerScrim))
                    .clickable { state.closeDrawer() }
            )
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    // anchored like the reference: first row at 63 px (24 dp) and the panel
                    // 10 px (4 dp) from the right edge, instead of an 8 dp margin on both
                    .padding(top = 24.dp, end = 4.dp, bottom = 8.dp)
                    .width(MX.DrawerWidth)
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .background(BrandPanel.copy(alpha = Tokens.DrawerPanel), RoundedCornerShape(MX.DrawerRadius))
            ) {
                val section = state.drawerSection
                if (section == null) {
                    // In landscape the reference does not repeat "Select subtitle" here: the
                    // toolbar already carries that action, and the drawer is six rows tall
                    // (63-819 px). Portrait keeps the row.
                    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                        android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    if (!landscape) {
                        DrawerRowItem("Select subtitle", false) { state.showDialog(PlayerDialog.SubtitleTrack) }
                    }
                    if (state.pipSupported) {
                        DrawerRowItem("Picture-in-Picture", false) { state.enterPip() }
                    }
                    DrawerSection.entries.forEach { s ->
                        DrawerRowItem(s.title, true) { state.openDrawer(s) }
                    }
                    DrawerRowItem("Help", false) {
                        state.closeDrawer()
                        state.showDialog(
                            PlayerDialog.SpecOnly(
                                "Help",
                                "SK Player 4.2 — Swipe left for brightness, swipe right for volume, drag horizontally to seek, double-tap edges to skip, press and hold to speed up, and pinch to zoom.",
                            ),
                        )
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(MX.DrawerRow).clickable { state.openDrawer(null) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowLeft, contentDescription = "Back",
                            tint = TextSecondary, modifier = Modifier.padding(start = 8.dp).size(20.dp)
                        )
                        Text(
                            section.title, color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    section.rows.forEach { row ->
                        DrawerRowItem(row, false) { onDrawerRow(state, section, row) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerRowItem(label: String, chevron: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(MX.DrawerRow)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (chevron) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

private fun onDrawerRow(state: Player4State, section: DrawerSection, row: String) {
    state.closeDrawer()
    when (row) {
        "Speed" -> state.showDialog(PlayerDialog.Speed)
        "Loop one" -> state.chooseLoop(if (state.loopMode == LoopMode.ONE) LoopMode.OFF else LoopMode.ONE)
        "Loop All" -> state.chooseLoop(if (state.loopMode == LoopMode.ALL) LoopMode.OFF else LoopMode.ALL)
        "Shuffle" -> state.toggleShuffle()
        // G5-03: the state already loops between A and B; the row used to open a text panel that
        // promised two buttons that did not exist.
        "A - B Repeat" -> state.showDialog(PlayerDialog.AbRepeat)
        "Video zoom" -> state.showDialog(PlayerDialog.VideoZoom)
        "Aspect Ratio" -> state.showDialog(PlayerDialog.AspectRatio)
        "Video information" -> state.showDialog(PlayerDialog.VideoInfo)
        "Audio Track" -> state.showDialog(PlayerDialog.AudioTrack)
        "Sound Boost" -> state.showDialog(PlayerDialog.SoundBoost)
        "Equalizer" -> state.showDialog(PlayerDialog.Equalizer)
        "Style" -> state.showDialog(PlayerDialog.SubtitleStyle)
        "Open" -> state.showDialog(
            PlayerDialog.SpecOnly(
                "Open",
                "Sidecar subtitle files placed next to a video (.srt, .vtt, .ass, .ssa) are loaded automatically. Manual file picking is not available in this version.",
            ),
        )
        "Stereo mode" -> state.showDialog(PlayerDialog.Stereo)
        "Premium tools" -> state.showDialog(PlayerDialog.PremiumTools)
        "AV sync" -> state.showDialog(PlayerDialog.AvSync)
        "Synchronization" -> state.showDialog(
            if (section == DrawerSection.AUDIO) PlayerDialog.AvSync else PlayerDialog.SubtitleSync
        )
        "Panel" -> state.showDialog(PlayerDialog.SubtitlePanel)
        "Online subtitles" -> state.showDialog(PlayerDialog.SpecOnly("Online subtitles", "Downloads a subtitle by file hash. Out of scope for the prototype: it needs a network service."))
        "Sleep Timer" -> state.showDialog(PlayerDialog.SleepTimer)
        "Properties" -> state.showDialog(PlayerDialog.Properties)
        "Picture-in-Picture" -> state.enterPip()
        "Settings" -> state.showDialog(PlayerDialog.Settings)
        "Share" -> state.shareCurrent()
        "Delete" -> state.deleteCurrent()
        "Rename" -> state.showDialog(PlayerDialog.Rename)
        else -> state.showDialog(PlayerDialog.SpecOnly(row, "Specified in PLAYBACK_ARCHITECTURE_SPEC.md."))
    }
}

@Composable
fun PlayerDialogs(state: Player4State) {
    val dialog = state.dialog ?: return
    // G20-04: reading the revision keeps the open sheet subscribed to preference refreshes
    // without clearing `dialog` for one frame (which made the sheet blink).
    @Suppress("UNUSED_VARIABLE") val revisionKey = state.dialogRevision
    when (dialog) {
        PlayerDialog.Speed -> SpeedDialog(state)
        PlayerDialog.AspectRatio -> AspectDialog(state)
        PlayerDialog.VideoZoom -> VideoZoomDialog(state)
        PlayerDialog.AudioTrack -> TrackDialog(
            title = "Select audio track",
            tracks = state.audioGroups,
            selected = state.selectedAudio,
            onPick = { state.selectAudio(it) },
            onOff = { state.selectAudio(null) },
            footer = "Use SW audio decoder",
            onClose = { state.dismissDialog() },
        )
        PlayerDialog.SubtitleTrack -> TrackDialog(
            title = "Select subtitle track",
            tracks = state.subtitleGroups,
            selected = state.selectedSubtitle,
            onPick = { state.selectSubtitle(it) },
            onOff = { state.selectSubtitle(null) },
            footer = null,
            onClose = { state.dismissDialog() },
        )
        PlayerDialog.Decoder -> DecoderDialog(state)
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
        PlayerDialog.VideoInfo -> VideoInfoDialog(state)
        PlayerDialog.SubtitlePanel -> SubtitlePanelDialog(state)
        PlayerDialog.Properties -> PropertiesDialog(state)
        PlayerDialog.Settings -> SettingsScreen(state)
        PlayerDialog.SleepTimer -> SleepTimerDialog(state)
        PlayerDialog.Queue -> QueueDialog(state)
        PlayerDialog.AbRepeat -> AbRepeatDialog(state)
        PlayerDialog.Rename -> RenameDialog(state)
        is PlayerDialog.SpecOnly -> SpecDialog(dialog.title, dialog.detail) { state.dismissDialog() }
    }
}

/**
 * Truthful Decoder dialog: shows the actual running Media3 video & audio decoders and exposes
 * the real Hardware-first / Software-first preference (which rebuilds the engine while preserving
 * playback position, play/pause state, queue, audio track, and subtitles).
 */
@Composable
private fun DecoderDialog(state: Player4State) {
    val preferSw = state.prefs.preferSoftwareDecoder
    DialogShell("Decoder", onClose = { state.dismissDialog() }) {
        Column {
            val videoName = state.decoderName ?: "Initializing…"
            val audioName = state.audioDecoderName ?: "—"
            val audioFmt = state.exo.audioFormat
            val audioSummary = Player4MediaPolicy.audioSummary(
                audioFmt?.sampleMimeType,
                audioFmt?.channelCount ?: 0,
                audioFmt?.sampleRate ?: 0,
            )
            OptionRow("Video decoder", false, trailing = state.decoderKind.label, info = true)
            Text(
                videoName,
                color = BrandCyan,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
            OptionRow("Audio decoder", false, trailing = audioName, info = true)
            OptionRow("Audio output", false, trailing = audioSummary, info = true)
            OptionRow("Auto (Hardware first)", !preferSw) {
                if (preferSw) {
                    state.dismissDialog()
                    state.setPreferSoftwareDecoder(false)
                } else {
                    state.dismissDialog()
                }
            }
            OptionRow("Software first", preferSw) {
                if (!preferSw) {
                    state.dismissDialog()
                    state.setPreferSoftwareDecoder(true)
                } else {
                    state.dismissDialog()
                }
            }
            Text(
                "Switching decoder priority rebuilds the player at the exact current position, keeping your audio track and subtitles.",
                color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun DialogShell(title: String, onClose: () -> Unit, content: @Composable ColumnScopeHolder.() -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .width(340.dp)
                .background(BrandPanel, RoundedCornerShape(16.dp))
                .padding(vertical = 12.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = BrandText, fontSize = Tokens.DialogTitleSp.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }
            Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState())) {
                ColumnScopeHolder.content()
            }
        }
    }
}

/** Tiny receiver so the shell can host arbitrary rows without a BoxScope clash. */
object ColumnScopeHolder

@Composable
internal fun OptionRow(label: String, selected: Boolean, trailing: String? = null, info: Boolean = false, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(48.dp)
            .then(if (info) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = TextSecondary, fontSize = 13.sp)
        if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.padding(start = 8.dp).size(20.dp))
    }
}

@Composable
private fun SpeedDialog(state: Player4State) {
    DialogShell("Playback Speed", { state.dismissDialog() }) {
        Text(
            "${(state.speed * 100).roundToInt()} %",
            color = BrandText, fontSize = 26.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        )
        Slider(
            value = state.speed,
            onValueChange = { state.applySpeed(it) },
            valueRange = Behaviour.SPEED_MIN..Behaviour.SPEED_MAX,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0.5f, 1f, 1.5f, 2f).forEach { v ->
                Text(
                    "${v}×", color = if (state.speed == v) BrandCyan else TextSecondary, fontSize = 13.sp,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable { state.applySpeed(v) }.padding(6.dp),
                )
            }
        }
    }
}

@Composable
private fun AspectDialog(state: Player4State) {
    Dialog(
        onDismissRequest = { state.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.98f)
                .background(BrandPanel, RoundedCornerShape(16.dp))
        ) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(start = 18.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Aspect Ratio", color = BrandText, fontSize = Tokens.DialogTitleSp.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { state.dismissDialog() }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary, modifier = Modifier.size(20.dp))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                AspectOption.entries.forEach { option ->
                    OptionRow(option.label, state.aspect == option) {
                        state.chooseAspect(option)
                        state.showToast("Aspect: ${option.label}")
                        state.dismissDialog()
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = state.prefs.aspectForAll == state.aspect.name,
                    onCheckedChange = { on ->
                        // Real persistence: the choice is stored and applied on the next open.
                        state.prefs.aspectForAll = if (on) state.aspect.name else null
                        state.showToast(
                            if (on) "Applying ${state.aspect.label} to every video" else "Aspect applies to this video only",
                        )
                    },
                )
                Text("Apply to all videos", color = TextSecondary, fontSize = Tokens.DialogRowLabelSp.sp)
            }
        }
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
private fun TrackDialog(
    title: String,
    tracks: List<Player4State.TrackChoice>,
    selected: Int?,
    onPick: (Player4State.TrackChoice) -> Unit,
    onOff: () -> Unit,
    footer: String?,
    onClose: () -> Unit,
) {
    DialogShell(title, onClose) {
        if (tracks.isEmpty()) {
            Text("No tracks in this clip", color = TextSecondary, fontSize = Tokens.DialogRowLabelSp.sp, modifier = Modifier.padding(18.dp))
        }
        tracks.forEachIndexed { index, track ->
            OptionRow(track.label, selected == index) { onPick(track) }
        }
        OptionRow("Disable", false) { onOff() }
        if (footer != null) {
            // G4-12: this used to be a greyed checkbox that did nothing. A disabled control with no
            // explanation reads as unfinished, so the row now states the limitation like the
            // drawer's SPEC-only rows do.
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
                Text(
                    if (footer == "Use SW audio decoder")
                        "Software decoding: Settings → Decoder → Prefer software decoder (rebuilds the engine)."
                    else "$footer",
                    color = TextSecondary,
                    fontSize = Tokens.DialogRowLabelSp.sp,
                )
            }
        }
    }
}

@Composable
private fun SubtitlePanelDialog(state: Player4State) {
    DialogShell("Subtitle panel", { state.dismissDialog() }) {
        Text("Text size", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp))
        Slider(
            value = state.subtitleSize,
            onValueChange = { state.chooseSubtitleSize(it) },
            valueRange = 0.75f..1.6f,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.8f, 1f, 1.2f, 1.4f).forEach { v ->
                Text(
                    "${(v * 100).roundToInt()}%", color = if (state.subtitleSize == v) BrandCyan else TextSecondary,
                    fontSize = 13.sp, modifier = Modifier.clickable { state.chooseSubtitleSize(v) }.padding(6.dp),
                )
            }
        }
        OptionRow("Turn subtitles off", false) { state.selectSubtitle(null) }
        Text(
            "Subtitle position follows the chrome: it sits above the bottom band while the chrome is up, and drops toward the bottom when it hides.",
            color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(18.dp),
        )
    }
}

@Composable
private fun PropertiesDialog(state: Player4State) {
    DialogShell("Properties", { state.dismissDialog() }) {
        val rows = listOf(
            "File" to state.clip.title,
            "Location" to state.clip.uri,
            // G20-09: an externally opened file has no library metadata; say so instead of a
            // blank line, and never print a fake 0:00 for an unknown duration.
            "Details" to Player4MediaPolicy.detailsSummary(state.clip.description),
            "Duration" to Player4MediaPolicy.durationLabel(state.durationMs, state.clip.knownDurationMs),
            // G10-02: read the real track formats instead of a literal that claimed H.264 for
            // every file and one audio track for a clip with none.
            "Video" to Player4MediaPolicy.videoSummary(
                state.exo.videoFormat?.sampleMimeType,
                state.exo.videoFormat?.codecs,
                state.exo.videoFormat?.width ?: 0,
                state.exo.videoFormat?.height ?: 0,
            ),
            "Audio" to Player4MediaPolicy.audioSummary(
                state.exo.audioFormat?.sampleMimeType,
                state.exo.audioFormat?.channelCount ?: 0,
                state.exo.audioFormat?.sampleRate ?: 0,
            ),
            "Subtitles" to if (state.subtitleGroups.isEmpty()) "none" else "${state.subtitleGroups.size} track(s)",
            // G5-08: the real component Media3 initialised, exactly like the video-information
            // sheet; the old literal claimed a hardware surface for every clip.
            "Decoder" to (state.decoderKind.label + " · " + (state.decoderName ?: "not reported")),
        )
        rows.forEach { (name, value) ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp)) {
                Text(name, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(88.dp))
                Text(value, color = BrandText, fontSize = 13.sp, modifier = Modifier.weight(1f))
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
                color = BrandCyan, fontSize = 12.sp,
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
private fun QueueDialog(state: Player4State) {
    DialogShell("Queue · ${state.entries.size} items", { state.dismissDialog() }) {
        state.entries.forEachIndexed { index, clip ->
            OptionRow(clip.title, clip.key == state.clip.key) {
                // G5-15: go through the queue API so the queue index moves with the choice.
                state.playQueueItem(index)
                state.dismissDialog()
            }
        }
    }
}

@Composable
private fun SpecDialog(title: String, detail: String, onClose: () -> Unit) {
    DialogShell(title, onClose) {
        Text(detail, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
        Text(
            "Specified in PLAYBACK_ARCHITECTURE_SPEC.md · not wired in this prototype.",
            color = BrandCyan, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

/** Rename: a real MediaStore rename, with the current name pre-filled. */
@Composable
private fun RenameDialog(state: Player4State) {
    val textState = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(state.clip.title) }
    val text = textState.value
    DialogShell("Rename", { state.dismissDialog() }) {
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { textState.value = it },
            singleLine = true,
            label = { Text("File name", color = TextSecondary) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BrandCyan)
                    .clickable {
                        if (state.renameCurrent(text)) state.dismissDialog()
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Rename", color = BrandNavy, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** G5-03: the real A-B controls over the loop the ticker already enforces. */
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
                "Looping ${Player4State.format(state.abStartMs)} - ${Player4State.format(state.abEndMs)}"
            else "Playback loops between the two marks once both are set.",
            color = TextSecondary, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
    }
}

/** Full-screen settings, mirroring the measured reference section list. */
@Composable
private fun SettingsScreen(state: Player4State) {
    // G20-04: this sheet reads non-snapshot preferences (resume, decoder preference). Reading the
    // revision counter here subscribes *this* composable to refreshDialog(); with Compose strong
    // skipping, a read only in the parent was skipped on the same state instance and the row kept
    // showing the old value (found on device while verifying the fix).
    @Suppress("UNUSED_VARIABLE") val revisionKey = state.dialogRevision
    Dialog(
        onDismissRequest = { state.dismissDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(BrandNavy)
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).background(BrandPanel),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { state.dismissDialog() }) {
                    Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Back", tint = BrandText)
                }
                Text("Settings", color = BrandText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            // fillMaxSize() here asked a Column with no fixed height for an unbounded scroll area,
            // which Compose rejects at measure time (found by the GLM round-4 run on this screen).
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                SettingsGroup("Player")
                OptionRow("Auto-hide controls", false, trailing = "${state.autoHideMs / 1000f} s", info = true)
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2000L, 3500L, 5000L).forEach { ms ->
                        Chip("${ms / 1000f} s", state.autoHideMs == ms) { state.autoHideMs = ms }
                    }
                }
                Text("Seek step", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { s ->
                        Chip("$s s", state.seekStepS == s) { state.seekStepS = s }
                    }
                }
                SettingsGroup("Playback")
                OptionRow(
                    "Landscape seek buttons", state.landscapeSeekButtons,
                    trailing = if (state.landscapeSeekButtons) "shown" else "hidden",
                ) { state.landscapeSeekButtons = !state.landscapeSeekButtons }
                OptionRow("Keep the screen on", state.keepScreenOn) { state.keepScreenOn = !state.keepScreenOn }
                Text("Orientation", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Auto", state.orientationLock == 0) { state.orientationLock = 0 }
                    Chip("Portrait", state.orientationLock == 1) { state.orientationLock = 1 }
                    Chip("Landscape", state.orientationLock == 2) { state.orientationLock = 2 }
                }
                SettingsGroup("Subtitle")
                Text("Text size", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
                Slider(
                    value = state.subtitleSize,
                    onValueChange = { state.chooseSubtitleSize(it) },
                    valueRange = 0.75f..1.6f,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
                SettingsGroup("Decoder")
                OptionRow(
                    "Active decoder", false,
                    trailing = state.decoderKind.label + " · " + (state.decoderName ?: "—"),
                ) { state.showDialog(PlayerDialog.Decoder) }
                OptionRow(
                    "Audio output", false,
                    trailing = Player4MediaPolicy.audioSummary(
                        state.exo.audioFormat?.sampleMimeType,
                        state.exo.audioFormat?.channelCount ?: 0,
                        state.exo.audioFormat?.sampleRate ?: 0,
                    ),
                    info = true,
                )
                OptionRow(
                    "Subtitle timing", false,
                    trailing = if (state.subtitleOffsetMs == 0L) "0.0 s" else
                        (if (state.subtitleOffsetMs > 0) "+" else "") + state.subtitleOffsetMs / 1000.0 + " s",
                ) { state.showDialog(PlayerDialog.SubtitleSync) }
                OptionRow(
                    "Prefer software decoder", false,
                    trailing = if (state.prefs.preferSoftwareDecoder) "on" else "off",
                ) {
                    // A real switch: the preference is read when the engine is built, so the
                    // screen rebuilds it and resumes at the same position.
                    state.setPreferSoftwareDecoder(!state.prefs.preferSoftwareDecoder)
                    state.refreshDialog()
                }
                OptionRow(
                    "A/V offset", false,
                    trailing = if (state.audioOffsetMs == 0L) "0 ms" else
                        (if (state.audioOffsetMs > 0) "+" else "") + state.audioOffsetMs + " ms",
                ) { state.showDialog(PlayerDialog.AvSync) }
                SettingsGroup("General")
                OptionRow("Reset zoom", false) { state.resetZoom() }
                OptionRow(
                    "Background audio", false,
                    trailing = if (state.backgroundAudioEnabled()) "on" else "off",
                ) { state.setBackgroundAudio(!state.backgroundAudioEnabled()) }
                OptionRow(
                    "Resume where I stopped",
                    false,
                    trailing = if (state.prefs.resumeEnabled) "on" else "off",
                ) {
                    state.prefs.resumeEnabled = !state.prefs.resumeEnabled
                    state.showToast(if (state.prefs.resumeEnabled) "Resume on" else "Resume off")
                    state.refreshDialog()
                }
                SettingsGroup("About")
                OptionRow("SK Player", false, trailing = com.skplayer.app.BuildConfig.VERSION_NAME, info = true)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String) {
    Text(
        title.uppercase(), color = BrandCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 18.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (selected) BrandCyan else BrandPanel2, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (selected) BrandNavy else BrandText, fontSize = 12.sp)
    }
}

/**
 * Subtitle timing and A/V offset.
 *
 * Both values are applied by the renderer through `playback.SyncOffsets` (the same mechanism the
 * shipped player uses), so these buttons change what you hear and see, not a label. The step is
 * 100 ms for subtitles and 50 ms for audio, which is the range a person can actually judge.
 */
@Composable
private fun SyncDialog(state: Player4State, subtitle: Boolean) {
    val title = if (subtitle) "Subtitle timing" else "A/V offset"
    val value = if (subtitle) state.subtitleOffsetMs else state.audioOffsetMs
    val step = if (subtitle) 100L else 50L
    DialogShell(title, onClose = { state.dismissDialog() }) {
        Text(
            if (subtitle) "Positive values show subtitles later." else "Positive values delay the audio.",
            color = TextSecondary, fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
        )
        Text(
            text = if (subtitle) {
                (if (value >= 0) "+" else "") + value / 1000.0 + " s"
            } else {
                (if (value >= 0) "+" else "") + value + " ms"
            },
            color = BrandCyan, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // G7-06: the renderer can only delay audio (a negative value is a no-op), so the
            // buttons offer what actually happens instead of a negative that does nothing.
            (if (subtitle) listOf(-5L, -1L, 1L, 5L) else listOf(1L, 2L, 4L, 10L)).forEach { n ->
                val delta = n * step
                val label = if (delta > 0) "+$delta" else "$delta"
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f))
                        .clickable {
                            if (subtitle) state.nudgeSubtitleOffset(delta) else state.nudgeAudioOffset(delta)
                        }
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(label, color = BrandText, fontSize = 13.sp)
                }
            }
        }
        OptionRow("Reset", false, trailing = "0") {
            if (subtitle) state.nudgeSubtitleOffset(-state.subtitleOffsetMs)
            else state.nudgeAudioOffset(-state.audioOffsetMs)
        }
        Text(
            "Applied at the next seek or stream start.",
            color = TextSecondary, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun PremiumPlayerDialog(state: Player4State) {
    val tools = state.premiumTools
    DialogShell("Premium tools", { state.dismissDialog() }) {
        if (!tools.active) {
            Text("Open Settings → SK Player Premium to unlock gestures, video profiles, saved EQ presets and diagnostics.",
                color = BrandText, modifier = Modifier.padding(18.dp))
            return@DialogShell
        }
        val hold = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(tools.hold) }
        val drag = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(tools.drag) }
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
        Text("Profiles remember speed, aspect ratio and stereo mode. Save custom presets in Audio → Equalizer.",
            color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 18.dp))
        val report = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(state.streamBoostDiagnostics()) }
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
