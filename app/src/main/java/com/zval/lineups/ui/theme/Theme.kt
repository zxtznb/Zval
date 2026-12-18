package com.zval.lineups.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ZvalDarkScheme = darkColorScheme(
    primary = ZvalColors.AttackRed,
    onPrimary = ZvalColors.TextPrimary,
    secondary = ZvalColors.DefenseCyan,
    onSecondary = ZvalColors.Canvas,
    tertiary = ZvalColors.LandGold,
    onTertiary = ZvalColors.Canvas,
    background = ZvalColors.Canvas,
    onBackground = ZvalColors.TextPrimary,
    surface = ZvalColors.Surface,
    onSurface = ZvalColors.TextPrimary,
    surfaceVariant = ZvalColors.SurfaceElevated,
    onSurfaceVariant = ZvalColors.TextSecondary,
    surfaceContainer = ZvalColors.Surface,
    surfaceContainerHigh = ZvalColors.SurfaceElevated,
    surfaceContainerHighest = ZvalColors.SurfaceElevated,
    surfaceContainerLow = ZvalColors.Surface,
    outline = ZvalColors.BorderSubtle,
    outlineVariant = ZvalColors.BorderSubtle,
    error = ZvalColors.AttackRed,
    onError = ZvalColors.TextPrimary,
    scrim = ZvalColors.Scrim,
)

@Composable
fun ZvalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZvalDarkScheme,
        typography = ZvalMaterialTypography,
        content = content,
    )
}
