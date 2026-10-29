package dev.chopchop.search.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chopchop.search.data.ThemeMode

private val DarkColorScheme =
    darkColorScheme(
        primary = PrimaryDark,
        onPrimary = OnPrimaryDark,
        primaryContainer = PrimaryContainerDark,
        onPrimaryContainer = OnPrimaryContainerDark,
        secondary = SecondaryDark,
        onSecondary = OnSecondaryDark,
        secondaryContainer = SecondaryContainerDark,
        onSecondaryContainer = OnSecondaryContainerDark,
        tertiary = TertiaryDark,
        onTertiary = OnTertiaryDark,
        tertiaryContainer = TertiaryContainerDark,
        onTertiaryContainer = OnTertiaryContainerDark,
        background = BackgroundDark,
        onBackground = OnBackgroundDark,
        surface = SurfaceDark,
        onSurface = OnSurfaceDark,
        surfaceContainerHigh = SurfaceContainerHighDark,
        surfaceVariant = SurfaceVariantDark,
        onSurfaceVariant = OnSurfaceVariantDark,
        outline = OutlineDark,
        outlineVariant = OutlineVariantDark,
        surfaceTint = Color.Transparent,
    )

private val LightColorScheme =
    lightColorScheme(
        primary = PrimaryLight,
        onPrimary = OnPrimaryLight,
        primaryContainer = PrimaryContainerLight,
        onPrimaryContainer = OnPrimaryContainerLight,
        secondary = SecondaryLight,
        onSecondary = OnSecondaryLight,
        secondaryContainer = SecondaryContainerLight,
        onSecondaryContainer = OnSecondaryContainerLight,
        tertiary = TertiaryLight,
        onTertiary = OnTertiaryLight,
        tertiaryContainer = TertiaryContainerLight,
        onTertiaryContainer = OnTertiaryContainerLight,
        background = BackgroundLight,
        onBackground = OnBackgroundLight,
        surface = SurfaceLight,
        onSurface = OnSurfaceLight,
        surfaceContainerHigh = SurfaceContainerHighLight,
        surfaceVariant = SurfaceVariantLight,
        onSurfaceVariant = OnSurfaceVariantLight,
        outline = OutlineLight,
        outlineVariant = OutlineVariantLight,
        surfaceTint = Color.Transparent,
    )

val IndustrialShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(28.dp),
        extraLarge = RoundedCornerShape(28.dp),
    )

/**
 * Nothing OS 5.0 Dot-Matrix Progress Bar.
 *
 * Renders a grid of circular dots reflecting linear progress with a redline peak indicator.
 */
@Composable
fun NothingDotMatrixBar(
    progress: Float,
    modifier: Modifier = Modifier,
    columns: Int = 24,
    rows: Int = 3,
    activeColor: Color = NothingRed,
    normalActiveColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
) {
    Canvas(modifier = modifier) {
        if (columns <= 0 || rows <= 0) return@Canvas
        val cellWidth = size.width / columns.toFloat()
        val cellHeight = size.height / rows.toFloat()
        val dotRadius = (minOf(cellWidth, cellHeight) * 0.36f).coerceAtLeast(1f)
        val litCount = (progress.coerceIn(0f, 1f) * columns).toInt()
        val peakThreshold = (columns * 0.75f).toInt()

        for (col in 0 until columns) {
            val dotColor =
                when {
                    col >= litCount -> inactiveColor
                    col >= peakThreshold -> activeColor
                    else -> normalActiveColor
                }
            val centerX = (col + 0.5f) * cellWidth
            for (row in 0 until rows) {
                val centerY = (row + 0.5f) * cellHeight
                drawCircle(
                    color = dotColor,
                    radius = dotRadius,
                    center = Offset(centerX, centerY),
                )
            }
        }
    }
}

/**
 * Nothing OS 5.0 Dot-Matrix Glyph.
 *
 * Renders a custom matrix grid (e.g. 5x5 or 7x5) from binary strings ("10101").
 */
@Composable
fun NothingDotGlyph(
    pattern: List<String>,
    modifier: Modifier = Modifier,
    dotColor: Color = NothingRed,
) {
    if (pattern.isEmpty()) return
    val rows = pattern.size
    val cols = pattern.maxOfOrNull { it.length } ?: return
    if (cols == 0) return

    Canvas(modifier = modifier) {
        val cellWidth = size.width / cols.toFloat()
        val cellHeight = size.height / rows.toFloat()
        val dotRadius = (minOf(cellWidth, cellHeight) * 0.38f).coerceAtLeast(1f)

        for (r in 0 until rows) {
            val line = pattern[r]
            val centerY = (r + 0.5f) * cellHeight
            for (c in line.indices) {
                if (line[c] == '1') {
                    val centerX = (c + 0.5f) * cellWidth
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = Offset(centerX, centerY),
                    )
                }
            }
        }
    }
}

/**
 * Nothing OS 5.0 Minimalist Theme (ChopChop Search).
 *
 * Features OLED black / matte graphite surfaces in dark mode, pure white / warm stone surfaces
 * in light mode, and surgical Nothing Signal Red accents.
 *
 * @param themeMode Theme selection mode ([ThemeMode.SYSTEM], [ThemeMode.LIGHT], [ThemeMode.DARK]).
 * @param dynamicColor Kept for Material 3 API compatibility, but intentionally ignored
 *                     to preserve the signature Nothing OS 5.0 monochrome & redline aesthetic
 *                     instead of dynamic wallpaper-derived palettes.
 * @param content Composable hierarchy to be styled.
 */
@Composable
fun ChopChopTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme =
        when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = IndustrialShapes,
        content = content,
    )
}

/**
 * Clean alias for ChopChopTheme conforming to Nothing OS 5.0 naming.
 *
 * @param themeMode Theme selection mode ([ThemeMode.SYSTEM], [ThemeMode.LIGHT], [ThemeMode.DARK]).
 * @param dynamicColor Kept for Material 3 compatibility; intentionally ignored.
 * @param content Composable hierarchy to be styled.
 */
@Composable
fun ChopChopSearchTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    ChopChopTheme(
        themeMode = themeMode,
        dynamicColor = dynamicColor,
        content = content,
    )
}
