package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Dialogs added for feature parity: Sound Boost, Equalizer, Subtitle style and Video
 * information. Each one acts on real state — no dead rows, no invented numbers.
 */

@Composable
fun SoundBoostDialog(state: Player4State) {
    DialogShell("Sound Boost", onClose = { state.dismissDialog() }) {
        Column {
            Text(
                "+${state.boostDb.toInt()} dB · gain ${"%.2f".format(SuperBoost.gainFactor(state.boostDb))}×",
                color = if (state.boostDb > 0f) BrandCyan else BrandText,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
            Text(
                "Applied by the platform LoudnessEnhancer on the player's audio session, not a label. " +
                    "Off at 0 dB; capped at +${SuperBoost.MAX_DB.toInt()} dB because the effect has no limiter.",
                color = TextSecondary, fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
            Slider(
                value = state.boostDb,
                onValueChange = { state.setBoostDb(it) },
                valueRange = 0f..SuperBoost.MAX_DB,
                steps = (SuperBoost.MAX_DB / SuperBoost.STEP_DB).toInt() - 1,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0f, 2f, 4f, 6f).forEach { db ->
                    val selected = kotlin.math.abs(state.boostDb - db) < 0.01f
                    Box(
                        Modifier
                            .background(if (selected) BrandCyan else BrandPanel2, RoundedCornerShape(8.dp))
                            .clickable { state.setBoostDb(db) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (db == 0f) "Off" else "+${db.toInt()} dB",
                            color = if (selected) BrandNavy else BrandText, fontSize = 13.sp,
                        )
                    }
                }
            }
            if (SuperBoost.clippingRisk(state.boostDb)) {
                Text(
                    "High boost: a loudly mastered track can clip. Lower the media volume a step or two.",
                    color = Color(0xFFFFB86B), fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            Text(
                when {
                    !state.boostAvailable -> "Not available: " + (state.audioFxError() ?: "no audio session yet — start playback first.")
                    else -> "Active on audio session ${state.audioSessionId}"
                },
                color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun PlaybackProfileDialog(state: Player4State) {
    DialogShell("Playback profile", onClose = { state.dismissDialog() }) {
        Column {
            Text(
                "Remember this video's settings",
                color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp,
                modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 2.dp),
            )
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { state.setProfileRemember(true) }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "On · save speed, aspect, zoom, boost, stereo and subtitle style for this video",
                    color = if (state.profileRemember) BrandCyan else BrandText, fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (state.profileRemember) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.size(18.dp))
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable { state.setProfileRemember(false) }
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Off · use the global settings",
                    color = if (!state.profileRemember) BrandCyan else BrandText, fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                if (!state.profileRemember) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.size(18.dp))
            }
            Text(
                if (!state.premiumActive) "Per-video profiles are part of Premium. Settings → Premium unlocks them."
                else "Captured now: ${(state.speed * 100).toInt()}% speed · ${state.aspect.label} · ${state.zoomMode.label} · " +
                    "+${state.boostDb.toInt()} dB · stereo ${state.stereoMode.label}",
                color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun StereoModeDialog(state: Player4State) {
    val modes = com.skplayer.app.playback.StereoMode.entries
    DialogShell("Stereo mode", onClose = { state.dismissDialog() }) {
        Column {
            modes.forEach { mode ->
                val selected = state.stereoMode == mode
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(if (selected) BrandPanel2 else Color.Transparent, RoundedCornerShape(8.dp))
                        .clickable { state.chooseStereoMode(mode) }
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(mode.label, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp)
                        Text(mode.detail, color = TextSecondary, fontSize = 12.sp)
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.Check, contentDescription = "Selected", tint = BrandCyan,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Text(
                "Mixed from the decoded PCM samples by the player's audio processor and applied " +
                    "live. Mono and stereo tracks are supported; multichannel tracks keep the " +
                    "device's own downmix.",
                color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
fun EqualizerDialog(state: Player4State) {
    DialogShell("Equalizer", onClose = { state.dismissDialog() }) {
        Column {
            if (!state.eqAvailable) {
                Text(
                    "Not available: " + (state.audioFxError() ?: "no audio session yet — start playback first."),
                    color = TextSecondary, fontSize = 13.sp,
                    modifier = Modifier.padding(18.dp),
                )
            } else {
                Text("Presets", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
                Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.audioFx.eqPresetNames.forEachIndexed { index, name ->
                        val selected = state.audioFx.eqPreset == index
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (selected) BrandPanel2 else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { state.chooseEqPreset(index) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp, modifier = Modifier.weight(1f))
                            if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Text("Bands", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 8.dp))
                state.audioFx.eqBandLevels.forEachIndexed { band, level ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${band + 1}", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.width(20.dp))
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { state.setEqBand(band, it.toInt().toShort()) },
                            valueRange = state.audioFx.eqBandMin.toFloat()..state.audioFx.eqBandMax.toFloat(),
                            modifier = Modifier.weight(1f),
                        )
                        Text("${level / 100}dB", color = BrandText, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    }
                }
                Text(
                    "Bound to the live audio session; values above are read back from the platform effect.",
                    color = TextSecondary, fontSize = 12.sp,
                    modifier = Modifier.padding(18.dp),
                )
            }
            B2DividerLine()
            Text(
                "Custom presets", color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(start = 18.dp, top = 8.dp),
            )
            if (!state.premiumActive) {
                Text(
                    "Save your own EQ curves with Premium (Settings → Premium).",
                    color = TextSecondary, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            } else {
                var presetName by remember { mutableStateOf("") }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it.take(24) },
                        singleLine = true,
                        label = { Text("Preset name", color = TextSecondary) },
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .background(if (presetName.isNotBlank()) BrandCyan else BrandPanel2, RoundedCornerShape(8.dp))
                            .clickable {
                                if (state.saveCustomEqPreset(presetName)) presetName = ""
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text("Save", color = if (presetName.isNotBlank()) BrandNavy else TextSecondary, fontSize = 13.sp)
                    }
                }
                state.customEqPresets.forEach { preset ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            preset.name, color = BrandText, fontSize = 13.sp,
                            modifier = Modifier.weight(1f).clickable { state.applyCustomEqPreset(preset.name) }.padding(8.dp),
                        )
                        Text(
                            "Apply", color = BrandCyan, fontSize = 12.sp,
                            modifier = Modifier.clickable { state.applyCustomEqPreset(preset.name) }.padding(8.dp),
                        )
                        IconButton(onClick = { state.deleteCustomEqPreset(preset.name) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${preset.name}", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun B2DividerLine() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp).height(1.dp).background(BrandPanel2))
}

@Composable
fun SubtitleStyleDialog(state: Player4State) {
    DialogShell("Subtitle style", onClose = { state.dismissDialog() }) {
        Column {
            Text("Text size", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
            Slider(
                value = state.subtitleSize,
                onValueChange = { state.chooseSubtitleSize(it) },
                valueRange = 0.75f..1.6f,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
            Text("Colour", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
            Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("White" to 0, "Yellow" to 1, "Cyan" to 2).forEach { (label, index) ->
                    val selected = state.subtitleColorIndex == index
                    Box(
                        Modifier
                            .background(if (selected) BrandCyan else BrandPanel2, RoundedCornerShape(8.dp))
                            .clickable { state.chooseSubtitleColor(index) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (selected) BrandNavy else BrandText, fontSize = 13.sp)
                    }
                }
            }
            Text("Background", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
            Row(Modifier.padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("None" to 0, "Box" to 1).forEach { (label, index) ->
                    val selected = state.subtitleBackgroundIndex == index
                    Box(
                        Modifier
                            .background(if (selected) BrandCyan else BrandPanel2, RoundedCornerShape(8.dp))
                            .clickable { state.chooseSubtitleBackground(index) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(label, color = if (selected) BrandNavy else BrandText, fontSize = 13.sp)
                    }
                }
            }
            OptionRow("Lift above the chrome", state.subtitleRaised) { state.subtitleRaised = !state.subtitleRaised }
            Text(
                "The box still ends on the chrome edge; lifting it adds 24 dp so it never covers a face at the bottom of the frame.",
                color = TextSecondary, fontSize = 12.sp,
                modifier = Modifier.padding(18.dp),
            )
        }
    }
}

@Composable
fun VideoInfoDialog(state: Player4State) {
    val v = state.exo.videoFormat
    val a = state.exo.audioFormat
    val rows = listOf(
        "Clip" to state.clip.title,
        "Source" to state.clip.uri,
        "Duration" to Player4State.format(state.durationMs),
        "Video codec" to (v?.codecs ?: v?.sampleMimeType ?: "—"),
        "Resolution" to (if (v != null && v.width > 0) "${v.width} × ${v.height}" else "—"),
        "Frame rate" to (v?.frameRate?.takeIf { it > 0 }?.let { "%.3f fps".format(it) } ?: "—"),
        "Audio codec" to (a?.codecs ?: a?.sampleMimeType ?: "—"),
        "Audio" to (if (a != null) "${a.channelCount} ch · ${a.sampleRate} Hz" else "—"),
        "Decoder" to ((state.decoderName ?: "—") + " · " + state.decoderKind.label),
        "Aspect" to state.aspect.label,
        "Zoom" to ("%.2f×".format(state.zoomScale)),
        "Audio tracks" to state.audioGroups.size.toString(),
        "Subtitle tracks" to state.subtitleGroups.size.toString(),
    )
    DialogShell("Video information", onClose = { state.dismissDialog() }) {
        Column {
            rows.forEach { (k, value) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp)) {
                    Text(k, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.width(120.dp))
                    Text(value, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
