package com.example.diabetesassistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalIsDarkTheme = staticCompositionLocalOf { false }

enum class AppThemeMode {
    FOLLOW_SYSTEM,
    LIGHT,
    DARK,
}

// ─── 浅色方案（Clinical Minimalism 中性底盘 × 植物森绿品牌色） ─────────────
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF1B6B46),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F3EC),
    onPrimaryContainer = Color(0xFF0E3B26),
    secondary = Color(0xFF3730A3),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFF1F3F5),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFE8ECEF),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

// ─── 深色方案（Ultrahuman 式深石墨画布 × 克制森绿微光） ─────────────────────
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF052E1C),
    primaryContainer = Color(0xFF123023),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFA5B4FC),
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = Color(0xFF1B1F36),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2C2111),
    background = Color(0xFF111214),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF181A1D),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF22252A),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF26292E),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0A0A),
)

@Composable
fun DiabetesAssistantTheme(
    themeMode: AppThemeMode = AppThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        AppThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalIsDarkTheme provides useDark) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
