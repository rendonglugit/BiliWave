package com.biliwave.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BiliWaveColors {
    val BackgroundPrimary = Color(0xFF0A0A0C)
    val SurfaceElevated = Color(0xFF141418)
    val SurfaceHover = Color(0xFF1E1E24)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF9898A6)
    val AccentPrimary = Color(0xFFFB7299)
    val DividerSubtle = Color(0xFF24242C)
}

private val BiliWaveDarkColorScheme = darkColorScheme(
    primary = BiliWaveColors.AccentPrimary,
    onPrimary = Color.Black,
    background = BiliWaveColors.BackgroundPrimary,
    onBackground = BiliWaveColors.TextPrimary,
    surface = BiliWaveColors.SurfaceElevated,
    onSurface = BiliWaveColors.TextPrimary,
    surfaceVariant = BiliWaveColors.SurfaceHover,
    onSurfaceVariant = BiliWaveColors.TextSecondary,
    outlineVariant = BiliWaveColors.DividerSubtle,
)

@Composable
fun BiliWaveTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BiliWaveDarkColorScheme,
        content = content,
    )
}
