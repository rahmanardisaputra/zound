package com.woka.zound.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ZoundDarkColorScheme = darkColorScheme(
    primary = ZoundTextPrimary,
    onPrimary = ZoundBlack,
    primaryContainer = ZoundCrimson,
    onPrimaryContainer = ZoundTextPrimary,
    secondary = ZoundCrimson,
    onSecondary = ZoundTextPrimary,
    secondaryContainer = ZoundSurfaceVariant,
    onSecondaryContainer = ZoundTextPrimary,
    tertiary = ZoundCrimsonSoft,
    onTertiary = ZoundTextPrimary,
    background = ZoundBackground,
    onBackground = ZoundTextPrimary,
    surface = ZoundSurface,
    onSurface = ZoundTextPrimary,
    surfaceVariant = ZoundSurfaceVariant,
    onSurfaceVariant = ZoundTextSecondary,
    surfaceContainerLowest = ZoundBlack,
    surfaceContainerLow = ZoundSurface,
    surfaceContainer = ZoundSurfaceElevated,
    surfaceContainerHigh = ZoundSurfaceVariant,
    surfaceContainerHighest = ZoundSurfaceHigh,
    outline = ZoundDivider,
    outlineVariant = ZoundChipBorder,
)

@Composable
fun ZoundTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZoundDarkColorScheme,
        typography = ZoundTypography,
        content = content
    )
}
