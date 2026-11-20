package com.notiglass.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object NotiGlassColors {
    val ObsidianBg = Color(0xFF05070E)
    val MidnightSurface = Color(0xFF0C1222)
    val GlassFill = Color(0x14FFFFFF)
    val GlassFillStrong = Color(0x1FFFFFFF)
    val GlassBorderTop = Color(0x3DFFFFFF)
    val GlassBorderBottom = Color(0x0DFFFFFF)

    val NeonCyan = Color(0xFF00F0FF)
    val NeonViolet = Color(0xFFA855F7)
    val NeonMint = Color(0xFF10F5A0)
    val NeonCoral = Color(0xFFFF4D8D)
    val NeonAmber = Color(0xFFFFB84D)

    val TextPrimary = Color(0xFFF5F8FF)
    val TextSecondary = Color(0xFFA3B1CC)
    val TextMuted = Color(0xFF6B7894)
}

private val DarkNeonColorScheme = darkColorScheme(
    primary = NotiGlassColors.NeonCyan,
    secondary = NotiGlassColors.NeonViolet,
    tertiary = NotiGlassColors.NeonMint,
    background = NotiGlassColors.ObsidianBg,
    surface = NotiGlassColors.MidnightSurface,
    onPrimary = Color(0xFF041016),
    onSecondary = Color.White,
    onBackground = NotiGlassColors.TextPrimary,
    onSurface = NotiGlassColors.TextPrimary,
    error = NotiGlassColors.NeonCoral
)

private val NotiGlassTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        color = NotiGlassColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        color = NotiGlassColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = NotiGlassColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
        color = NotiGlassColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = NotiGlassColors.TextSecondary
    )
)

@Composable
fun NotiGlassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkNeonColorScheme,
        typography = NotiGlassTypography,
        content = content
    )
}
