package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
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
    val goldAccent: Color,
    val isDark: Boolean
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
        goldAccent = GoldAccent,
        isDark = false
    )
}

internal val MidnightEmeraldLightColors = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldDeep,
    secondary = LightSecondary,
    onSecondary = LightOnSurface,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSurface,
    tertiary = GoldAccent,
    onTertiary = Color.White,
    tertiaryContainer = GoldContainerLight,
    onTertiaryContainer = Color(0xFF47371A),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFF4F6F3),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE7EDE9),
    surfaceContainerHighest = Color(0xFFDFE7E2),
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = PayableRedLight,
    onError = Color.White,
    errorContainer = PayableRedContainerLight,
    onErrorContainer = Color(0xFF5E1B1B)
)

internal val MidnightEmeraldDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = Color(0xFF0E2119),
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = GoldAccentDark,
    onTertiary = Color(0xFF2B210E),
    tertiaryContainer = GoldContainerDark,
    onTertiaryContainer = GoldOnContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = Color(0xFF0C120F),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = Color(0xFF1B2722),
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF27352E),
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = PayableRedDark,
    onError = Color(0xFF330C0E),
    errorContainer = PayableRedContainerDark,
    onErrorContainer = Color(0xFFFFD6D6)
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

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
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
            heroStart = DarkHeroStart,
            heroEnd = DarkHeroEnd,
            goldAccent = GoldAccentDark,
            isDark = true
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
            goldAccent = GoldAccent,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalKhataColors provides semanticColors,
        LocalKhataStrings provides stringsFor(language)
    ) {
        MaterialTheme(
            colorScheme = if (isDark) MidnightEmeraldDarkColors else MidnightEmeraldLightColors,
            typography = Typography,
            shapes = KhataShapes,
            content = content
        )
    }
}
