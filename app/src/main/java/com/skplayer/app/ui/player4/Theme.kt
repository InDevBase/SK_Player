package com.skplayer.app.ui.player4

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The same brand tokens the product uses: app/src/main/java/com/skplayer/app/ui/theme/Theme.kt
val BrandNavy = Color(0xFF060D18)
val BrandPanel = Color(0xFF0D1A2B)
val BrandPanel2 = Color(0xFF12233A)
val BrandBlue = Color(0xFF1768F5)
val BrandCyan = Color(0xFF43B5FF)
val BrandText = Color(0xFFF7FBFF)
val TextSecondary = Color(0xFF9FB3C8)
val TrackRest = Color(0xFF3A4A5C)
val ScrimTop = Color(0x33000000)
val ScrimMid = Color(0x24000000)
val ScrimBottom = Color(0x61000000)

private val Colors = darkColorScheme(
    primary = BrandCyan,
    onPrimary = BrandNavy,
    secondary = BrandBlue,
    background = BrandNavy,
    onBackground = BrandText,
    surface = BrandPanel,
    onSurface = BrandText,
    surfaceVariant = BrandPanel2,
    onSurfaceVariant = TextSecondary,
    error = Color(0xFFFF6B6B),
)

private val Type = Typography(
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 12.sp, color = TextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun SkDemoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, shapes = MaterialTheme.shapes.copy(
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(20.dp),
    ), content = content)
}
