package com.skplayer.app.ui.b2

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A selectable B2 theme; layout and contrast rules stay fixed.
 *
 * Themes marked [premium] belong to the unified Premium entitlement (one lifetime purchase
 * covers every premium theme, including future ones added here with `premium = true`).
 * Optional dark background overrides let AMOLED / obsidian themes use their own surfaces.
 */
data class B2Palette(
    val id: String,
    val name: String,
    val description: String,
    val lightAccent: Long,
    val lightOnAccent: Long,
    val lightAccentDeep: Long,
    val darkAccent: Long,
    val darkOnAccent: Long,
    val darkAccentDeep: Long,
    val premium: Boolean = false,
    val darkBg: Long? = null,
    val darkSurface: Long? = null,
    val darkSurface2: Long? = null,
)

val B2Palettes: List<B2Palette> = listOf(
    B2Palette("b2", "B2 Blue", "Approved default", 0xFF1768F5, 0xFFFFFFFF, 0xFF0B57C2, 0xFF43B5FF, 0xFF04131F, 0xFF7FB8FF),
    // Emerald was free in the published 4.2 preview line: it must stay free so no existing user
    // loses a theme they already use. The Premium "Emerald Signature" is a distinct palette.
    B2Palette("emerald", "Emerald", "Calm green accent", 0xFF0F766E, 0xFFFFFFFF, 0xFF0B5F59, 0xFF5EEAD4, 0xFF03211F, 0xFF2DD4BF),
    B2Palette("violet", "Violet", "Indigo accent", 0xFF4F46E5, 0xFFFFFFFF, 0xFF3F38B8, 0xFFA99BFF, 0xFF120A33, 0xFF8C7BFF),
    B2Palette("amber", "Amber", "Warm accent", 0xFF9A5B00, 0xFFFFFFFF, 0xFF7A4700, 0xFFFBBF24, 0xFF2A1A00, 0xFFF59E0B),
    B2Palette("signature", "Emerald Signature", "Premium tuned deep green", 0xFF047857, 0xFFFFFFFF, 0xFF035E44, 0xFF34D399, 0xFF032A20, 0xFF1FB683, premium = true, darkBg = 0xFF04140F, darkSurface = 0xFF0A1C16, darkSurface2 = 0xFF12271F),
    B2Palette("midnight", "Midnight AMOLED", "True black for OLED screens", 0xFF1D4ED8, 0xFFFFFFFF, 0xFF173EA8, 0xFF6EE7FF, 0xFF001018, 0xFF103B5C, premium = true, darkBg = 0xFF000000, darkSurface = 0xFF08090A, darkSurface2 = 0xFF141619),
    B2Palette("royal", "Royal Sapphire", "Deep sapphire accent", 0xFF1E40AF, 0xFFFFFFFF, 0xFF17308A, 0xFF5B8DEF, 0xFF06132E, 0xFF1D3A8A, premium = true),
    B2Palette("obsidian", "Obsidian Gold", "Black glass, warm gold", 0xFF8A5A00, 0xFFFFFFFF, 0xFF6B4500, 0xFFE7B65A, 0xFF241800, 0xFF7A5A1E, premium = true, darkBg = 0xFF050505, darkSurface = 0xFF0D0C0A, darkSurface2 = 0xFF17140F),
)

fun b2Palette(id: String?): B2Palette =
    B2Palettes.firstOrNull { it.id == id } ?: B2Palettes.first()

/** The palette that is actually applied: a premium theme falls back to B2 Blue without Premium. */
fun b2EffectivePalette(id: String?, premiumActive: Boolean): B2Palette {
    val palette = b2Palette(id)
    return if (!palette.premium || premiumActive) palette else B2Palettes.first()
}

@Immutable
data class B2Colors(
    val light: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val text2: Color,
    val muted: Color,
    val danger: Color,
    val ok: Color,
    val scrim: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val accentDeep: Color,
    val onAccentDeep: Color,
)

fun b2Colors(light: Boolean, paletteId: String?): B2Colors {
    val pal = b2Palette(paletteId)
    return if (light) {
        B2Colors(
            light = true,
            bg = Color(0xFFFFFFFF),
            surface = Color(0xFFFFFFFF),
            surface2 = Color(0xFFF2F5F9),
            surface3 = Color(0xFFD9E2EC),
            line = Color(0x1F0F172A),
            lineStrong = Color(0x3D0F172A),
            text = Color(0xFF101828),
            text2 = Color(0xFF344054),
            muted = Color(0xFF5A6878),
            danger = Color(0xFFC62828),
            ok = Color(0xFF16794E),
            scrim = Color(0x850C121C),
            accent = Color(pal.lightAccent),
            onAccent = Color(pal.lightOnAccent),
            accentSoft = Color(pal.lightAccent).copy(alpha = 0.11f),
            accentDeep = Color(pal.lightAccentDeep),
            onAccentDeep = Color(0xFFFFFFFF),
        )
    } else {
        B2Colors(
            light = false,
            bg = Color(pal.darkBg ?: 0xFF101418),
            surface = Color(pal.darkSurface ?: 0xFF171C21),
            surface2 = Color(pal.darkSurface2 ?: 0xFF1F262D),
            surface3 = Color(0xFF2D3640),
            line = Color(0x17FFFFFF),
            lineStrong = Color(0x33FFFFFF),
            text = Color(0xFFF2F6FA),
            text2 = Color(0xFFC3CED9),
            muted = Color(0xFF93A3B4),
            danger = Color(0xFFFF6B6B),
            ok = Color(0xFF57D9A3),
            scrim = Color(0xAD04080C),
            accent = Color(pal.darkAccent),
            onAccent = Color(pal.darkOnAccent),
            accentSoft = Color(pal.darkAccent).copy(alpha = 0.15f),
            accentDeep = Color(pal.darkAccentDeep),
            onAccentDeep = Color(0xFF041428),
        )
    }
}

val LocalB2Colors = staticCompositionLocalOf { b2Colors(false, "b2") }

private val B2Typography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
)

private val B2Shapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
)

object B2Tokens {
    val tap = 48.dp
    val pageH = 14.dp
    val radiusCard = 12.dp
}

/**
 * Applies the approved B2 palette to both B2 primitives and Material3 dialogs used by shared
 * legacy UI (About & Legal), so dialogs opened from Settings match the B2 theme.
 */
@Composable
fun B2Theme(light: Boolean, paletteId: String?, content: @Composable () -> Unit) {
    val colors = b2Colors(light, paletteId)
    val scheme = if (light) {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            surface = colors.surface,
            onSurface = colors.text,
            background = colors.bg,
            onBackground = colors.text,
            error = colors.danger,
            onError = Color.White,
            surfaceVariant = colors.surface2,
            onSurfaceVariant = colors.text2,
            outline = colors.lineStrong,
        )
    } else {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            surface = colors.surface,
            onSurface = colors.text,
            background = colors.bg,
            onBackground = colors.text,
            error = colors.danger,
            onError = Color(0xFF410002),
            surfaceVariant = colors.surface2,
            onSurfaceVariant = colors.text2,
            outline = colors.lineStrong,
        )
    }
    CompositionLocalProvider(LocalB2Colors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = B2Typography, shapes = B2Shapes) {
            content()
        }
    }
}
