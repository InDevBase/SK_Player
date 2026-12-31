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
 * Player chrome and dialog palette, kept in sync with the app's active B2 palette.
 *
 * Resolves the same effective palette the B2 shell uses (Premium palettes only when the
 * entitlement is active) and maps its dark tokens onto both the player tokens and the
 * Material3 [ColorScheme], keeping layout and contrast unchanged.
 */
object Player4Palette {
    // Balanced graphite defaults (synchronized with B2Theme; pure-black when AMOLED is active).
    var navy: Color by mutableStateOf(Color(0xFF16181D))
    var panel: Color by mutableStateOf(Color(0xFF20232A))
    var panel2: Color by mutableStateOf(Color(0xFF2A2E37))
    var blue: Color by mutableStateOf(Color(0xFF1768F5))
    var cyan: Color by mutableStateOf(Color(0xFF38BDF8))
    var onCyan: Color by mutableStateOf(Color(0xFF04131F))
    var text: Color by mutableStateOf(Color(0xFFF3F4F6))
    var secondary: Color by mutableStateOf(Color(0xFF949CA8))
    var trackRest: Color by mutableStateOf(Color(0xFF353A46))
    var glassFill: Color by mutableStateOf(Color(0xB820232A))
    var glassFillStrong: Color by mutableStateOf(Color(0xDB20232A))
    var glassBorder: Color by mutableStateOf(Color(0x1CFFFFFF))
    var scrimEdge: Color by mutableStateOf(Color(0xD80A0C10))
    var scrimMid: Color by mutableStateOf(Color(0x660A0C10))
    var activeStyle: PlayerStyle by mutableStateOf(PlayerStyle.DEFAULT)
    var isPreviewStyle: Boolean by mutableStateOf(false)

    fun apply(
        context: android.content.Context,
        previewStyleId: String? = null,
        allowPreview: Boolean = true,
    ): ResolvedPlayerStyle {
        val app = context.applicationContext
        val b2Prefs = com.skplayer.app.ui.b2.B2Prefs(app)
        val premium = com.skplayer.app.playback.PremiumEntitlement.isActive(app)
        applyPalette(b2Prefs.paletteId, premium)
        return applyStyle(
            savedStyleId = b2Prefs.playerStyleId,
            premiumActive = premium,
            previewStyleId = if (allowPreview) previewStyleId else null,
        )
    }

    fun applyPalette(paletteId: String?, premiumActive: Boolean) {
        val palette = com.skplayer.app.ui.b2.accessiblePalette(paletteId, premiumActive)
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
        glassFill = colors.surface.copy(alpha = 0.78f)
        glassFillStrong = colors.surface.copy(alpha = 0.90f)
        glassBorder = Color.White.copy(alpha = if (palette.id == "amoled") 0.14f else 0.10f)
        // Neutral high-contrast cinema edge scrims so controls stay readable over bright daylight
        // frames AND pure-black scenes without tinting or darkening the center video stage.
        scrimEdge = Color(0xD80A0C10)
        scrimMid = Color(0x660A0C10)
    }

    fun applyStyle(
        savedStyleId: String?,
        premiumActive: Boolean,
        previewStyleId: String? = null,
    ): ResolvedPlayerStyle {
        val resolved = resolvePlayerStyle(savedStyleId, previewStyleId, premiumActive)
        activeStyle = resolved.style
        isPreviewStyle = resolved.isPreview
        return resolved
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
