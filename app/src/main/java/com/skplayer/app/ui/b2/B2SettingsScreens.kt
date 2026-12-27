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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skplayer.app.BuildConfig
import com.skplayer.app.ui.ThumbnailSize
import com.skplayer.app.ui.VideoThumbnail

enum class B2SettingsPage(val title: String, val subtitle: String) {
    ROOT("Settings", "SK Player library · local only"),
    APPEARANCE("Appearance", "Theme & colour"),
    PLAYBACK("Playback", "Player behaviour"),
    LIBRARY("Library", "Maintenance"),
    HIDDEN("Hidden folders", "Restore folders"),
    GESTURES("Gestures", "Player controls"),
    ICON("App icon", "Launcher icon"),
    DIAGNOSTICS("Playback diagnostics", "Technical telemetry"),
    ABOUT("About", "SK Player 4.2"),
}

@Composable
internal fun SettingsScroll(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
    ) {
        content()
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
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
    )
}

@Composable
fun B2SettingsRootContent(
    paletteName: String,
    light: Boolean,
    resumeEnabled: Boolean,
    autoPlayNext: Boolean,
    backgroundAudio: Boolean,
    hiddenCount: Int,
    premiumActive: Boolean,
    premiumStatus: String,
    onOpen: (B2SettingsPage) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        B2GroupTitle("Premium", Modifier.padding(top = 2.dp))
        B2Card {
            B2ActionRow(
                title = if (premiumActive) "SK Player Premium · Active" else "SK Player Premium",
                description = premiumStatus,
                leading = Icons.Rounded.Info,
                onClick = onOpenPremium,
            )
        }
        B2GroupTitle("Preferences")
        B2Card {
            B2ActionRow(
                title = "Appearance",
                description = "$paletteName · ${if (light) "Light" else "Dark"}",
                leading = Icons.Rounded.Palette,
                onClick = { onOpen(B2SettingsPage.APPEARANCE) },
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
                title = "Gestures",
                description = "Double-tap seek and hold-to-speed",
                leading = Icons.Rounded.PlayArrow,
                onClick = { onOpen(B2SettingsPage.GESTURES) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "App icon",
                description = "Choose the launcher icon",
                leading = Icons.Rounded.Palette,
                onClick = { onOpen(B2SettingsPage.ICON) },
            )
            B2RowDivider()
            B2ActionRow(
                title = "Playback diagnostics",
                description = "Last session telemetry",
                leading = Icons.Rounded.Info,
                onClick = { onOpen(B2SettingsPage.DIAGNOSTICS) },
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
    premiumActive: Boolean,
    previewId: String? = null,
    previewPalette: B2Palette? = null,
    onThemeChange: (Boolean) -> Unit,
    onPaletteChange: (String) -> Unit,
    onPreviewPalette: (String?) -> Unit = {},
    onEndPreview: () -> Unit = {},
    onLockedPalette: () -> Unit,
) {
    val c = LocalB2Colors.current
    val active = previewPalette ?: b2EffectivePalette(paletteId, premiumActive)
    SettingsScroll {
        if (previewPalette != null) {
            // Full theme preview: the whole app already renders with this palette while the
            // banner is visible, and nothing is persisted until Premium is active.
            B2Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        B2Pill("Preview", accent = true)
                        Text(previewPalette.name, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "This is a full preview of the theme across the app. Unlock Premium to keep it.",
                        color = c.text2, fontSize = 12.sp, lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        B2Button("Unlock Premium", onLockedPalette, modifier = Modifier.weight(1f))
                        B2Button("Exit preview", onEndPreview, modifier = Modifier.weight(1f), kind = B2ButtonKind.Ghost)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        B2GroupTitle("Theme mode", Modifier.padding(top = 2.dp))
        B2Card {
            B2SettingRow(
                title = "Theme",
                description = "Choose light or dark",
                leading = Icons.Rounded.Brightness6,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeModeButton("Light", light) { onThemeChange(true) }
                        ThemeModeButton("Dark", !light) { onThemeChange(false) }
                    }
                },
            )
        }
        B2GroupTitle("Colour theme")
        Box(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                B2Palettes.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { palette ->
                            PaletteCard(
                                palette = palette,
                                selected = palette.id == active.id,
                                light = light,
                                locked = palette.premium && !premiumActive,
                                previewing = previewId == palette.id,
                                onClick = {
                                    if (palette.premium && !premiumActive) onPreviewPalette(palette.id)
                                    else onPaletteChange(palette.id)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Text(
            "B2 Blue is the approved default. Colour themes change only accents and (for AMOLED / obsidian) dark surfaces — layout, playback chrome and contrast rules stay the same. Premium themes are covered by one lifetime purchase. Current: ${active.name} · ${if (light) "Light" else "Dark"}.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp),
        )
        Spacer(Modifier.height(14.dp))
        B2Card {
            val preview = active
            val previewColors = b2Colors(light, preview.id)
            B2SettingRow(
                title = "Accent preview",
                description = "Primary and secondary action colours",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))
                                .background(previewColors.accent)
                                .border(1.dp, c.line, RoundedCornerShape(11.dp)),
                        )
                        Box(
                            Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))
                                .background(previewColors.accentDeep)
                                .border(1.dp, c.line, RoundedCornerShape(11.dp)),
                        )
                        Box(
                            Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))
                                .background(c.surface2)
                                .border(1.dp, c.line, RoundedCornerShape(11.dp)),
                        )
                    }
                },
            )
            B2RowDivider()
            // A miniature of the 4.2 player chrome and dialogs, in the theme's real dark player
            // tokens, so the preview matches the actual player even when the shell is in Light mode.
            val playerPreviewColors = b2Colors(false, preview.id)
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Player controls preview", color = c.muted, fontSize = 10.5.sp)
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(playerPreviewColors.bg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(playerPreviewColors.accent))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Player controls", color = playerPreviewColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Box(
                            Modifier.fillMaxWidth().height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(playerPreviewColors.accent),
                        )
                    }
                    Text("Dialog", color = playerPreviewColors.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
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
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (active) c.onAccent else c.text2,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PaletteCard(
    palette: B2Palette,
    selected: Boolean,
    light: Boolean,
    locked: Boolean,
    previewing: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalB2Colors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = if (locked) "${palette.name} colour theme, premium, preview"
                else "${palette.name} colour theme"
                stateDescription = when {
                    previewing -> "Previewing"
                    selected -> "Selected"
                    locked -> "Locked"
                    else -> "Not selected"
                }
            }
            .padding(horizontal = if (selected) 11.dp else 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                Modifier.width(14.dp).height(28.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(palette.lightAccent)),
            )
            Box(
                Modifier.width(14.dp).height(28.dp).clip(RoundedCornerShape(4.dp))
                    .background(Color(palette.darkAccent)),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(palette.name, color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (palette.premium) B2Pill("Premium", accent = true)
            }
            Text(palette.description, color = c.muted, fontSize = 10.5.sp, maxLines = 1)
        }
        if (locked) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = if (previewing) "Previewing" else "Premium theme, tap to preview",
                tint = if (previewing) c.accent else c.muted,
                modifier = Modifier.size(16.dp),
            )
        } else if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = c.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun B2PlaybackSettingsContent(
    resumeEnabled: Boolean,
    autoPlayNext: Boolean,
    backgroundAudio: Boolean,
    onResumeChange: (Boolean) -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onBackgroundChange: (Boolean) -> Unit,
) {
    val c = LocalB2Colors.current
    SettingsScroll {
        B2GroupTitle("Playback", Modifier.padding(top = 2.dp))
        B2Card {
            B2SettingRow(
                title = "Resume Playback",
                description = "Start from the saved position in the player",
                leading = Icons.Rounded.PlayArrow,
                trailing = {
                    B2Switch(resumeEnabled, onResumeChange, "Resume Playback")
                },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Auto Play Next",
                description = "Continue to the next video in the queue",
                leading = Icons.Rounded.SkipNext,
                trailing = {
                    B2Switch(autoPlayNext, onAutoPlayNextChange, "Auto Play Next")
                },
            )
            B2RowDivider()
            B2SettingRow(
                title = "Background audio",
                description = "Keep playing with the screen off",
                leading = Icons.Rounded.Headphones,
                trailing = {
                    B2Switch(backgroundAudio, onBackgroundChange, "Background audio")
                },
            )
        }
        B2GroupTitle("In the player")
        B2Card {
            B2SettingRow(
                title = "Player controls",
                description = "Speed, aspect ratio, subtitles, audio tracks, sync, equalizer, sleep timer and gestures stay in the player menu — the approved playback interface is unchanged.",
                leading = Icons.Rounded.PlayArrow,
            )
        }
        Text(
            "Resume Playback and Auto Play Next apply to local and network queues. Background audio keeps the existing media notification and lock-screen controls.",
            color = c.muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp),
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
    val c = LocalB2Colors.current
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
                description = "Offline by design — no account, no tracking",
                leading = Icons.Rounded.Info,
                onClick = onOpenLegal,
            )
        }
        B2GroupTitle("Local first")
        B2Card {
            B2SettingRow(
                title = "No account, no analytics, no ads in playback",
                description = "Library, resume history, hidden folders and appearance settings stay on this device.",
            )
        }
        SettingsFooter()
    }
}
