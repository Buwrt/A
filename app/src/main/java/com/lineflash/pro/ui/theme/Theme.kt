package com.lineflash.pro.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val BgDeep = Color(0xFF0E1014)
val BgSurface = Color(0xFF161A21)
val BgSurfaceVariant = Color(0xFF1F2530)
val BgElevated = Color(0xFF222B38)
val LogBg = Color(0xFF10141C)
val BrandBlue = Color(0xFF2E7DFF)
val BrandBlueBright = Color(0xFF5B9DFF)
val BrandTeal = Color(0xFF00C2A8)
val BrandTealBright = Color(0xFF3DE3C8)
val TextPrimary = Color(0xFFE8EDF5)
val TextSecondary = Color(0xFF9AA6B8)
val TextTertiary = Color(0xFF62708A)
val LogGreen = Color(0xFF7FE0A0)
val LogAmber = Color(0xFFFFC857)
val LogRed = Color(0xFFFF6B6B)
val DangerRed = Color(0xFFFF5A5F)
val SuccessGreen = Color(0xFF34D399)
val AccentPurple = Color(0xFF8B7CFF)

private val DarkColors = darkColorScheme(
    primary = BrandBlueBright,
    onPrimary = Color(0xFF0F1215),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = BrandBlueBright,
    secondary = BrandTealBright,
    onSecondary = Color(0xFF0F1215),
    secondaryContainer = Color(0xFF123330),
    onSecondaryContainer = BrandTealBright,
    tertiary = AccentPurple,
    onTertiary = Color(0xFF0F1215),
    background = BgDeep,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = BgSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = BrandBlue,
    error = DangerRed,
    onError = Color(0xFF0F1215),
    outlineVariant = TextTertiary
)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    secondary = BrandTeal,
    tertiary = AccentPurple,
    background = Color(0xFFF5F6FA),
    onBackground = Color(0xFF1A1C24),
    surface = Color.White,
    onSurface = Color(0xFF1A1C24),
    surfaceVariant = Color(0xFFEEEFF4),
    onSurfaceVariant = Color(0xFF555C6E),
    error = DangerRed,
    outlineVariant = Color(0xFF888FA6)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

private val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 0.5.sp
    )
)

@Composable
fun LineFlashTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content
    )
}
