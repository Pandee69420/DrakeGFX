package com.example.drakegfx.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val colors = darkColorScheme(
    primary = Lime,
    onPrimary = Ink,
    primaryContainer = Color(0xFF2B3B1B),
    onPrimaryContainer = Lime,
    secondary = SkyBlue,
    onSecondary = Ink,
    secondaryContainer = Color(0xFF1D3854),
    onSecondaryContainer = Color(0xFFD2E8FF),
    background = Ink,
    surface = Panel,
    surfaceContainerHigh = Color(0xFF242C39),
    onSurfaceVariant = Muted,
    outline = Color(0xFF454E61),
    error = Color(0xFFFFA494)
)

@Composable
fun DrakeGFXTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = Typography, content = content)
}
