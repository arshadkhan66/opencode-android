package com.aicore.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF062018),
    primaryContainer = AccentMuted,
    onPrimaryContainer = TextPrimary,
    secondary = Accent,
    onSecondary = Color(0xFF062018),
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = DarkOutline,
    error = Danger,
    onError = Color(0xFF1A0000)
)

@Composable
fun AiCoreTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    // v0.1 is dark-themed and mobile-first by default.
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
