package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Navy Platinum — Commercial Fintech Design System Palette
// Primary: Deep Navy | Secondary: Platinum / Cool Grey | Accent: Refined Emerald
// ============================================================================

val PureWhite = Color(0xFFFFFFFF)

// Light Theme Tokens (Crisp White & Subtle Cool Platinum)
val LightBackground = Color(0xFFF5F7FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECEFF4)
val LightSurfaceContainerLow = Color(0xFFF8FAFC)
val LightSurfaceContainerHigh = Color(0xFFE4E9F1)
val LightSurfaceContainerHighest = Color(0xFFDCE2EC)
val NavyPrimary = Color(0xFF0F1F3D)
val NavyDeep = Color(0xFF0A162C)
val NavyElevated = Color(0xFF18305B)
val NavyContainerLight = Color(0xFFE4EBF5)
val LightSecondary = Color(0xFF4A5A75)
val LightSecondaryContainer = Color(0xFFE8EDF5)
val EmeraldAccentLight = Color(0xFF0D8A62)
val EmeraldContainerLight = Color(0xFFE3F5EE)
val LightOnTertiaryContainer = Color(0xFF064833)
val LightOnSurface = Color(0xFF0D1526)
val LightOnSurfaceMuted = Color(0xFF5B677A)
val LightBorder = Color(0xFFDFE5EE)
val LightCardSurface = Color(0xFFFFFFFF)
val LightCardBorder = Color(0xFFDFE5EE)
val LightOnErrorContainer = Color(0xFF5D131D)

// Dark Theme Tokens (Deep Charcoal-Navy Surfaces)
val DarkBackground = Color(0xFF0B111C)
val DarkSurface = Color(0xFF131C2B)
val DarkSurfaceVariant = Color(0xFF1B2638)
val DarkSurfaceContainerLowest = Color(0xFF080D16)
val DarkSurfaceContainer = Color(0xFF162032)
val DarkSurfaceContainerHighest = Color(0xFF223047)
val DarkPrimary = Color(0xFF7AA7E8)
val DarkOnPrimary = Color(0xFF081529)
val DarkPrimaryContainer = Color(0xFF1A2D4D)
val DarkOnPrimaryContainer = Color(0xFFDCE9FC)
val DarkSecondary = Color(0xFF9AA8BF)
val DarkOnSecondary = Color(0xFF0E1726)
val DarkSecondaryContainer = Color(0xFF1F2B3F)
val DarkOnSecondaryContainer = Color(0xFFD6DFEE)
val EmeraldAccentDark = Color(0xFF2AC08C)
val DarkOnTertiary = Color(0xFF04261B)
val EmeraldContainerDark = Color(0xFF113028)
val EmeraldOnContainerDark = Color(0xFFC2F3DF)
val DarkOnSurface = Color(0xFFF1F5FA)
val DarkOnSurfaceMuted = Color(0xFF94A3B8)
val DarkBorder = Color(0xFF243247)
val DarkCardSurface = Color(0xFF131C2B)
val DarkCardBorder = Color(0xFF243247)
val DarkOnError = Color(0xFF330A10)
val DarkOnErrorContainer = Color(0xFFFFD6DB)
val DarkHeroStart = Color(0xFF0E1A30)
val DarkHeroEnd = Color(0xFF1A2F54)

// Financial Semantic Colors (Receivable / Payable / Warning)
val ReceivableGreenLight = Color(0xFF0D8A62)
val ReceivableGreenContainerLight = Color(0xFFE3F5EE)
val ReceivableGreenDark = Color(0xFF2AC08C)
val ReceivableGreenContainerDark = Color(0xFF113028)

val PayableRedLight = Color(0xFFC83E4D)
val PayableRedContainerLight = Color(0xFFFBEAEC)
val PayableRedDark = Color(0xFFF06D7A)
val PayableRedContainerDark = Color(0xFF3A1A22)

val WarningAmberLight = Color(0xFFB4761A)
val WarningAmberContainerLight = Color(0xFFFBF3E4)
val WarningAmberDark = Color(0xFFE5A94C)
val WarningAmberContainerDark = Color(0xFF362814)

// High-Contrast Financial Indicators & Gradient Mesh Tokens on Deep Navy Hero Surfaces
val HeroPositiveTint = Color(0xFF5EE0B2)
val HeroNegativeTint = Color(0xFFF7949E)
val HeroPlatinumTint = Color(0xFFC8D6EB)
val HeroOnSurface = Color(0xFFFFFFFF)
val HeroOnSurfaceMuted = Color(0xFFC8D6EB)
val HeroSurfaceOverlayLight = Color(0x1EFFFFFF)
val HeroSurfaceOverlayDark = Color(0x18FFFFFF)
val HeroBorderLight = Color(0x28FFFFFF)
val HeroBorderDark = Color(0xFF2C3E5A)
val HeroMeshGlowPrimaryLight = Color(0x423B82F6)
val HeroMeshGlowAccentLight = Color(0x3010B981)
val HeroMeshGlowPrimaryDark = Color(0x3A60A5FA)
val HeroMeshGlowAccentDark = Color(0x2C2AC08C)
val HeroShadowLight = Color(0x380A162C)
val HeroShadowDark = Color(0x66040810)

// Shimmer Skeleton Surface Tokens
val ShimmerBaseLight = Color(0xFFE7ECF3)
val ShimmerHighlightLight = Color(0xFFF6F8FC)
val ShimmerBaseDark = Color(0xFF192436)
val ShimmerHighlightDark = Color(0xFF273752)

// Accessible Foreground on Filled Semantic Action Buttons (WCAG AA+)
val OnSemanticActionLight = Color(0xFFFFFFFF)
val OnSemanticActionDark = Color(0xFF06151C)

// Scannable QR Code Quiet-Zone Surface
val QrQuietZoneWhite = Color(0xFFFFFFFF)

// Backwards-compatible aliases used by existing components/tests
val EmeraldPrimary = NavyPrimary
val EmeraldDeep = NavyDeep
val GoldAccent = EmeraldAccentLight
val GoldAccentDark = EmeraldAccentDark
val LightGlassSurface = LightCardSurface
val LightGlassBorder = LightCardBorder
val DarkGlassSurface = DarkCardSurface
val DarkGlassBorder = DarkCardBorder
