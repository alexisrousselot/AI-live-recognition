package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ScanArDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = OpticalCyanDeep,
    onPrimaryContainer = OpticalCyanBright,
    secondary = AmberPulse,
    onSecondary = ObsidianVoid,
    secondaryContainer = AmberDeep,
    onSecondaryContainer = AmberPulse,
    tertiary = EmeraldLock,
    onTertiary = ObsidianVoid,
    tertiaryContainer = EmeraldDeep,
    onTertiaryContainer = EmeraldLock,
    error = CoralAlert,
    onError = ObsidianVoid,
    errorContainer = CoralDeep,
    onErrorContainer = CoralAlert,
    background = ObsidianVoid,
    onBackground = FrostWhite,
    surface = ObsidianSurface,
    onSurface = FrostWhite,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = SlateMist,
    outline = HudGlassBorder,
    outlineVariant = HudGlassSubtleBorder
)

@Composable
fun ScanArTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ScanArDarkColorScheme,
        typography = Typography,
        content = content
    )
}
