package com.aether.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeepObsidian = Color(0xFF090C10)
val SurfaceDark = Color(0xFF121721)
val SurfaceElevated = Color(0xFF1A2230)
val AetherCyan = Color(0xFF00E5FF)
val AetherEmerald = Color(0xFF10B981)
val AetherViolet = Color(0xFF8B5CF6)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val AetherDarkColorScheme = darkColorScheme(
    primary = AetherCyan,
    secondary = AetherEmerald,
    tertiary = AetherViolet,
    background = DeepObsidian,
    surface = SurfaceDark,
    surfaceVariant = SurfaceElevated,
    onPrimary = Color(0xFF001F24),
    onSecondary = Color.White,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary
)

@Composable
fun AetherLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AetherDarkColorScheme,
        content = content
    )
}
