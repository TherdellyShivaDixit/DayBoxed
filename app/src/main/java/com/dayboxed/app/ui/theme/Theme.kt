package com.dayboxed.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DayBoxedColorScheme = darkColorScheme(
    primary = LetterboxdGreen,
    onPrimary = CharcoalBg,
    secondary = TextSecondary,
    onSecondary = CharcoalBg,
    background = CharcoalBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder,
    error = DangerRed,
    onError = TextPrimary
)

@Composable
fun DayBoxedTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DayBoxedColorScheme,
        typography = DayBoxedTypography,
        content = content
    )
}
