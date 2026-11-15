package dev.chopchop.search.theme

import androidx.compose.ui.graphics.Color

// ============================================================================
// Nothing OS 5.0 Core Design System Tokens
// Aesthetic: Bento Architecture × Dot-Matrix Minimalist
// Accent: Nothing Signal Red (#D71921)
// ============================================================================

val NothingRed = Color(0xFFD71921)
val NothingRedDark = Color(0xFFFF4D55) // WCAG AA text/accent contrast >= 4.5:1 on dark surfaces (6.44:1 on #000000)

// Semantic Health & Status Tokens (P4-2: preserve NothingRed strictly for user toggles/selections)
val StatusHealthy = Color(0xFF10B981) // Emerald Green (Service active, gesture confirmed, healthy)
val StatusWarning = Color(0xFFF59E0B) // Amber (Standby, permission missing, battery optimization)
val StatusAttention = Color(0xFFEF4444) // Bright Crimson (Error, sensor unavailable, critical)

// Dark Scheme Tokens (OLED Black & Bento Graphite)
val DarkBackground = Color(0xFF000000)
val DarkSurface = Color(0xFF16171A)
val DarkSurfaceVariant = Color(0xFF222328)
val DarkBorder = Color(0xFF26282E)
val DarkTextPrimary = Color(0xFFF5F5F7)
val DarkTextSecondary = Color(0xFF8A8D93)

// Light Scheme Tokens (Warm White & Soft Stone)
val LightBackground = Color(0xFFF2F2F4)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE6E7EB)
val LightBorder = Color(0xFFD8D9DE)
val LightTextPrimary = Color(0xFF111214)
val LightTextSecondary = Color(0xFF686B70)

// Material 3 Theme Color Mappings — Light Scheme
val PrimaryLight = NothingRed
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFFDE8E9)
val OnPrimaryContainerLight = Color(0xFF5C0A0E)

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
val SurfaceContainerHighLight = Color(0xFFFAFAFB)
val SurfaceVariantLight = LightSurfaceVariant
val OnSurfaceVariantLight = LightTextSecondary
val OutlineLight = LightBorder
val OutlineVariantLight = Color(0xFFE2E3E8)

// Material 3 Theme Color Mappings — Dark Scheme
val PrimaryDark = NothingRedDark
val OnPrimaryDark = Color(0xFF000000)
val PrimaryContainerDark = Color(0xFF38080A)
val OnPrimaryContainerDark = Color(0xFFFFB3B6)

val SecondaryDark = DarkTextPrimary
val OnSecondaryDark = Color(0xFF000000)
val SecondaryContainerDark = DarkSurfaceVariant
val OnSecondaryContainerDark = DarkTextPrimary

val TertiaryDark = Color(0xFFC4C6CC)
val OnTertiaryDark = Color(0xFF16171A)
val TertiaryContainerDark = Color(0xFF272930)
val OnTertiaryContainerDark = Color(0xFFE4E5EB)

val BackgroundDark = DarkBackground
val OnBackgroundDark = DarkTextPrimary
val SurfaceDark = DarkSurface
val OnSurfaceDark = DarkTextPrimary
val SurfaceContainerHighDark = Color(0xFF18191E)
val SurfaceVariantDark = DarkSurfaceVariant
val OnSurfaceVariantDark = DarkTextSecondary
val OutlineDark = DarkBorder
val OutlineVariantDark = Color(0xFF1A1B20)
