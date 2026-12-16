package com.notiglass.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.notiglass.app.data.ThemeMode

@Immutable
data class NotiGlassSemanticPalette(
    val active: Color,
    val onActiveContainer: Color,
    val activeContainer: Color,
    val warning: Color,
    val onWarningContainer: Color,
    val warningContainer: Color,
    val critical: Color,
    val onCriticalContainer: Color,
    val criticalContainer: Color,
    val cardBorder: Color,
    val frostedCardBg: Color,
    val frostedCardBgElevated: Color,
    val isDark: Boolean
)

private val DarkSemanticPalette = NotiGlassSemanticPalette(
    active = Color(0xFF2DD4BF),
    onActiveContainer = Color(0xFFCCFBF1),
    activeContainer = Color(0x2E2DD4BF),
    warning = Color(0xFFFBBF24),
    onWarningContainer = Color(0xFFFEF3C7),
    warningContainer = Color(0x2EF59E0B),
    critical = Color(0xFFFB7185),
    onCriticalContainer = Color(0xFFFFE4E6),
    criticalContainer = Color(0x2EF43F5E),
    cardBorder = Color(0x24FFFFFF),
    frostedCardBg = Color(0xCC111932),
    frostedCardBgElevated = Color(0xE6172242),
    isDark = true
)

private val LightSemanticPalette = NotiGlassSemanticPalette(
    active = Color(0xFF0F766E),
    onActiveContainer = Color(0xFF064E3B),
    activeContainer = Color(0x1F0D9488),
    warning = Color(0xFFB45309),
    onWarningContainer = Color(0xFF78350F),
    warningContainer = Color(0x24D97706),
    critical = Color(0xFFBE123C),
    onCriticalContainer = Color(0xFF881337),
    criticalContainer = Color(0x1FE11D48),
    cardBorder = Color(0x1F0F172A),
    frostedCardBg = Color(0xEAFFFFFF),
    frostedCardBgElevated = Color(0xFFFFFFFF),
    isDark = false
)

val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticPalette }

private val FrostedDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF062033),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = Color(0xFF312E81),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF042F2E),
    tertiaryContainer = Color(0xFF115E59),
    onTertiaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF080F24),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0F172A),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF192440),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    outlineVariant = Color(0xFF253252),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519)
)

private val FrostedLightColorScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF4F46E5),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF115E59),
    background = Color(0xFFF5F8FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE6EEF8),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = Color(0xFFBE123C),
    onError = Color(0xFFFFFFFF)
)

private val NotiGlassTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun isDarkThemeActive(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

@Composable
fun NotiGlassTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = isDarkThemeActive(themeMode)
    val context = LocalContext.current

    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FrostedDarkColorScheme
        else -> FrostedLightColorScheme
    }

    val semanticPalette = if (darkTheme) DarkSemanticPalette else LightSemanticPalette

    CompositionLocalProvider(LocalSemanticColors provides semanticPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NotiGlassTypography,
            content = content
        )
    }
}
