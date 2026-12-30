package com.example.dram_app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val StudioDarkColorScheme = darkColorScheme(
    primary = LeftStickCyan,
    onPrimary = StudioBg,
    secondary = RightStickAmber,
    onSecondary = StudioBg,
    tertiary = NeonViolet,
    onTertiary = TextPrimary,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    error = RecordRed,
    onError = TextPrimary
)

@Composable
fun Dram_appTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = Typography,
        content = content
    )
}
