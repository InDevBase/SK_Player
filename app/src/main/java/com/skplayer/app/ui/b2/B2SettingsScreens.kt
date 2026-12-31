package com.skplayer.app.ui.b2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.BuildConfig
import com.skplayer.app.ui.ThumbnailSize
import com.skplayer.app.ui.VideoThumbnail
import com.skplayer.app.ui.player4.DecoderMode
import com.skplayer.app.ui.player4.PlaybackControlsPosition
import com.skplayer.app.ui.player4.PlayerCustomization
import com.skplayer.app.ui.player4.PlayerStyle
import com.skplayer.app.ui.player4.accessiblePlayerStyle
import com.skplayer.app.ui.player4.playerStyleById

enum class B2SettingsPage(val title: String, val subtitle: String) {
    ROOT("Settings", "SK Player library · local only"),
    APPEARANCE("Appearance", "Player style, theme & colour"),
    PLAYER_CUSTOMIZATION("Player customization", "Controls layout & buttons"),
    PLAYBACK("Playback", "Player defaults & behaviour"),
    LIBRARY("Library", "Maintenance"),
    HIDDEN("Hidden folders", "Restore folders"),
    ABOUT("About", "SK Player 4.2"),
}

@Composable
private fun SettingsScroll(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsFooter() {
    val c = LocalB2Colors.current
    Text(
        "SK PLAYER 4.2 · BUILT FOR LOCAL MEDIA\nKARISHAN SIVAKUMAR",
        color = c.muted,
        fontSize = 10.5.sp,
        lineHeight = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
    )
}

@Composable
fun B2SettingsRootContent(
    onPremium: () -> Unit,
    premiumActive: Boolean,
    paletteName: String,
    light: Boolean,
    resumeEnabled: Boolean,
    autoPlayNext: Boolean,
    backgroundAudio: Boolean,
    hiddenCount: Int,
    onOpen: (B2SettingsPage) -> Unit,
    playerStyleName: String = PlayerStyle.DEFAULT.displayName,
    controlsPositionLabel: String = PlaybackControlsPosition.BOTTOM.label,
) {
    SettingsScroll {
        B2GroupTitle("Preferences", Modifier.padding(top = 2.dp))
        B2Card {
            B2ActionRow(
                title = "SK Player Premium",
                description = if (premiumActive) "Lifetime · Active on this device" else "All 3 player styles, themes & StreamBoost Pro",
                leading = Icons.Rounded.Star,
                onClick = onPremium,
            )
            B2RowDivider()
            B2ActionRow(
                title = "Appearance",
                description = "$playerStyleName · $paletteName · ${if (light) "Light" else "Dark"}",
                leading = Icons.Rounded.Palette,
                onClick = { onOpen(B2SettingsPage.APPEARANCE) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "Player customization",
                description = "Controls: $controlsPositionLabel · Show or hide player buttons",
                leading = Icons.Rounded.Tune,
                onClick = { onOpen(B2SettingsPage.PLAYER_CUSTOMIZATION) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "Playback",
                description = "Resume ${if (resumeEnabled) "on" else "off"} · Auto-play ${if (autoPlayNext) "on" else "off"} · Background ${if (backgroundAudio) "on" else "off"}",
                leading = Icons.Rounded.PlayArrow,
                onClick = { onOpen(B2SettingsPage.PLAYBACK) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "Library",
                description = "Refresh library · Playback history",
                leading = Icons.Rounded.Folder,
                onClick = { onOpen(B2SettingsPage.LIBRARY) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "Hidden folders",
                description = if (hiddenCount == 0) "None hidden" else "$hiddenCount hidden folder${if (hiddenCount == 1) "" else "s"}",
                leading = Icons.Rounded.VisibilityOff,
                onClick = { onOpen(B2SettingsPage.HIDDEN) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "About",
                description = "Version ${BuildConfig.VERSION_NAME}",
                leading = Icons.Rounded.Info,
                onClick = { onOpen(B2SettingsPage.ABOUT) },
            )
        }
        SettingsFooter()
    }
}

@Composable
fun B2AppearanceContent(
    light: Boolean,
    paletteId: String,
    onThemeChange: (Boolean) -> Unit,
    onPaletteChange: (String) -> Unit,
    premiumActive: Boolean = false,
    previewId: String? = null,
    onPreviewPalette: (String?) -> Unit = {},
    onEndPreview: () -> Unit = {},
    onUnlockPremium: () -> Unit = {},
    playerStyleId: String = PlayerStyle.DEFAULT.id,
    previewStyleId: String? = null,
    onPlayerStyleChange: (PlayerStyle) -> Unit = {},
    onPreviewStyle: (PlayerStyle?) -> Unit = {},
    onTryStyleInPlayer: (PlayerStyle) -> Unit = {},
    emeraldIconEnabled: Boolean = false,
    onAppIconChange: (Boolean) -> Unit = {},
    iconFeedback: String = "",
) {
    val c = LocalB2Colors.current
    val previewPalette = previewId?.let { id ->
        b2Palette(id).takeIf { it.requiresPremium() && !premiumActive }
    }
    val activePalette = previewPalette ?: b2Palette(paletteId)
    val effectiveSavedStyle = accessiblePlayerStyle(playerStyleId, premiumActive)
    val previewStyle = previewStyleId?.let { id ->
        playerStyleById(id).takeIf { it.requiresPremium && !premiumActive }
    }
    val shownStyle = previewStyle ?: effectiveSavedStyle

    SettingsScroll {
        if (previewPalette != null) {
            B2Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        B2Pill("Preview", accent = true)
                        Text(previewPalette.name, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Previewing theme across the app. Unlock Premium to keep it.",
                        color = c.text2, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        B2Button("Unlock Premium", onUnlockPremium, modifier = Modifier.weight(1f))
                        B2Button("Exit preview", onEndPreview, modifier = Modifier.weight(1f), kind = B2ButtonKind.Ghost)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // ---- 1. Player Style Selector (All 3 approved designs, free previewable!) ----
        B2GroupTitle("Player style", Modifier.padding(top = 2.dp))
        if (previewStyle != null) {
            B2Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        B2Pill("Style Preview", accent = true)
                        Text(previewStyle.displayName, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Previewing ${previewStyle.displayName}. Free users keep Professional Power for playback; unlock Premium to save this style.",
                        color = c.text2,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        B2Button(
                            text = "Try in Player",
                            onClick = { onTryStyleInPlayer(previewStyle) },
                            modifier = Modifier.weight(1f),
                            leadingIcon = Icons.Rounded.Visibility,
                        )
                        B2Button(
                            text = "Unlock",
                            onClick = onUnlockPremium,
                            modifier = Modifier.weight(1f),
                            kind = B2ButtonKind.Ghost,
                        )
                    }
                    B2TextButton(
                        text = "Exit style preview",
                        onClick = { onPreviewStyle(null) },
                        color = c.muted,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        // Live miniature preview of the currently selected/previewed PlayerStyle & active palette
        B2Card {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Player preview · ${shownStyle.displayName}",
                        color = c.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (previewStyle != null) {
                        B2Pill("Preview", accent = true)
                    } else if (!shownStyle.requiresPremium) {
                        B2Pill("Free · Default", accent = false)
                    } else {
                        B2Pill("Active", accent = true)
                    }
                }
                PlayerStyleMiniaturePreview(
                    style = shownStyle,
                    paletteId = activePalette.id,
                )
                if (previewStyle == null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        B2TextButton(
                            text = "Preview live in player",
                            onClick = { onTryStyleInPlayer(shownStyle) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerStyle.entries.forEach { style ->
                val locked = style.requiresPremium && !premiumActive
                val isPreviewing = previewStyle == style
                val isSelected = shownStyle == style
                PlayerStyleSelectorCard(
                    style = style,
                    selected = isSelected,
                    locked = locked,
                    previewing = isPreviewing,
                    onClick = {
                        if (locked) {
                            onPreviewStyle(style)
                        } else {
                            onPreviewStyle(null)
                            onPlayerStyleChange(style)
                        }
                    },
                )
            }
        }

        // ---- 2. Theme Mode (Light / Dark) ----
        B2GroupTitle("Theme mode")
        B2Card {
            B2SettingRow(
                title = "Appearance mode",
                description = "Choose light or dark across the app",
                leading = Icons.Rounded.Brightness6,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeModeButton("Light", light) { onThemeChange(true) }
                        ThemeModeButton("Dark", !light) { onThemeChange(false) }
                    }
                },
            )
        }

        // ---- 3. Colour Theme Grid (uniform heights, clean labels, Preview badge) ----
        B2GroupTitle("Colour theme")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            B2Palettes.chunked(2).forEach { row ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { palette ->
                        val locked = palette.requiresPremium() && !premiumActive
                        PaletteCard(
                            palette = palette,
                            selected = palette.id == activePalette.id,
                            locked = locked,
                            previewing = previewId == palette.id && locked,
                            onClick = {
                                if (locked) onPreviewPalette(palette.id)
                                else onPaletteChange(palette.id)
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        val statusVerb = if (previewPalette != null) "Previewing" else "Selected"
        Text(
            "Premium includes all player styles and studio themes. $statusVerb · ${activePalette.name} · ${if (light) "Light" else "Dark"}.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
        )

        // ---- 4. App Icon Picker (UX-10: moved from ProInfoSheet into Appearance) ----
        B2GroupTitle("App icon")
        B2Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppIconOptionCard(
                        title = "Classic",
                        subtitle = "Free default",
                        accentStart = Color(0xFF1768F5),
                        accentEnd = Color(0xFF38BDF8),
                        selected = !emeraldIconEnabled,
                        locked = false,
                        onClick = { onAppIconChange(false) },
                        modifier = Modifier.weight(1f),
                    )
                    AppIconOptionCard(
                        title = "Emerald",
                        subtitle = if (premiumActive) "Premium icon" else "Premium",
                        accentStart = Color(0xFF006348),
                        accentEnd = Color(0xFF38EDAC),
                        selected = emeraldIconEnabled && premiumActive,
                        locked = !premiumActive,
                        onClick = {
                            if (premiumActive) onAppIconChange(true)
                            else onUnlockPremium()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (iconFeedback.isNotBlank()) {
                    Text(iconFeedback, color = c.text2, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Accurate miniature preview of each approved PlayerStyle rendered in the active palette. */
@Composable
private fun PlayerStyleMiniaturePreview(
    style: PlayerStyle,
    paletteId: String,
) {
    val p = b2Colors(false, paletteId)
    val stageShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(126.dp)
            .clip(stageShape)
            .background(
                Brush.linearGradient(
                    listOf(p.bg, p.surface2, p.bg),
                ),
            )
            .border(1.dp, p.lineStrong, stageShape)
            .padding(10.dp),
    ) {
        when (style) {
            PlayerStyle.POWER_PLAYER -> {
                // Editorial top header with TA · 5.1 & HW · 1080p telemetry chips + Audio/Subs/Queue/Settings
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Ponniyin Selvan: I", color = p.text, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MiniPill("TA · 5.1", p.accent, p.accent.copy(alpha = 0.20f))
                            MiniPill("HW · 1080p", p.text, p.surface2)
                        }
                    }
                    Text("Aud · Sub · Q · ⚙", color = p.text2, fontSize = 8.sp)
                }
                // Matte studio graphite bottom deck with centered Play/Pause hero
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.bg.copy(alpha = 0.88f))
                        .border(0.75.dp, p.lineStrong, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MiniTimeline(p.accent, p.surface3)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Lock · 1×", color = p.text2, fontSize = 8.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⏮ -10", color = p.text2, fontSize = 8.sp)
                            Box(Modifier.size(20.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(13.dp))
                            }
                            Text("+10 ⏭", color = p.text2, fontSize = 8.sp)
                        }
                        Text("Rot · Fit · PiP", color = p.text2, fontSize = 8.sp)
                    }
                }
            }
            PlayerStyle.PREMIUM_MODERN -> {
                // Floating translucent glass top capsule
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.surface.copy(alpha = 0.85f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Interstellar · HW", color = p.text, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    Text("Aud · Sub · Q · ⚙", color = p.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
                // Floating glass bottom dock with Aurora Play/Pause halo
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.surface.copy(alpha = 0.88f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MiniTimeline(p.accent, p.surface3)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Lock · 1×", color = p.text2, fontSize = 8.sp)
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(p.accent.copy(alpha = 0.30f))
                                .border(1.2.dp, p.accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        }
                        Text("Rot · Fit · PiP", color = p.text2, fontSize = 8.sp)
                    }
                }
            }
            PlayerStyle.CINEMATIC_MINIMAL -> {
                // Borderless top title + whisper-quiet HW badge
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Vikram (2022)", color = p.text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    MiniPill("HW", p.accent, p.surface)
                }
                // Borderless bottom timeline + centered hairline Play/Pause
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    MiniTimeline(p.accent, p.surface3)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Lock · 1×", color = p.text2, fontSize = 8.sp)
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(p.bg.copy(alpha = 0.45f))
                                .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = p.text, modifier = Modifier.size(13.dp))
                        }
                        Text("Rot · Fit · PiP", color = p.text2, fontSize = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPill(text: String, fg: Color, bg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
    ) {
        Text(text, color = fg, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun MiniTimeline(accent: Color, rest: Color) {
    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(rest)) {
        Box(Modifier.fillMaxWidth(0.45f).height(3.dp).background(accent))
    }
}

@Composable
private fun PlayerStyleSelectorCard(
    style: PlayerStyle,
    selected: Boolean,
    locked: Boolean,
    previewing: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalB2Colors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(if (selected) c.accentSoft else c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = if (locked) "${style.displayName}, premium player style, tap to preview"
                else "${style.displayName} player style"
                stateDescription = when {
                    previewing -> "Previewing"
                    selected -> "Selected"
                    locked -> "Locked"
                    else -> "Not selected"
                }
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    style.displayName,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                when {
                    previewing -> B2Pill("Preview", accent = true)
                    !style.requiresPremium -> B2Pill("Free · Default", accent = false)
                    locked -> B2Pill("Premium", accent = true)
                    else -> B2Pill("Pro", accent = true)
                }
            }
            Text(
                style.summary,
                color = c.muted,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            previewing -> Icon(Icons.Rounded.Visibility, contentDescription = "Previewing", tint = c.accent, modifier = Modifier.size(20.dp))
            locked -> Icon(Icons.Rounded.Lock, contentDescription = "Premium, tap to preview", tint = c.muted, modifier = Modifier.size(18.dp))
            selected -> Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AppIconOptionCard(
    title: String,
    subtitle: String,
    accentStart: Color,
    accentEnd: Color,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalB2Colors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (selected) c.accentSoft else c.surface2)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(accentStart, accentEnd))),
            contentAlignment = Alignment.Center,
        ) {
            Text("SK", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, color = c.muted, fontSize = 10.5.sp, maxLines = 1)
        }
        if (locked) {
            Icon(Icons.Rounded.Lock, contentDescription = "Premium icon", tint = c.muted, modifier = Modifier.size(16.dp))
        } else if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ThemeModeButton(label: String, active: Boolean, onClick: () -> Unit) {
    val c = LocalB2Colors.current
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) c.accent else c.surface2)
            .border(1.dp, if (active) c.accent else c.line, RoundedCornerShape(8.dp))
            .selectable(selected = active, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (active) "Selected" else "Not selected" }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (active) c.onAccent else c.text2,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PaletteCard(
    palette: B2Palette,
    selected: Boolean,
    locked: Boolean,
    previewing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalB2Colors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 70.dp)
            .clip(shape)
            .background(c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = if (locked) "${palette.name} colour theme, premium, tap to preview"
                else "${palette.name} colour theme"
                stateDescription = when {
                    previewing -> "Previewing"
                    selected -> "Selected"
                    locked -> "Locked"
                    else -> "Not selected"
                }
            }
            .padding(horizontal = if (selected) 10.dp else 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                Modifier.width(12.dp).height(28.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(palette.lightAccent)),
            )
            Box(
                Modifier.width(12.dp).height(28.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(palette.darkAccent)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                palette.name,
                color = c.text,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (previewing) "Previewing" else palette.description,
                color = if (previewing) c.accent else c.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            previewing -> Icon(Icons.Rounded.Visibility, contentDescription = "Previewing", tint = c.accent, modifier = Modifier.size(16.dp))
            locked -> Icon(Icons.Rounded.Lock, contentDescription = "Premium theme, tap to preview", tint = c.muted, modifier = Modifier.size(16.dp))
            selected -> Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(18.dp))
        }
    }
}

/** Settings → Player Customization: layout position, button visibility toggles & reset. */
@Composable
fun B2PlayerCustomizationContent(
    customization: PlayerCustomization,
    onChange: (PlayerCustomization) -> Unit,
    onReset: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        B2GroupTitle("Playback control position", Modifier.padding(top = 2.dp))
        B2Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose where Previous, Rewind, Play/Pause, Forward and Next sit during playback.",
                    color = c.text2,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackControlsPosition.entries.forEach { pos ->
                        SettingChoiceChip(
                            label = pos.label,
                            selected = customization.controlsPosition == pos,
                            modifier = Modifier.weight(1f),
                        ) {
                            onChange(customization.copy(controlsPosition = pos))
                        }
                    }
                }
            }
        }

        B2GroupTitle("Visible player controls")
        B2Card {
            B2SettingRow(
                title = "Rotate button",
                description = "Quick portrait / landscape rotation in the bottom bar",
                trailing = { B2Switch(customization.showRotate, { onChange(customization.copy(showRotate = it)) }, "Rotate button") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Fit / Fill button",
                description = "Cycle Fit, Fill and Stretch display modes",
                trailing = { B2Switch(customization.showFit, { onChange(customization.copy(showFit = it)) }, "Fit button") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Picture-in-Picture button",
                description = "Enter floating PiP window when supported",
                trailing = { B2Switch(customization.showPip, { onChange(customization.copy(showPip = it)) }, "PiP button") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Speed button",
                description = "Quick playback speed shortcut next to Lock",
                trailing = { B2Switch(customization.showSpeed, { onChange(customization.copy(showSpeed = it)) }, "Speed button") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Previous / Next buttons",
                description = "Queue navigation around Play/Pause",
                trailing = { B2Switch(customization.showPrevNext, { onChange(customization.copy(showPrevNext = it)) }, "Previous and Next buttons") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Seek buttons (-10s / +10s)",
                description = "Dedicated rewind and forward buttons around Play/Pause",
                trailing = { B2Switch(customization.showSeekButtons, { onChange(customization.copy(showSeekButtons = it)) }, "Seek buttons") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Audio & Decoder indicators",
                description = "Compact truthful status badges beneath the video title",
                trailing = { B2Switch(customization.showStatusIndicators, { onChange(customization.copy(showStatusIndicators = it)) }, "Status indicators") },
            )
        }

        Spacer(Modifier.height(12.dp))
        B2Card {
            B2ActionRow(
                title = "Reset to default",
                description = "Restore Bottom controls and all standard buttons",
                leading = Icons.Rounded.Refresh,
                onClick = onReset,
            )
        }
        Text(
            "Essential controls (Play/Pause, Lock, Seek bar, Audio, Subtitles, Playlist and Settings) always stay accessible so you can never be trapped.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp),
        )
    }
}

/** Unified Settings → Playback (UX-05): exposes all persisted playback defaults cleanly. */
@Composable
fun B2PlaybackSettingsContent(
    resumeEnabled: Boolean,
    autoPlayNext: Boolean,
    backgroundAudio: Boolean,
    onResumeChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onBackgroundChange: (Boolean) -> Unit,
    keepScreenOn: Boolean = true,
    onKeepScreenOnChange: (Boolean) -> Unit = {},
    seekStepS: Int = 10,
    onSeekStepChange: (Int) -> Unit = {},
    autoHideMs: Long = 3500L,
    onAutoHideChange: (Long) -> Unit = {},
    orientationLock: Int = 0,
    onOrientationLockChange: (Int) -> Unit = {},
    decoderMode: DecoderMode = DecoderMode.AUTO,
    onDecoderModeChange: (DecoderMode) -> Unit = {},
    volumeBoostEnabled: Boolean = false,
    onVolumeBoostEnabledChange: (Boolean) -> Unit = {},
    preferredAudioLanguage: String? = null,
    onPreferredAudioLanguageChange: (String?) -> Unit = {},
    subtitleSize: Float = 1f,
    onSubtitleSizeChange: (Float) -> Unit = {},
    subtitleColorIndex: Int = 0,
    onSubtitleColorChange: (Int) -> Unit = {},
    subtitleBackgroundIndex: Int = 0,
    onSubtitleBackgroundChange: (Int) -> Unit = {},
    subtitleRaised: Boolean = false,
    onSubtitleRaisedChange: (Boolean) -> Unit = {},
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        B2GroupTitle("Playback behaviour", Modifier.padding(top = 2.dp))
        B2Card {
            B2SettingRow(
                title = "Resume playback",
                description = "Continue from where you stopped",
                leading = Icons.Rounded.PlayArrow,
                trailing = { B2Switch(resumeEnabled, onResumeChange, "Resume playback") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Auto play next",
                description = "Advance automatically to the next video in the queue",
                leading = Icons.Rounded.SkipNext,
                trailing = { B2Switch(autoPlayNext, onAutoPlayNextChange, "Auto play next") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Background audio",
                description = "Keep playing with screen off & media notification",
                leading = Icons.Rounded.Headphones,
                trailing = { B2Switch(backgroundAudio, onBackgroundChange, "Background audio") },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Keep screen on",
                description = "Prevent display sleep during active playback",
                leading = Icons.Rounded.ScreenLockPortrait,
                trailing = { B2Switch(keepScreenOn, onKeepScreenOnChange, "Keep screen on") },
            )
        }

        B2GroupTitle("Controls & Orientation")
        B2Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Seek skip step", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 30).forEach { s ->
                            SettingChoiceChip("${s}s", seekStepS == s, Modifier.weight(1f)) { onSeekStepChange(s) }
                        }
                    }
                }
                B2RowDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Auto-hide controls", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2000L to "2 s", 3500L to "3.5 s", 5000L to "5 s").forEach { (ms, label) ->
                            SettingChoiceChip(label, autoHideMs == ms, Modifier.weight(1f)) { onAutoHideChange(ms) }
                        }
                    }
                }
                B2RowDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Default orientation", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingChoiceChip("Auto", orientationLock == 0, Modifier.weight(1f)) { onOrientationLockChange(0) }
                        SettingChoiceChip("Portrait", orientationLock == 1, Modifier.weight(1f)) { onOrientationLockChange(1) }
                        SettingChoiceChip("Landscape", orientationLock == 2, Modifier.weight(1f)) { onOrientationLockChange(2) }
                    }
                }
            }
        }

        B2GroupTitle("Subtitle defaults")
        B2Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Text size", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.85f to "Small", 1.0f to "Normal", 1.3f to "Large").forEach { (scale, label) ->
                            val sel = kotlin.math.abs(subtitleSize - scale) < 0.12f
                            SettingChoiceChip(label, sel, Modifier.weight(1f)) { onSubtitleSizeChange(scale) }
                        }
                    }
                }
                B2RowDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Subtitle colour", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("White" to 0, "Yellow" to 1, "Cyan" to 2).forEach { (label, idx) ->
                            SettingChoiceChip(label, subtitleColorIndex == idx, Modifier.weight(1f)) { onSubtitleColorChange(idx) }
                        }
                    }
                }
                B2RowDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Subtitle background", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingChoiceChip("No Box", subtitleBackgroundIndex == 0, Modifier.weight(1f)) { onSubtitleBackgroundChange(0) }
                        SettingChoiceChip("Dark Box", subtitleBackgroundIndex == 1, Modifier.weight(1f)) { onSubtitleBackgroundChange(1) }
                    }
                }
            }
            B2RowDivider()
            B2SettingRow(
                title = "Lift subtitles above controls",
                description = "Adds extra bottom clearance above the player bar",
                trailing = { B2Switch(subtitleRaised, onSubtitleRaisedChange, "Lift subtitles above controls") },
            )
        }

        B2GroupTitle("Audio & Volume Boost")
        B2Card {
            B2SettingRow(
                title = "Volume boost (up to 200%)",
                description = "Optional software boost above 100% on device speaker only · off on headphones & Bluetooth",
                leading = Icons.AutoMirrored.Rounded.VolumeUp,
                trailing = { B2Switch(volumeBoostEnabled, onVolumeBoostEnabledChange, "Volume boost") },
            )
            B2RowDivider()
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Preferred audio language", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                val langs = listOf(
                    null to "Default",
                    "ta" to "Tamil",
                    "en" to "English",
                    "hi" to "Hindi",
                    "te" to "Telugu",
                    "ml" to "Malayalam",
                )
                langs.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (code, label) ->
                            SettingChoiceChip(
                                label = label,
                                selected = preferredAudioLanguage == code,
                                modifier = Modifier.weight(1f),
                            ) { onPreferredAudioLanguageChange(code) }
                        }
                    }
                }
            }
        }

        B2GroupTitle("Decoder engine")
        B2Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Decoder priority", color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingChoiceChip("Auto", decoderMode == DecoderMode.AUTO, Modifier.weight(1f)) {
                        onDecoderModeChange(DecoderMode.AUTO)
                    }
                    SettingChoiceChip("Hardware", decoderMode == DecoderMode.HARDWARE, Modifier.weight(1f)) {
                        onDecoderModeChange(DecoderMode.HARDWARE)
                    }
                    SettingChoiceChip("Software", decoderMode == DecoderMode.SOFTWARE, Modifier.weight(1f)) {
                        onDecoderModeChange(DecoderMode.SOFTWARE)
                    }
                }
                Text(
                    decoderMode.summary,
                    color = c.muted,
                    fontSize = 11.5.sp,
                )
            }
        }
        Text(
            "Per-video audio language selections (such as Tamil) always take priority over the default language and are remembered automatically.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp),
        )
    }
}

@Composable
private fun SettingChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalB2Colors.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) c.accent else c.surface2)
            .border(1.dp, if (selected) c.accent else c.line, RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) c.onAccent else c.text2,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun B2LibrarySettingsContent(
    lastRefreshed: String?,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        B2GroupTitle("Library", Modifier.padding(top = 2.dp))
        B2Card {
            B2ActionRow(
                title = "Refresh library",
                description = "Scan the device for new videos" + if (lastRefreshed != null) " · $lastRefreshed" else "",
                leading = Icons.Rounded.Refresh,
                onClick = onRefresh,
            )
            B2RowDivider()
            B2ActionRow(
                title = "Clear playback history",
                description = "Remove resume positions and watched marks from this device",
                leading = Icons.Rounded.Delete,
                onClick = onClearHistory,
            )
        }
        Text(
            "Video files are never touched by refreshes or history clearing.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
        )
    }
}

@Composable
fun B2HiddenFoldersContent(
    hiddenFolders: List<B2Folder>,
    onUnhide: (String) -> Unit,
    onUnhideAll: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        Text(
            "Hidden folders are hidden from Home only — files are not encrypted, moved or deleted. Restore any folder individually or all at once.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp),
        )
        Spacer(Modifier.height(10.dp))
        if (hiddenFolders.isEmpty()) {
            B2EmptyState(
                icon = Icons.Rounded.VisibilityOff,
                title = "No hidden folders",
                body = "Folders you hide from the Home context menu appear here so you can restore them at any time.",
            )
        } else {
            B2Card {
                hiddenFolders.forEachIndexed { index, folder ->
                    if (index > 0) B2RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .width(56.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.surface2),
                        ) {
                            folder.cover?.let { cover ->
                                VideoThumbnail(cover.uri, Modifier.fillMaxSize(), null, ThumbnailSize.Small)
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                "${B2LibraryPolicy.formatCount(folder.count)} · ${B2LibraryPolicy.formatBytes(folder.totalBytes)}",
                                color = c.muted,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        B2Button(
                            text = "Show",
                            onClick = { onUnhide(folder.key) },
                            kind = B2ButtonKind.Ghost,
                            small = true,
                            modifier = Modifier.semantics { contentDescription = "Show ${folder.name}" },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            B2Card {
                B2ActionRow(
                    title = "Unhide all folders",
                    description = "Restore ${hiddenFolders.size} hidden folder${if (hiddenFolders.size == 1) "" else "s"} to Home",
                    leading = Icons.Rounded.VisibilityOff,
                    onClick = onUnhideAll,
                )
            }
        }
    }
}

@Composable
fun B2AboutContent(onOpenLegal: () -> Unit) {
    SettingsScroll {
        B2Card {
            B2SettingRow(
                title = "SK Player",
                description = "Version ${BuildConfig.VERSION_NAME} · Offline local player",
            ) {
                B2BrandMark(42)
            }
            B2RowDivider()
            B2ActionRow(
                title = "Privacy, terms & licences",
                description = "Local playback and Google Play purchases",
                leading = Icons.Rounded.Info,
                onClick = onOpenLegal,
            )
        }
        B2GroupTitle("Local first")
        B2Card {
            B2SettingRow(
                title = "No SK Player account or playback ads",
                description = "Play local videos offline. Google Play checks Premium ownership and handles purchases.",
            )
        }
        SettingsFooter()
    }
}
