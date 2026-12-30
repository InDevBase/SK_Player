@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.skplayer.app.ui.player4

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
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
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) BrandCyan else BrandPanel2)
                            .selectable(selected = selected, role = Role.RadioButton) { state.setBoostDb(db) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (db == 0f) "Off" else "+${db.toInt()} dB",
                            color = if (selected) Player4Palette.onCyan else BrandText, fontSize = 13.sp,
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
                                .heightIn(min = 48.dp)
                                .background(if (selected) BrandPanel2 else Color.Transparent, RoundedCornerShape(8.dp))
                                .selectable(selected = selected, role = Role.RadioButton) { state.chooseEqPreset(index) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, color = BrandText, fontSize = Tokens.DialogRowLabelSp.sp, modifier = Modifier.weight(1f))
                            if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = BrandCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (state.premiumTools.active) {
                    for (slot in 1..3) {
                        Row(Modifier.fillMaxWidth()) {
                            Box(Modifier.weight(1f)) {
                                OptionRow("Save EQ $slot", false) {
                                    state.premiumTools.saveBands(slot, state.audioFx.eqBandLevels)
                                    state.showToast("Saved EQ $slot")
                                }
                            }
                            Box(Modifier.weight(1f)) {
                                OptionRow("Load EQ $slot", false) {
                                    val fx = state.audioFx
                                    val levels = state.premiumTools.bands(slot, fx.eqBandLevels.size, fx.eqBandMin, fx.eqBandMax)
                                    if (levels == null) state.showToast("Empty or incompatible preset")
                                    else levels.forEachIndexed { index, level -> state.setEqBand(index, level) }
                                }
                            }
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
        }
    }
}

@Composable
fun SubtitleStyleDialog(state: Player4State) {
    DialogShell("Advanced subtitles", onClose = { state.dismissDialog() }) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Text size", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("${(state.subtitleSize * 100).toInt()}%", color = BrandCyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = state.subtitleSize,
                onValueChange = { state.chooseSubtitleSize(it) },
                valueRange = 0.75f..1.6f,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
            Text("Colour", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("White" to 0, "Yellow" to 1, "Cyan" to 2).forEach { (label, index) ->
                    Chip(label, state.subtitleColorIndex == index, Modifier.weight(1f)) {
                        state.chooseSubtitleColor(index)
                    }
                }
            }
            Text("Background", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 18.dp, top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("None" to 0, "Dark Box" to 1).forEach { (label, index) ->
                    Chip(label, state.subtitleBackgroundIndex == index, Modifier.weight(1f)) {
                        state.chooseSubtitleBackground(index)
                    }
                }
            }
            ToggleOptionRow("Lift above controls", state.subtitleRaised) { state.subtitleRaised = !state.subtitleRaised }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Timing sync", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(
                    (if (state.subtitleOffsetMs >= 0) "+" else "") + (state.subtitleOffsetMs / 1000.0) + " s",
                    color = BrandCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Chip("-0.5s", false, Modifier.weight(1f)) { state.nudgeSubtitleOffset(-500L) }
                Chip("-0.1s", false, Modifier.weight(1f)) { state.nudgeSubtitleOffset(-100L) }
                Chip("+0.1s", false, Modifier.weight(1f)) { state.nudgeSubtitleOffset(100L) }
                Chip("+0.5s", false, Modifier.weight(1f)) { state.nudgeSubtitleOffset(500L) }
            }
            if (state.subtitleOffsetMs != 0L) {
                OptionRow("Reset timing to 0.0 s", false) { state.nudgeSubtitleOffset(-state.subtitleOffsetMs) }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun VideoInfoDialog(state: Player4State) {
    val v = state.exo.videoFormat
    val a = state.exo.audioFormat
    val rows = listOf(
        "Clip" to com.skplayer.app.data.UriSafety.safeLabel(state.clip.title, "Video"),
        "Source" to com.skplayer.app.data.UriSafety.sanitizeUrl(state.clip.uri),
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
