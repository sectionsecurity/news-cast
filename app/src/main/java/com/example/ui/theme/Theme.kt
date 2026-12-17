package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NewsCastDarkColorScheme = darkColorScheme(
    primary = BroadcastBlue,
    onPrimary = TextPrimary,
    primaryContainer = BroadcastBlueContainer,
    onPrimaryContainer = BroadcastBlueBright,
    secondary = SkyCyan,
    onSecondary = NavyBackground,
    secondaryContainer = SkyCyanContainer,
    onSecondaryContainer = SkyCyan,
    tertiary = BroadcastBlueBright,
    onTertiary = NavyBackground,
    background = NavyBackground,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavySurfaceVariant,
    surfaceContainerHigh = NavySurfaceHigh,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = StatusError,
    onError = TextPrimary,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

val NewsCastShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NewsCastTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NewsCastDarkColorScheme,
        typography = NewsCastTypography,
        shapes = NewsCastShapes,
        content = content
    )
}
