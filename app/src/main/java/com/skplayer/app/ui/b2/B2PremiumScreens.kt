package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.monetization.PremiumCatalog
import com.skplayer.app.monetization.PremiumFeaturePrefs
import com.skplayer.app.monetization.PremiumState

/** The unified Premium purchase / restore sheet (one lifetime purchase unlocks everything). */
@Composable
fun PremiumSheet(
    state: PremiumState,
    onPurchase: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalB2Colors.current
    B2Sheet(onDismiss = onDismiss, title = "SK Player Premium") {
        Text(
            if (state.premium) "Premium is active" else "One payment. Every premium feature, for life.",
            color = c.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 6.dp),
        )
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            PremiumCatalog.benefits.forEach { (title, detail) ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("•", color = c.accent, fontSize = 12.sp)
                    Column(Modifier.weight(1f)) {
                        Text(title, color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(detail, color = c.muted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            state.statusLine,
            color = if (state.premium) c.ok else c.muted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
        state.message?.let { message ->
            Text(
                message,
                color = c.text2,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (!state.premium) {
            val priceLabel = state.price?.let { "Unlock Premium — $it once" } ?: "Unlock Premium"
            B2Button(
                text = priceLabel,
                onClick = onPurchase,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.checking,
            )
            Spacer(Modifier.height(8.dp))
        }
        B2Button(
            text = if (state.checking) "Checking purchase…" else "Restore purchase",
            onClick = onRestore,
            modifier = Modifier.fillMaxWidth(),
            kind = B2ButtonKind.Ghost,
            enabled = !state.checking,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Google Play Billing · one-time non-consumable · price shown is the localized store price." +
                if (state.price == null && !state.premium) " Open this screen with a connection to Google Play to see the price." else "",
            color = c.muted,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(6.dp))
        B2Button(
            text = "Close",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            kind = B2ButtonKind.Ghost,
        )
    }
}

/** Lock card shown at the top of a Premium tools page when Premium is not active. */
@Composable
private fun PremiumLockedCard(onOpenPremium: () -> Unit) {
    val c = LocalB2Colors.current
    B2Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                Text("Premium feature", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "One lifetime purchase unlocks every premium feature and theme.",
                color = c.text2, fontSize = 12.sp, lineHeight = 17.sp,
            )
            B2Button("Unlock Premium", onOpenPremium, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Premium gesture settings page. */
@Composable
fun B2GesturesContent(
    premiumActive: Boolean,
    seekStep: Int,
    holdSpeed: Float,
    doubleTapSeek: Boolean,
    swipeLevels: Boolean,
    onSeekStep: (Int) -> Unit,
    onHoldSpeed: (Float) -> Unit,
    onDoubleTapSeek: (Boolean) -> Unit,
    onSwipeLevels: (Boolean) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        if (!premiumActive) {
            PremiumLockedCard(onOpenPremium)
            Spacer(Modifier.height(8.dp))
        }
        B2GroupTitle("Double-tap seek", Modifier.padding(top = 2.dp))
        B2Card {
            B2SettingRow(
                title = "Double-tap seek on/off",
                description = "Left third rewinds, right third forwards",
                trailing = { B2Switch(doubleTapSeek, onDoubleTapSeek, "Double-tap seek", enabled = premiumActive) },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Seek step",
                description = "Seconds skipped per double-tap",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PremiumFeaturePrefs.GESTURE_SEEK_STEPS.forEach { step ->
                            ChoiceChip("$step s", seekStep == step, enabled = premiumActive) { onSeekStep(step) }
                        }
                    }
                },
            )
        }
        B2GroupTitle("Hold to speed")
        B2Card {
            B2SettingRow(
                title = "Hold speed",
                description = "Playback speed while long-pressing the video",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PremiumFeaturePrefs.GESTURE_HOLD_SPEEDS.forEach { speed ->
                            ChoiceChip("${speed}×", holdSpeed == speed, enabled = premiumActive) { onHoldSpeed(speed) }
                        }
                    }
                },
            )
        }
        B2GroupTitle("Edge swipes")
        B2Card {
            B2SettingRow(
                title = "Brightness & volume swipes",
                description = "Vertical swipe on the left (brightness) and right (volume)",
                trailing = { B2Switch(swipeLevels, onSwipeLevels, "Swipe brightness and volume", enabled = premiumActive) },
            )
        }
        Text(
            "Applied live in the 4.2 player.", color = c.muted, fontSize = 11.5.sp,
            modifier = Modifier.padding(start = 2.dp, top = 8.dp),
        )
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalB2Colors.current
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.accent else c.surface2)
            .border(1.dp, if (selected) c.accent else c.line, RoundedCornerShape(8.dp))
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                stateDescription = when {
                    selected -> "Selected"
                    !enabled -> "Locked"
                    else -> "Not selected"
                }
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) c.onAccent else if (enabled) c.text2 else c.muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

/** Premium app icon chooser. */
@Composable
fun B2AppIconContent(
    premiumActive: Boolean,
    selected: String,
    onSelect: (String) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        if (!premiumActive) {
            PremiumLockedCard(onOpenPremium)
            Spacer(Modifier.height(8.dp))
        }
        B2GroupTitle("Launcher icon", Modifier.padding(top = 2.dp))
        val swatches = linkedMapOf(
            "classic" to ("Classic" to 0xFF060D18L),
            "emerald" to ("Emerald Signature" to 0xFF0C3B31L),
            "midnight" to ("Midnight AMOLED" to 0xFF000000L),
            "gold" to ("Obsidian Gold" to 0xFF151008L),
        )
        B2Card {
            swatches.entries.forEachIndexed { index, (id, info) ->
                if (index > 0) B2RowDivider()
                val isSelected = selected == id
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .selectable(
                            selected = isSelected,
                            enabled = premiumActive,
                            role = Role.RadioButton,
                            onClick = { onSelect(id) },
                        )
                        .semantics {
                            stateDescription = when {
                                isSelected -> "Selected"
                                !premiumActive && id != "classic" -> "Locked"
                                else -> "Not selected"
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                            .background(Color(info.second))
                            .border(1.dp, c.lineStrong, RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("SK", color = Color(0xFFF2F6FA), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(info.first, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (selected == id) {
                        Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(20.dp))
                    }
                    if (!premiumActive && id != "classic") {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Text(
            "The launcher icon changes immediately; some launchers refresh it after a moment.",
            color = c.muted, fontSize = 11.5.sp, modifier = Modifier.padding(start = 2.dp, top = 8.dp),
        )
    }
}

/** Premium advanced playback diagnostics page. */
@Composable
fun B2DiagnosticsContent(
    premiumActive: Boolean,
    snapshot: Map<String, String>,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onOpenPremium: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        if (!premiumActive) {
            PremiumLockedCard(onOpenPremium)
        } else {
            B2GroupTitle("Last playback session", Modifier.padding(top = 2.dp))
            B2Card {
                if (snapshot.isEmpty()) {
                    Text(
                        "No playback session recorded yet. Play a video and return here.",
                        color = c.muted, fontSize = 12.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                } else {
                    val labels = linkedMapOf(
                        "clip" to "Media",
                        "decoder" to "Decoder",
                        "decoder_kind" to "Decode path",
                        "position_ms" to "Position (ms)",
                        "duration_ms" to "Duration (ms)",
                        "audio_tracks" to "Audio tracks",
                        "subtitle_tracks" to "Subtitle tracks",
                        "boost_db" to "Sound boost (dB)",
                        "stereo" to "Stereo mode",
                        "session" to "Audio session",
                        "stream" to "StreamBoost telemetry",
                        "updated" to "Updated",
                    )
                    labels.forEach { (key, label) ->
                        val value = snapshot[key] ?: return@forEach
                        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                            Text(label, color = c.muted, fontSize = 10.5.sp)
                            Text(value, color = c.text, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                        B2RowDivider()
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                B2Button("Refresh", onRefresh, modifier = Modifier.weight(1f), kind = B2ButtonKind.Ghost)
                B2Button("Clear", onClear, modifier = Modifier.weight(1f), kind = B2ButtonKind.Ghost)
            }
            Text(
                "Read-only technical snapshot stored on this device. Nothing is uploaded.",
                color = c.muted, fontSize = 11.5.sp, modifier = Modifier.padding(start = 2.dp, top = 8.dp),
            )
        }
    }
}
