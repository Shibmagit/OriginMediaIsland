package io.github.shibmagit.originmediaisland.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.shibmagit.originmediaisland.data.AppThemeMode

val IslandSuccess = Color(0xFF10B981)
val IslandWarning = Color(0xFFF59E0B)
val IslandError = Color(0xFFEF4444)
val IslandAccentDark = Color(0xFF4F9EFF)
val IslandCyanDark = Color(0xFF38BDF8)
val IslandAccentLight = Color(0xFF0061E0)
val IslandCyanLight = Color(0xFF0284C7)

private val DarkPalette = darkColorScheme(
    primary = IslandAccentDark,
    onPrimary = Color(0xFF06162E),
    primaryContainer = Color(0xFF1A3155),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = IslandCyanDark,
    onSecondary = Color(0xFF061B26),
    background = Color(0xFF090D16),
    onBackground = Color(0xFFF3F6FC),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF3F6FC),
    surfaceVariant = Color(0xFF1B2436),
    onSurfaceVariant = Color(0xFF94A3B8),
    error = IslandError,
    outline = Color(0xFF28344B)
)

private val LightPalette = lightColorScheme(
    primary = IslandAccentLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAE9FF),
    onPrimaryContainer = Color(0xFF00327A),
    secondary = IslandCyanLight,
    onSecondary = Color.White,
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE6EDF6),
    onSurfaceVariant = Color(0xFF526075),
    error = IslandError,
    outline = Color(0xFFCBD5E1)
)

@Composable
fun OriginMediaIslandTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkPalette else LightPalette,
        typography = Typography(),
        content = content
    )
}
