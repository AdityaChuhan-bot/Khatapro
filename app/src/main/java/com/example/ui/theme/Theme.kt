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

/**
 * Standardized spatial, geometry, and touch-target tokens for commercial fintech proportions.
 */
object KhataTokens {
    // Spacing scale
    val SpacingXxs = 2.dp
    val SpacingXs = 4.dp
    val SpacingSm = 8.dp
    val SpacingMd = 12.dp
    val SpacingLg = 16.dp
    val SpacingXl = 20.dp
    val SpacingXxl = 24.dp

    // Shorthand spacing aliases
    val SpaceXs = SpacingXs
    val SpaceSm = SpacingSm
    val SpaceMd = SpacingMd
    val SpaceXl = SpacingXxl

    // Layout geometry
    val ScreenHorizontalPadding = 16.dp
    val ScreenPadding = ScreenHorizontalPadding
    val SectionSpacing = 16.dp
    val ItemSpacing = 10.dp
    val CardPadding = 16.dp
    val CompactCardPadding = 14.dp
    val HeroPadding = 20.dp
    val BottomListSpacer = 88.dp

    // Radii
    val CardRadius = 14.dp
    val HeroRadius = 18.dp
    val SheetTopRadius = 24.dp
    val ControlRadius = 10.dp
    val BadgeRadius = 6.dp
    val IconTileRadius = 10.dp
    val PillRadius = 999.dp

    // Borders & elevation
    val CardBorderWidth = 1.dp
    val DividerThickness = 1.dp
    val HeroElevation = 10.dp

    // Component sizing & accessibility
    val ButtonHeight = 48.dp
    val MinTouchTarget = 48.dp
    val AvatarSm = 36.dp
    val AvatarMd = 42.dp
    val AvatarLg = 52.dp
    val IconSm = 16.dp
    val IconSizeSm = 18.dp
    val IconMd = 20.dp
    val IconLg = 24.dp
}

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
    val heroPositive: Color,
    val heroNegative: Color,
    val heroPlatinum: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val heroSurfaceOverlay: Color,
    val heroBorder: Color,
    val heroMeshGlowPrimary: Color,
    val heroMeshGlowAccent: Color,
    val heroShadow: Color,
    val onAction: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val qrBackground: Color,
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
        glassSurface = LightCardSurface,
        glassBorder = LightCardBorder,
        heroStart = NavyDeep,
        heroEnd = NavyElevated,
        goldAccent = EmeraldAccentLight,
        heroPositive = HeroPositiveTint,
        heroNegative = HeroNegativeTint,
        heroPlatinum = HeroPlatinumTint,
        onHero = HeroOnSurface,
        onHeroMuted = HeroOnSurfaceMuted,
        heroSurfaceOverlay = HeroSurfaceOverlayLight,
        heroBorder = HeroBorderLight,
        heroMeshGlowPrimary = HeroMeshGlowPrimaryLight,
        heroMeshGlowAccent = HeroMeshGlowAccentLight,
        heroShadow = HeroShadowLight,
        onAction = OnSemanticActionLight,
        shimmerBase = ShimmerBaseLight,
        shimmerHighlight = ShimmerHighlightLight,
        qrBackground = QrQuietZoneWhite,
        isDark = false
    )
}

internal val NavyPlatinumLightColors = lightColorScheme(
    primary = NavyPrimary,
    onPrimary = PureWhite,
    primaryContainer = NavyContainerLight,
    onPrimaryContainer = NavyDeep,
    secondary = LightSecondary,
    onSecondary = PureWhite,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSurface,
    tertiary = EmeraldAccentLight,
    onTertiary = PureWhite,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = PayableRedLight,
    onError = PureWhite,
    errorContainer = PayableRedContainerLight,
    onErrorContainer = LightOnErrorContainer
)

internal val NavyPlatinumDarkColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = EmeraldAccentDark,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = EmeraldOnContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = PayableRedDark,
    onError = DarkOnError,
    errorContainer = PayableRedContainerDark,
    onErrorContainer = DarkOnErrorContainer
)

private val KhataShapes = Shapes(
    extraSmall = RoundedCornerShape(KhataTokens.BadgeRadius),
    small = RoundedCornerShape(KhataTokens.ControlRadius),
    medium = RoundedCornerShape(KhataTokens.CardRadius),
    large = RoundedCornerShape(KhataTokens.HeroRadius),
    extraLarge = RoundedCornerShape(KhataTokens.SheetTopRadius)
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
            glassSurface = DarkCardSurface,
            glassBorder = DarkCardBorder,
            heroStart = DarkHeroStart,
            heroEnd = DarkHeroEnd,
            goldAccent = EmeraldAccentDark,
            heroPositive = HeroPositiveTint,
            heroNegative = HeroNegativeTint,
            heroPlatinum = HeroPlatinumTint,
            onHero = HeroOnSurface,
            onHeroMuted = HeroOnSurfaceMuted,
            heroSurfaceOverlay = HeroSurfaceOverlayDark,
            heroBorder = HeroBorderDark,
            heroMeshGlowPrimary = HeroMeshGlowPrimaryDark,
            heroMeshGlowAccent = HeroMeshGlowAccentDark,
            heroShadow = HeroShadowDark,
            onAction = OnSemanticActionDark,
            shimmerBase = ShimmerBaseDark,
            shimmerHighlight = ShimmerHighlightDark,
            qrBackground = QrQuietZoneWhite,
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
            glassSurface = LightCardSurface,
            glassBorder = LightCardBorder,
            heroStart = NavyDeep,
            heroEnd = NavyElevated,
            goldAccent = EmeraldAccentLight,
            heroPositive = HeroPositiveTint,
            heroNegative = HeroNegativeTint,
            heroPlatinum = HeroPlatinumTint,
            onHero = HeroOnSurface,
            onHeroMuted = HeroOnSurfaceMuted,
            heroSurfaceOverlay = HeroSurfaceOverlayLight,
            heroBorder = HeroBorderLight,
            heroMeshGlowPrimary = HeroMeshGlowPrimaryLight,
            heroMeshGlowAccent = HeroMeshGlowAccentLight,
            heroShadow = HeroShadowLight,
            onAction = OnSemanticActionLight,
            shimmerBase = ShimmerBaseLight,
            shimmerHighlight = ShimmerHighlightLight,
            qrBackground = QrQuietZoneWhite,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalKhataColors provides semanticColors,
        LocalKhataStrings provides stringsFor(language)
    ) {
        MaterialTheme(
            colorScheme = if (isDark) NavyPlatinumDarkColors else NavyPlatinumLightColors,
            typography = Typography,
            shapes = KhataShapes,
            content = content
        )
    }
}
