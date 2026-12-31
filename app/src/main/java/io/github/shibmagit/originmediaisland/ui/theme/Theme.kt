package io.github.shibmagit.originmediaisland.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IslandVoid = Color(0xFF090D16)
val IslandSurface = Color(0xFF111827)
val IslandSurfaceVariant = Color(0xFF1B2436)
val IslandAccent = Color(0xFF4F9EFF)
val IslandAccentSoft = Color(0xFF1A3155)
val IslandCyan = Color(0xFF38BDF8)
val IslandSuccess = Color(0xFF34D399)
val IslandWarning = Color(0xFFFBBF24)
val IslandError = Color(0xFFF87171)
val IslandTextPrimary = Color(0xFFF3F6FC)
val IslandTextSecondary = Color(0xFF94A3B8)

private val DarkPalette = darkColorScheme(
    primary = IslandAccent,
    onPrimary = Color(0xFF06162E),
    primaryContainer = IslandAccentSoft,
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = IslandCyan,
    onSecondary = Color(0xFF061B26),
    background = IslandVoid,
    onBackground = IslandTextPrimary,
    surface = IslandSurface,
    onSurface = IslandTextPrimary,
    surfaceVariant = IslandSurfaceVariant,
    onSurfaceVariant = IslandTextSecondary,
    error = IslandError,
    outline = Color(0xFF28344B)
)

@Composable
fun OriginMediaIslandTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        typography = Typography(),
        content = content
    )
}
