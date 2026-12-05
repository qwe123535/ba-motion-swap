package com.qwe123535.bamotionswap.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD4FF),
    onPrimary = Color(0xFF06222E),
    primaryContainer = Color(0xFF1B3A4A),
    onPrimaryContainer = Color(0xFFCDEBFF),
    secondary = Color(0xFFFFC9A0),
    background = Color(0xFF0B0E14),
    onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF121822),
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF1C2431),
    onSurfaceVariant = Color(0xFFA9B6C6),
    outline = Color(0xFF39465A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1565C0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E8FF),
    onPrimaryContainer = Color(0xFF06222E),
    secondary = Color(0xFFB26A00),
    background = Color(0xFFF6F8FB),
    onBackground = Color(0xFF121822),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121822),
    surfaceVariant = Color(0xFFE7EDF5),
    onSurfaceVariant = Color(0xFF44506080),
    outline = Color(0xFFC3CEDA),
)

@Composable
fun BAMotionSwapTheme(theme: String, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
