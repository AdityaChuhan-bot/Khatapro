package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.ThemeMode
import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.LocalKhataStrings
import com.example.ui.i18n.stringsFor

@Immutable
data class KhataSemanticColors(
    val receivable: Color,
    val receivableContainer: Color,
    val payable: Color,
    val payableContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val goldAccent: Color
)

val LocalKhataColors = staticCompositionLocalOf {
    KhataSemanticColors(
        receivable = ReceivableGreenLight,
        receivableContainer = ReceivableGreenContainerLight,
        payable = PayableRedLight,
        payableContainer = PayableRedContainerLight,
        warning = WarningAmberLight,
        warningContainer = WarningAmberContainerLight,
        glassSurface = LightGlassSurface,
        glassBorder = LightGlassBorder,
        heroStart = EmeraldDeep,
        heroEnd = EmeraldPrimary,
        goldAccent = GoldAccent
    )
}

private val LightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldDeep,
    secondary = GoldAccent,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF422C08),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = PayableRedLight,
    errorContainer = PayableRedContainerLight
)

private val DarkColors = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF042224),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFFB5E6EA),
    secondary = GoldAccent,
    onSecondary = Color(0xFF281B04),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = Color(0xFFF6DFB8),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E293B),
    error = PayableRedDark,
    errorContainer = PayableRedContainerDark
)

private val KhataShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhataProTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.ENGLISH,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val semanticColors = if (isDark) {
        KhataSemanticColors(
            receivable = ReceivableGreenDark,
            receivableContainer = ReceivableGreenContainerDark,
            payable = PayableRedDark,
            payableContainer = PayableRedContainerDark,
            warning = WarningAmberDark,
            warningContainer = WarningAmberContainerDark,
            glassSurface = DarkGlassSurface,
            glassBorder = DarkGlassBorder,
            heroStart = Color(0xFF0C2D2E),
            heroEnd = Color(0xFF14484F),
            goldAccent = GoldAccent
        )
    } else {
        KhataSemanticColors(
            receivable = ReceivableGreenLight,
            receivableContainer = ReceivableGreenContainerLight,
            payable = PayableRedLight,
            payableContainer = PayableRedContainerLight,
            warning = WarningAmberLight,
            warningContainer = WarningAmberContainerLight,
            glassSurface = LightGlassSurface,
            glassBorder = LightGlassBorder,
            heroStart = EmeraldDeep,
            heroEnd = EmeraldPrimary,
            goldAccent = GoldAccent
        )
    }

    CompositionLocalProvider(
        LocalKhataColors provides semanticColors,
        LocalKhataStrings provides stringsFor(language)
    ) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColors else LightColors,
            typography = Typography,
            shapes = KhataShapes,
            content = content
        )
    }
}
