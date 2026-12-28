package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AfterdarkColorScheme = darkColorScheme(
    primary = AmethystPrimary,
    onPrimary = OnAmethyst,
    primaryContainer = AmethystContainer,
    onPrimaryContainer = OnAmethystContainer,
    secondary = ChampagneSecondary,
    onSecondary = OnChampagne,
    secondaryContainer = ChampagneContainer,
    onSecondaryContainer = OnChampagneContainer,
    tertiary = VelvetTertiary,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = PrimaryText,
    surface = ObsidianSurface,
    onSurface = PrimaryText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SecondaryText,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceVariant,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceElevated,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = StatusError,
    onError = ObsidianBackground,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

@Composable
fun AfterdarkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AfterdarkColorScheme,
        typography = AfterdarkTypography,
        shapes = AfterdarkShapes,
        content = content
    )
}
