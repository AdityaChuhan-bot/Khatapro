package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F3D3E),
    onPrimary = Color.White,
    secondary = Color(0xFF147D64),
    tertiary = Color(0xFFB77A36),
    background = Color(0xFFF6F8F7),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8F0ED),
    onSurface = Color(0xFF172220),
    onSurfaceVariant = Color(0xFF52625E)
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF84DCC8),
    onPrimary = Color(0xFF00382F),
    secondary = Color(0xFF7DD3B8),
    tertiary = Color(0xFFE6B878),
    background = Color(0xFF101817),
    surface = Color(0xFF17211F),
    surfaceVariant = Color(0xFF253330),
    onSurface = Color(0xFFE7F0EE),
    onSurfaceVariant = Color(0xFFB3C4BF)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
