package com.aether.launcher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aether.launcher.model.LauncherThemePreset

val TextPrimary = Color(0xFFF4F6F8)
val TextSecondary = Color(0xFF9BA3B0)

@Composable
fun AetherLauncherTheme(
    preset: LauncherThemePreset = LauncherThemePreset.AETHER_SLATE,
    content: @Composable () -> Unit
) {
    val primary = Color(preset.primaryHex)
    val secondary = Color(preset.secondaryHex)
    val bg = Color(preset.bgHex)
    val surface = Color(preset.surfaceHex)

    val colorScheme = if (preset == LauncherThemePreset.LIGHT_MODE) {
        lightColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = primary,
            background = bg,
            surface = surface,
            surfaceVariant = Color(0xFFE5E7EB),
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = Color(0xFF111827),
            onSurface = Color(0xFF111827),
            onSurfaceVariant = Color(0xFF4B5563)
        )
    } else {
        darkColorScheme(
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
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
