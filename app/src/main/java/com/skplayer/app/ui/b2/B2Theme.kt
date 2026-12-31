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

/** A selectable B2 accent theme; only accent colours change, layout and contrast stay fixed. */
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
)

private val freePalettes = setOf("b2", "emerald", "violet", "amber")

fun B2Palette.requiresPremium() = id !in freePalettes

fun accessiblePalette(id: String?, premium: Boolean): B2Palette =
    b2Palette(id).takeIf { premium || !it.requiresPremium() } ?: B2Palettes.first()

val B2Palettes: List<B2Palette> = listOf(
    B2Palette("b2", "Ocean Blue", "Default", 0xFF1768F5, 0xFFFFFFFF, 0xFF0B57C2, 0xFF38BDF8, 0xFF04131F, 0xFF7FB8FF),
    B2Palette("emerald", "Emerald", "Calm green", 0xFF0F766E, 0xFFFFFFFF, 0xFF0B5F59, 0xFF5EEAD4, 0xFF03211F, 0xFF2DD4BF),
    B2Palette("violet", "Violet", "Indigo", 0xFF4F46E5, 0xFFFFFFFF, 0xFF3F38B8, 0xFFA99BFF, 0xFF120A33, 0xFF8C7BFF),
    B2Palette("amber", "Amber", "Warm amber", 0xFF9A5B00, 0xFFFFFFFF, 0xFF7A4700, 0xFFFBBF24, 0xFF2A1A00, 0xFFF59E0B),
    B2Palette("signature", "Emerald Signature", "Premium · Jade", 0xFF006348, 0xFFFFFFFF, 0xFF004C36, 0xFF38EDAC, 0xFF002A1D, 0xFF89F8CD),
    B2Palette("amoled", "Midnight AMOLED", "Premium · Black", 0xFF334188, 0xFFFFFFFF, 0xFF212C68, 0xFFD1CEFF, 0xFF17143D, 0xFFA9ACFF),
    B2Palette("sapphire", "Royal Sapphire", "Premium · Cobalt", 0xFF2144B0, 0xFFFFFFFF, 0xFF122F91, 0xFF92ACFF, 0xFF061641, 0xFFB6CAFF),
    B2Palette("gold", "Obsidian Gold", "Premium · Gold", 0xFF735100, 0xFFFFFFFF, 0xFF594000, 0xFFFFD578, 0xFF2D2000, 0xFFFFE4A5),
)

fun b2Palette(id: String?): B2Palette =
    B2Palettes.firstOrNull { it.id == id } ?: B2Palettes.first()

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
        // Classic white & soft-neutral Light theme: clean tonal contrast without heavy borders.
        B2Colors(
            light = true,
            bg = Color(0xFFF6F7F9),
            surface = Color(0xFFFFFFFF),
            surface2 = Color(0xFFEEF1F5),
            surface3 = Color(0xFFE2E6EC),
            line = Color(0x140F172A),
            lineStrong = Color(0x290F172A),
            text = Color(0xFF111827),
            text2 = Color(0xFF4B5563),
            muted = Color(0xFF6B7280),
            danger = Color(0xFFC62828),
            ok = Color(0xFF16794E),
            scrim = Color(0x800F172A),
            accent = Color(pal.lightAccent),
            onAccent = Color(pal.lightOnAccent),
            accentSoft = Color(pal.lightAccent).copy(alpha = 0.10f),
            accentDeep = Color(pal.lightAccentDeep),
            onAccentDeep = Color(0xFFFFFFFF),
        )
    } else {
        // Balanced graphite Dark surface ladder (replaces heavy near-black panels),
        // while retaining Midnight AMOLED as an explicit optional pure-black theme.
        val bg = when (pal.id) {
            "amoled" -> Color.Black
            "gold" -> Color(0xFF191714)
            "sapphire" -> Color(0xFF141926)
            "signature" -> Color(0xFF131C19)
            else -> Color(0xFF16181D)
        }
        val surface = when (pal.id) {
            "amoled" -> Color(0xFF101216)
            "gold" -> Color(0xFF24211D)
            "sapphire" -> Color(0xFF1E2536)
            "signature" -> Color(0xFF1C2824)
            else -> Color(0xFF20232A)
        }
        val surface2 = when (pal.id) {
            "amoled" -> Color(0xFF1A1D24)
            "gold" -> Color(0xFF2F2B26)
            "sapphire" -> Color(0xFF273046)
            "signature" -> Color(0xFF253530)
            else -> Color(0xFF2A2E37)
        }
        val surface3 = when (pal.id) {
            "amoled" -> Color(0xFF262B34)
            "gold" -> Color(0xFF3C3730)
            "sapphire" -> Color(0xFF323E59)
            "signature" -> Color(0xFF30443D)
            else -> Color(0xFF353A46)
        }
        B2Colors(
            light = false,
            bg = bg,
            surface = surface,
            surface2 = surface2,
            surface3 = surface3,
            line = if (pal.id == "amoled") Color(0x1CFFFFFF) else Color(0x14FFFFFF),
            lineStrong = if (pal.id == "amoled") Color(0x30FFFFFF) else Color(0x24FFFFFF),
            text = Color(0xFFF3F4F6),
            text2 = Color(0xFFC7CDD6),
            muted = Color(0xFF949CA8),
            danger = Color(0xFFFF6B6B),
            ok = Color(0xFF57D9A3),
            scrim = Color(0x9E080A0F),
            accent = Color(pal.darkAccent),
            onAccent = Color(pal.darkOnAccent),
            accentSoft = Color(pal.darkAccent).copy(alpha = 0.14f),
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
