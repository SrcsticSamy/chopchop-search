package dev.chopchop.search.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Core Design System Tokens
// Aesthetic: Monochrome Bento Architecture × Dot-Matrix Minimalist
// Accent: Signal Red (#D71921)
// ============================================================================

val SignalRed = Color(0xFFD71921)

// Readable bare red caption/error text directly on #000000/#141518 dark surfaces (>= 4.5:1 WCAG AA).
// Solid red badges/pills/switches/dots always use SignalRed (#D71921) + Color.White.
val SignalRedTextDark = Color(0xFFFF5A5F)

// Hidden Dev Diagnostics Health Token
val DiagnosticsHealthy = Color(0xFF10B981)

// Dark Scheme Tokens (OLED Black & Matte Graphite)
val DarkBackground = Color(0xFF000000)
val DarkSurface = Color(0xFF141518)
val DarkSurfaceVariant = Color(0xFF22242A)
val DarkBorder = Color(0xFF2E3038)
val DarkTextPrimary = Color(0xFFFFFFFF)
val DarkTextSecondary = Color(0xFF94979E)

// Light Scheme Tokens (Architectural Stone & Crisp White)
val LightBackground = Color(0xFFF3F3F5)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8E9ED)
val LightBorder = Color(0xFFCCCFD6)
val LightTextPrimary = Color(0xFF111214)
val LightTextSecondary = Color(0xFF55585E) // >= 4.5:1 contrast even on #E8E9ED

// Material 3 Theme Color Mappings — Light Scheme
val PrimaryLight = LightTextPrimary
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFE8E9ED)
val OnPrimaryContainerLight = LightTextPrimary

val SecondaryLight = LightTextPrimary
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = LightSurfaceVariant
val OnSecondaryContainerLight = LightTextPrimary

val TertiaryLight = Color(0xFF42444A)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFE1E2E7)
val OnTertiaryContainerLight = Color(0xFF181A1D)

val BackgroundLight = LightBackground
val OnBackgroundLight = LightTextPrimary
val SurfaceLight = LightSurface
val OnSurfaceLight = LightTextPrimary
val SurfaceContainerLowLight = LightSurface
val SurfaceContainerLight = Color(0xFFF7F7F9)
val SurfaceContainerHighLight = Color(0xFFEEEEF1)
val SurfaceContainerHighestLight = Color(0xFFE0E2E7)
val SurfaceVariantLight = LightSurfaceVariant
val OnSurfaceVariantLight = LightTextSecondary
val OutlineLight = LightBorder
val OutlineVariantLight = Color(0xFFE0E2E7)
val ErrorLight = SignalRed
val OnErrorLight = Color(0xFFFFFFFF)

// Material 3 Theme Color Mappings — Dark Scheme
val PrimaryDark = Color(0xFFFFFFFF)
val OnPrimaryDark = Color(0xFF000000)
val PrimaryContainerDark = Color(0xFF282A30)
val OnPrimaryContainerDark = Color(0xFFFFFFFF)

val SecondaryDark = DarkTextPrimary
val OnSecondaryDark = Color(0xFF000000)
val SecondaryContainerDark = DarkSurfaceVariant
val OnSecondaryContainerDark = DarkTextPrimary

val TertiaryDark = Color(0xFFC4C6CC)
val OnTertiaryDark = DarkSurface
val TertiaryContainerDark = Color(0xFF272930)
val OnTertiaryContainerDark = Color(0xFFE4E5EB)

val BackgroundDark = DarkBackground
val OnBackgroundDark = DarkTextPrimary
val SurfaceDark = DarkSurface
val OnSurfaceDark = DarkTextPrimary
val SurfaceContainerLowDark = DarkSurface
val SurfaceContainerDark = Color(0xFF1B1D22)
val SurfaceContainerHighDark = Color(0xFF22242A)
val SurfaceContainerHighestDark = Color(0xFF2C2E36)
val SurfaceVariantDark = DarkSurfaceVariant
val OnSurfaceVariantDark = DarkTextSecondary
val OutlineDark = DarkBorder
val OutlineVariantDark = Color(0xFF22242A) // Subtle 1.dp Bento hairline on #141518/#000000
val ErrorDark = SignalRed
val OnErrorDark = Color(0xFFFFFFFF)
