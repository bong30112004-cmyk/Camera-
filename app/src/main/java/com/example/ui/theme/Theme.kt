package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val LuminaDarkColorScheme = darkColorScheme(
    primary = IosAmber,
    onPrimary = OnIosAmber,
    primaryContainer = IosAmberContainer,
    onPrimaryContainer = IosAmber,
    secondary = CrispWhite,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedPillSurface,
    onSecondaryContainer = CrispWhite,
    tertiary = OpticalEmerald,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = StudioCharcoal,
    onSurface = CrispWhite,
    surfaceVariant = ControlDeckSurface,
    onSurfaceVariant = SilverText,
    outline = SubtleBorder,
    error = CoralAlert,
    onError = CrispWhite
)

@Composable
fun LuminaCamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LuminaDarkColorScheme,
        typography = AppTypography,
        content = content
    )
}
