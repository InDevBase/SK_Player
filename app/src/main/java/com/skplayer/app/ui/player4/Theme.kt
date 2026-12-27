package com.skplayer.app.ui.player4

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Player chrome / dialog palette, shared with the app's B2 theme.
 *
 * The player previously used fixed brand colours, so switching to any other B2 palette (free or
 * Premium) left the player controls and dialogs in B2 Blue. [apply] resolves the same effective
 * palette the B2 shell uses (Premium themes only when the entitlement is active) and maps its
 * dark tokens onto both the player tokens and the Material3 [ColorScheme], keeping layout and
 * contrast unchanged.
 */
object Player4Palette {
    var navy: Color by mutableStateOf(Color(0xFF060D18))
    var panel: Color by mutableStateOf(Color(0xFF0D1A2B))
    var panel2: Color by mutableStateOf(Color(0xFF12233A))
    var blue: Color by mutableStateOf(Color(0xFF1768F5))
    var cyan: Color by mutableStateOf(Color(0xFF43B5FF))
    var onCyan: Color by mutableStateOf(Color(0xFF04131F))
    var text: Color by mutableStateOf(Color(0xFFF7FBFF))
    var secondary: Color by mutableStateOf(Color(0xFF9FB3C8))
    var trackRest: Color by mutableStateOf(Color(0xFF3A4A5C))

    fun apply(context: android.content.Context) {
        val app = context.applicationContext
        val paletteId = com.skplayer.app.ui.b2.B2Prefs(app).paletteId
        val premium = com.skplayer.app.playback.PremiumEntitlement.isActive(app)
        applyPalette(paletteId, premium)
    }

    fun applyPalette(paletteId: String?, premiumActive: Boolean) {
        val palette = com.skplayer.app.ui.b2.b2EffectivePalette(paletteId, premiumActive)
        val colors = com.skplayer.app.ui.b2.b2Colors(false, palette.id)
        navy = colors.bg
        panel = colors.surface
        panel2 = colors.surface2
        cyan = colors.accent
        onCyan = colors.onAccent
        blue = colors.accentDeep
        text = colors.text
        secondary = colors.muted
        trackRest = colors.surface3
    }

    /** Material3 dark color scheme matching the currently active player palette. */
    fun colorScheme(): ColorScheme = darkColorScheme(
        primary = cyan,
        onPrimary = onCyan,
        secondary = blue,
        background = navy,
        onBackground = text,
        surface = panel,
        onSurface = text,
        surfaceVariant = panel2,
        onSurfaceVariant = secondary,
        error = Color(0xFFFF6B6B),
    )
}

val BrandNavy: Color get() = Player4Palette.navy
val BrandPanel: Color get() = Player4Palette.panel
val BrandPanel2: Color get() = Player4Palette.panel2
val BrandBlue: Color get() = Player4Palette.blue
val BrandCyan: Color get() = Player4Palette.cyan
val BrandText: Color get() = Player4Palette.text
val TextSecondary: Color get() = Player4Palette.secondary
val TrackRest: Color get() = Player4Palette.trackRest
val ScrimTop = Color(0x33000000)
val ScrimMid = Color(0x24000000)
val ScrimBottom = Color(0x61000000)

@Composable
fun SkDemoTheme(content: @Composable () -> Unit) {
    val type = Typography(
        titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        bodyMedium = TextStyle(fontSize = 15.sp),
        bodySmall = TextStyle(fontSize = 12.sp, color = TextSecondary),
        labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
    )
    MaterialTheme(
        colorScheme = Player4Palette.colorScheme(),
        typography = type,
        shapes = MaterialTheme.shapes.copy(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(20.dp),
        ),
        content = content,
    )
}
