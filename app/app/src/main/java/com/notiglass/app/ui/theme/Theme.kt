package com.notiglass.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * پالت دقیق Liquid Glass الهام‌گرفته از طراحی Sileo (دارک عمیق، هاله آبی-بنفش بالا، پیل‌های سفید براق و دکمه‌های نقطه‌دار نئونی).
 */
object NotiGlassColors {
    val ObsidianBg = Color(0xFF07090F)
    val CardSurface = Color(0xCC12151E)
    val CardSurfaceElevated = Color(0xE6171B26)
    val PillSurface = Color(0xFF1D212D)
    val PillBorder = Color(0x24FFFFFF)
    val CardBorder = Color(0x1CFFFFFF)
    val SpecularTop = Color(0x38FFFFFF)

    // هاله نوری بالای صفحه (Aurora Header)
    val AuroraBlue = Color(0xFF3B82F6)
    val AuroraIndigo = Color(0xFF6366F1)
    val AuroraViolet = Color(0xFF9333EA)

    // رنگ‌های نئونی وضعیت (دقیقاً مطابق پیل‌های Success / Error / Warning / Info / Action)
    val NeonGreen = Color(0xFF22C55E)
    val NeonMint = Color(0xFF10E59B)
    val NeonRed = Color(0xFFFF4B6E)
    val NeonCoral = Color(0xFFFF4D8D)
    val NeonAmber = Color(0xFFF59E0B)
    val NeonCyan = Color(0xFF38BDF8)
    val NeonViolet = Color(0xFFA855F7)

    // رنگ پیل فعال سفید درخشان سبک Sileo
    val ActivePillBg = Color(0xFFF8FAFC)
    val ActivePillText = Color(0xFF090C12)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF9CA8BF)
    val TextMuted = Color(0xFF6B768C)
}

private val SileoDarkColorScheme = darkColorScheme(
    primary = NotiGlassColors.AuroraBlue,
    secondary = NotiGlassColors.NeonViolet,
    tertiary = NotiGlassColors.NeonMint,
    background = NotiGlassColors.ObsidianBg,
    surface = NotiGlassColors.CardSurface,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = NotiGlassColors.TextPrimary,
    onSurface = NotiGlassColors.TextPrimary,
    error = NotiGlassColors.NeonRed
)

private val NotiGlassTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        color = NotiGlassColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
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
        fontSize = 13.sp,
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
        colorScheme = SileoDarkColorScheme,
        typography = NotiGlassTypography,
        content = content
    )
}
