package com.netroretic.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = HydroSecondary,
    onSecondary = HydroOnSecondary,
    secondaryContainer = HydroSecondaryContainer,
    onSecondaryContainer = HydroOnSecondaryContainer,
    tertiary = LeafTertiary,
    onTertiary = LeafOnTertiary,
    tertiaryContainer = LeafTertiaryContainer,
    onTertiaryContainer = LeafOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = StopRed
)

private val DarkColors = darkColorScheme(
    primary = DarkEmeraldPrimary,
    onPrimary = DarkEmeraldOnPrimary,
    primaryContainer = DarkEmeraldPrimaryContainer,
    onPrimaryContainer = DarkEmeraldOnPrimaryContainer,
    secondary = DarkHydroSecondary,
    onSecondary = DarkHydroOnSecondary,
    secondaryContainer = DarkHydroSecondaryContainer,
    onSecondaryContainer = DarkHydroOnSecondaryContainer,
    tertiary = DarkLeafTertiary,
    onTertiary = DarkLeafOnTertiary,
    tertiaryContainer = DarkLeafTertiaryContainer,
    onTertiaryContainer = DarkLeafOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = StopRed
)

@Composable
fun NetroReticTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
