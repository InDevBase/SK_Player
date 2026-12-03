package com.skplayer.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// SK Player brand palette — deep navy, blue and cyan.
val BrandNavy = Color(0xFF060D18)
val BrandPanel = Color(0xFF0D1A2B)
val BrandBlue = Color(0xFF1768F5)
val BrandCyan = Color(0xFF43B5FF)
val BrandText = Color(0xFFF7FBFF)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E9FF),
    onPrimaryContainer = Color(0xFF001B3D),
    secondary = Color(0xFF3D6EA8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE8FA),
    onSecondaryContainer = Color(0xFF0B1B2E),
    tertiary = Color(0xFF00639B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDE5FF),
    onTertiaryContainer = Color(0xFF001D31),
    background = Color(0xFFF6FAFF),
    onBackground = Color(0xFF101B29),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101B29),
    surfaceVariant = Color(0xFFE0E9F5),
    onSurfaceVariant = Color(0xFF41546B),
    outline = Color(0xFF71839A),
    outlineVariant = Color(0xFFC4D3E4),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6FBEFF),
    onPrimary = Color(0xFF002B52),
    primaryContainer = Color(0xFF123A6B),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = Color(0xFF8FD3FF),
    onSecondary = Color(0xFF00344F),
    secondaryContainer = Color(0xFF173B58),
    onSecondaryContainer = Color(0xFFD3ECFF),
    tertiary = Color(0xFF9CCBFF),
    onTertiary = Color(0xFF003353),
    tertiaryContainer = Color(0xFF0D4B77),
    onTertiaryContainer = Color(0xFFCDE5FF),
    background = BrandNavy,
    onBackground = BrandText,
    surface = Color(0xFF0B1626),
    onSurface = BrandText,
    surfaceVariant = Color(0xFF14243A),
    onSurfaceVariant = Color(0xFFA9BCD6),
    outline = Color(0xFF4B6480),
    outlineVariant = Color(0xFF1E3149),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.2.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun SKPlayerTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/**
 * Design tokens (P2-001). Components use these instead of ad-hoc numbers so
 * spacing, corner radii and touch targets stay consistent across screens.
 */
object Spacing {
    val screenH = 16.dp
    val screenV = 8.dp
    val section = 22.dp
    val item = 8.dp
    val tight = 4.dp
}

object Radius {
    val pill = 50.dp
    val card = 16.dp
    val sheet = 28.dp
}

object Sizes {
    /** P2-016: every primary touch target is at least 48dp. */
    val touchTarget = 48.dp
    val iconSmall = 18.dp
    val iconMedium = 22.dp

    /**
     * V03: the resume rail used a fixed 164dp card. On the 320dp-wide emulator that is more than
     * half the screen per card, so barely one and a half cards were visible: the rail read as
     * oversized and half empty, and on a 411dp phone the same fixed width left the same gap.
     *
     * The width is now derived from the screen so a rail always shows at least
     * [RAIL_VISIBLE_CARDS] cards, inside a floor and a ceiling. The maths is a pure function so
     * `RailCardWidthTest` can hold it to those properties.
     */
    // 96dp is the floor because a 240dp-wide window (a foldable's cover screen or a small
    // watch-sized pane) must still show two cards: (240 - 32 - 8) / 2.2 = 90.9dp would be
    // ideal, and a 120dp floor left it at 1.69 cards, which is the very defect V03 describes.
    const val RAIL_MIN_CARD_DP = 96f
    const val RAIL_MAX_CARD_DP = 148f
    const val RAIL_VISIBLE_CARDS = 2.2f
    const val RAIL_EDGE_PADDING_DP = 16f
    const val RAIL_GAP_DP = 8f

    /** Kept for call sites that cannot measure the window; the rail itself no longer uses it. */
    val thumbCard = 164.dp

    /** Card width in dp for a resume rail on a [screenWidthDp]-wide window. */
    fun railCardWidthDp(screenWidthDp: Int): Float {
        val available = screenWidthDp - 2f * RAIL_EDGE_PADDING_DP
        val ideal = (available - RAIL_GAP_DP) / RAIL_VISIBLE_CARDS
        return ideal.coerceIn(RAIL_MIN_CARD_DP, RAIL_MAX_CARD_DP)
    }

    /** How many full cards fit in [screenWidthDp] at the derived width (overlap counts). */
    fun railCardsVisible(screenWidthDp: Int): Float {
        val available = screenWidthDp - 2f * RAIL_EDGE_PADDING_DP
        return (available + RAIL_GAP_DP) / (railCardWidthDp(screenWidthDp) + RAIL_GAP_DP)
    }
}

object Elevation {
    val flat = 0.dp
    val raised = 2.dp
    val sheet = 8.dp
}
