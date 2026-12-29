package com.skplayer.app.ui.b2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The three approved bottom-navigation destinations. */
enum class B2Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    NETWORK("Network", Icons.Rounded.Public),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun B2BrandMark(size: Int = 32) {
    val c = LocalB2Colors.current
    val shape = RoundedCornerShape((size / 3.2).dp)
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.accent, c.accentDeep)))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "SK",
            color = c.onAccent,
            fontSize = (size * 0.36).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.4).sp,
        )
    }
}

@Composable
fun B2IconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalB2Colors.current.text,
    size: Int = 48,
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
    }
}

@Composable
fun B2TopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    backLabel: String = "Back",
    brand: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(c.bg)
            .padding(start = if (onBack != null) 4.dp else 14.dp, end = 8.dp, top = 4.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onBack != null) {
            B2IconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = backLabel,
                onClick = onBack,
                size = 48,
            )
        } else if (brand) {
            B2BrandMark(32)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp),
        ) {
            Text(
                title,
                color = c.text,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.25).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
}

@Composable
private fun TabButton(tab: B2Tab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, rail: Boolean = false) {
    val c = LocalB2Colors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (rail && selected) c.accentSoft else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                role = Role.Tab
                stateDescription = if (selected) "Selected" else "Not selected"
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = if (rail) Modifier.padding(vertical = 8.dp) else Modifier.padding(vertical = 5.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(if (rail) 44.dp else 52.dp)
                    .height(if (rail) 32.dp else 28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (!rail && selected) c.accentSoft else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    tab.icon,
                    contentDescription = null,
                    tint = if (selected) c.accent else c.muted,
                    modifier = Modifier.size(if (rail) 24.dp else 21.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                tab.label,
                color = if (selected) c.accent else c.muted,
                fontSize = if (rail) 10.sp else 10.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun B2NavBar(active: B2Tab, onSelect: (B2Tab) -> Unit) {
    val c = LocalB2Colors.current
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            B2Tab.entries.forEach { tab ->
                TabButton(
                    tab = tab,
                    selected = active == tab,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                )
            }
        }
    }
}

@Composable
fun B2NavRail(active: B2Tab, onSelect: (B2Tab) -> Unit) {
    val c = LocalB2Colors.current
    Row(Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(84.dp)
                .fillMaxHeight()
                .background(c.surface)
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            B2BrandMark(30)
            Text("4.2", color = c.muted, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            B2Tab.entries.forEach { tab ->
                TabButton(
                    tab = tab,
                    selected = active == tab,
                    onClick = { onSelect(tab) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
                    rail = true,
                )
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.line))
    }
}

/** The approved shell: phone bottom bar or tablet navigation rail, with exactly 3 destinations. */
@Composable
fun B2Shell(
    active: B2Tab,
    onSelectTab: (B2Tab) -> Unit,
    topBar: @Composable () -> Unit,
    content: @Composable () -> Unit,
    overlays: @Composable () -> Unit = {},
) {
    val c = LocalB2Colors.current
    Box(Modifier.fillMaxSize().background(c.bg)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val tablet = maxWidth >= 720.dp
            Row(Modifier.fillMaxSize()) {
                if (tablet) B2NavRail(active, onSelectTab)
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    topBar()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        content()
                    }
                    if (!tablet) B2NavBar(active, onSelectTab)
                }
            }
        }
        overlays()
    }
}

@Composable
fun B2Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: B2ButtonKind = B2ButtonKind.Primary,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    small: Boolean = false,
) {
    val c = LocalB2Colors.current
    val bg = when (kind) {
        B2ButtonKind.Primary -> if (enabled) c.accent else c.surface3
        B2ButtonKind.Ghost -> c.surface2
        B2ButtonKind.Danger -> Color.Transparent
        B2ButtonKind.DangerSolid -> if (enabled) c.danger else c.surface3
    }
    val fg = when (kind) {
        B2ButtonKind.Primary -> if (enabled) c.onAccent else c.muted
        B2ButtonKind.Ghost -> c.text
        B2ButtonKind.Danger -> c.danger
        B2ButtonKind.DangerSolid -> if (enabled) Color.White else c.muted
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (kind == B2ButtonKind.Danger) {
                    Modifier.border(1.dp, c.danger.copy(alpha = 0.45f), shape)
                } else Modifier
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 12.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(if (small) 16.dp else 18.dp))
            }
            Text(text, color = fg, fontSize = if (small) 12.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

enum class B2ButtonKind { Primary, Ghost, Danger, DangerSolid }

@Composable
fun B2Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = LocalB2Colors.current
    val offset by animateDpAsState(if (checked) 18.dp else 0.dp, label = "b2SwitchThumb")
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 46.dp, height = 28.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    when {
                        !enabled -> c.surface3
                        checked -> c.accent
                        else -> c.lineStrong
                    }
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(start = 3.dp + offset)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (checked) c.onAccent else Color.White),
            )
        }
    }
}

@Composable
fun B2Pill(text: String, accent: Boolean = false) {
    val c = LocalB2Colors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (accent) c.accentSoft else c.surface2)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text.uppercase(),
            color = if (accent) c.accent else c.text2,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun B2GroupTitle(text: String, modifier: Modifier = Modifier) {
    val c = LocalB2Colors.current
    Text(
        text.uppercase(),
        color = c.muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = modifier.padding(start = 2.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
fun B2Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalB2Colors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(12.dp)),
        content = content,
    )
}

@Composable
fun B2RowDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalB2Colors.current.line))
}

@Composable
fun B2SettingRow(
    title: String,
    description: String? = null,
    leading: ImageVector? = null,
    trailing: @Composable () -> Unit = {},
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(leading, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (!description.isNullOrBlank()) {
                Text(description, color = c.muted, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        trailing()
    }
}

@Composable
fun B2ActionRow(
    title: String,
    description: String? = null,
    leading: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = LocalB2Colors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(leading, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) c.text else c.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (!description.isNullOrBlank()) {
                Text(description, color = c.muted, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = c.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun B2TextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalB2Colors.current.accent) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = color, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun B2MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    danger: Boolean = false,
    trailingCheck: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalB2Colors.current
    val fg = if (danger) c.danger else c.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (danger) c.danger else c.text2, modifier = Modifier.size(21.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = c.muted, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
        if (trailingCheck) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = c.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun B2Field(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: @Composable () -> Unit = {},
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
) {
    val c = LocalB2Colors.current
    Column(modifier) {
        Text(
            label.uppercase(),
            color = c.muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surface2)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, color = c.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                    keyboardActions = KeyboardActions(onDone = { onImeAction?.invoke() }, onGo = { onImeAction?.invoke() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                )
            }
            trailing()
        }
    }
}

/**
 * Modal bottom sheet: phone slides from bottom, tablet uses the approved right-side card.
 * Scrim, handle and menu styling match the approved B2 prototype.
 */
@Composable
fun B2Sheet(
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalB2Colors.current
    BackHandler(onBack = onDismiss)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tablet = maxWidth >= 720.dp
        Box(
            Modifier
                .fillMaxSize()
                .background(c.scrim)
                .clickable(role = Role.Button, onClick = onDismiss)
                .semantics { contentDescription = "Close sheet" },
        )
        Column(
            modifier = Modifier
                .align(if (tablet) Alignment.BottomEnd else Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(if (tablet) 24.dp else 0.dp)
                .then(if (tablet) Modifier.widthIn(max = 430.dp).fillMaxWidth() else Modifier.fillMaxWidth())
                .heightIn(max = if (tablet) 620.dp else 660.dp)
                .clip(
                    if (tablet) RoundedCornerShape(18.dp)
                    else RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                )
                .background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(18.dp))
                // UX-03: consume taps inside the sheet surface so empty space/headers never fall through to dismiss scrim.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.lineStrong),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        title.orEmpty(),
                        color = c.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                B2IconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 48,
                    tint = c.text2,
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

@Composable
fun B2Snackbar(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = LocalB2Colors.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tablet = maxWidth >= 720.dp
        Row(
            modifier = Modifier
                .align( Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 76.dp)
                .then(if (tablet) Modifier.widthIn(max = 480.dp) else Modifier.fillMaxWidth())
                .clip(RoundedCornerShape(12.dp))
                .background(c.surface)
                .border(1.dp, c.line, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, color = c.text, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            if (actionLabel != null && onAction != null) {
                B2TextButton(text = actionLabel, onClick = {
                    onAction()
                    onDismiss()
                })
            } else {
                B2TextButton(text = "Dismiss", onClick = onDismiss)
            }
        }
    }
}

@Composable
fun B2EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalB2Colors.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 38.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.muted, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(body, color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            B2Button(actionText, onAction, kind = B2ButtonKind.Ghost, small = true)
        }
    }
}

@Composable
fun B2ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val c = LocalB2Colors.current
    Box(
        modifier
            .height(3.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(c.surface3),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(c.accent),
        )
    }
}
