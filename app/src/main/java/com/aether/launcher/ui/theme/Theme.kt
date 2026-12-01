package com.aether.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aether.launcher.model.LauncherThemePreset

val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

@Composable
fun AetherLauncherTheme(
    preset: LauncherThemePreset = LauncherThemePreset.AETHER_CYBER,
    content: @Composable () -> Unit
) {
    val primary = Color(preset.primaryHex)
    val secondary = Color(preset.secondaryHex)
    val bg = Color(preset.bgHex)
    val surface = Color(preset.surfaceHex)

    val colorScheme = darkColorScheme(
        primary = primary,
        secondary = secondary,
        tertiary = primary,
        background = bg,
        surface = surface,
        surfaceVariant = surface.copy(alpha = 0.85f),
        onPrimary = Color(0xFF041014),
        onSecondary = Color(0xFF041014),
        onBackground = TextPrimary,
        onSurface = TextPrimary,
        onSurfaceVariant = TextSecondary
    )

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
