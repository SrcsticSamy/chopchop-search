package dev.chopchop.search.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

internal inline fun chopChopVector(
    name: String,
    autoMirror: Boolean = false,
    block: PathBuilder.() -> Unit,
): ImageVector =
    ImageVector
        .Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
            autoMirror = autoMirror,
        ).addPath(
            pathData = PathBuilder().apply(block).nodes,
            fill = SolidColor(Color.Black),
        ).build()

/**
 * Compact, dependency-free 24x24 vector icons replacing `material-icons-extended`.
 */
internal object ChopChopIcons {
    val VolumeUp: ImageVector by lazy {
        chopChopVector(name = "VolumeUp", autoMirror = true) {
            moveTo(3.0f, 9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(4.0f)
            lineToRelative(5.0f, 5.0f)
            lineTo(12.0f, 4.0f)
            lineTo(7.0f, 9.0f)
            lineTo(3.0f, 9.0f)
            close()
            moveTo(16.5f, 12.0f)
            curveToRelative(0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(8.05f)
            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
            close()
            moveTo(14.0f, 3.23f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
            reflectiveCurveToRelative(-2.11f, 5.85f, -5.0f, 6.71f)
            verticalLineToRelative(2.06f)
            curveToRelative(4.01f, -0.91f, 7.0f, -4.49f, 7.0f, -8.77f)
            reflectiveCurveToRelative(-2.99f, -7.86f, -7.0f, -8.77f)
            close()
        }
    }

    val KeyboardReturn: ImageVector by lazy {
        chopChopVector(name = "KeyboardReturn", autoMirror = true) {
            moveTo(19.0f, 8.0f)
            verticalLineToRelative(3.0f)
            horizontalLineTo(5.83f)
            lineToRelative(2.88f, -2.88f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            lineTo(2.71f, 11.3f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            lineTo(7.3f, 17.3f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            lineTo(5.83f, 13.0f)
            horizontalLineTo(20.0f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1.0f)
            verticalLineTo(8.0f)
            curveToRelative(0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1f)
            close()
        }
    }

    val OpenInNew: ImageVector by lazy {
        chopChopVector(name = "OpenInNew", autoMirror = true) {
            moveTo(19.0f, 19.0f)
            horizontalLineTo(5.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(7.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(5.0f)
            curveToRelative(-1.11f, 0f, -2.0f, 0.9f, -2.0f, 2f)
            verticalLineToRelative(14.0f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
            verticalLineToRelative(-7.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(7.0f)
            close()
            moveTo(14.0f, 3.0f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(3.59f)
            lineToRelative(-9.83f, 9.83f)
            lineToRelative(1.41f, 1.41f)
            lineTo(19.0f, 6.41f)
            verticalLineTo(10.0f)
            horizontalLineToRelative(2f)
            verticalLineTo(3.0f)
            horizontalLineToRelative(-7.0f)
            close()
        }
    }

    val ExpandLess: ImageVector by lazy {
        chopChopVector(name = "ExpandLess") {
            moveTo(12.0f, 8.0f)
            lineToRelative(-6.0f, 6.0f)
            lineToRelative(1.41f, 1.41f)
            lineTo(12.0f, 10.83f)
            lineToRelative(4.59f, 4.58f)
            lineTo(18.0f, 14.0f)
            close()
        }
    }

    val ExpandMore: ImageVector by lazy {
        chopChopVector(name = "ExpandMore") {
            moveTo(16.59f, 8.59f)
            lineTo(12.0f, 13.17f)
            lineTo(7.41f, 8.59f)
            lineTo(6.0f, 10.0f)
            lineToRelative(6.0f, 6.0f)
            lineToRelative(6.0f, -6.0f)
            close()
        }
    }

    val Apps: ImageVector by lazy {
        chopChopVector(name = "Apps") {
            moveTo(4.0f, 8.0f)
            horizontalLineToRelative(4.0f)
            lineTo(8.0f, 4.0f)
            lineTo(4.0f, 4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(10.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(4.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            lineTo(4.0f, 16.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(4.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            lineTo(4.0f, 10.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(10.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 4.0f)
            verticalLineToRelative(4.0f)
            horizontalLineToRelative(4.0f)
            lineTo(20.0f, 4.0f)
            horizontalLineToRelative(-4.0f)
            close()
            moveTo(10.0f, 8.0f)
            horizontalLineToRelative(4.0f)
            lineTo(14.0f, 4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
        }
    }

    val Accessibility: ImageVector by lazy {
        chopChopVector(name = "Accessibility") {
            moveTo(12.0f, 2f)
            curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            reflectiveCurveToRelative(-0.9f, 2f, -2.0f, 2f)
            reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
            reflectiveCurveToRelative(0.9f, -2.0f, 2f, -2.0f)
            close()
            moveTo(21.0f, 9.0f)
            horizontalLineToRelative(-6.0f)
            verticalLineToRelative(13.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-6.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(6.0f)
            lineTo(9.0f, 22.0f)
            lineTo(9.0f, 9.0f)
            lineTo(3.0f, 9.0f)
            lineTo(3.0f, 7.0f)
            horizontalLineToRelative(18.0f)
            verticalLineToRelative(2f)
            close()
        }
    }

    val AirplanemodeActive: ImageVector by lazy {
        chopChopVector(name = "AirplanemodeActive") {
            moveTo(22.0f, 16.0f)
            verticalLineToRelative(-2.0f)
            lineToRelative(-8.5f, -5.0f)
            verticalLineTo(3.5f)
            curveTo(13.5f, 2.67f, 12.83f, 2f, 12.0f, 2f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineTo(9.0f)
            lineTo(2f, 14.0f)
            verticalLineToRelative(2f)
            lineToRelative(8.5f, -2.5f)
            verticalLineTo(19.0f)
            lineTo(8.0f, 20.5f)
            lineTo(8.0f, 22.0f)
            lineToRelative(4.0f, -1.0f)
            lineToRelative(4.0f, 1f)
            lineToRelative(0f, -1.5f)
            lineTo(13.5f, 19.0f)
            verticalLineToRelative(-5.5f)
            lineTo(22.0f, 16.0f)
            close()
        }
    }

    val BatteryChargingFull: ImageVector by lazy {
        chopChopVector(name = "BatteryChargingFull") {
            moveTo(15.67f, 4.0f)
            horizontalLineTo(14.0f)
            verticalLineTo(2f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(2f)
            horizontalLineTo(8.33f)
            curveTo(7.6f, 4.0f, 7.0f, 4.6f, 7.0f, 5.33f)
            verticalLineToRelative(15.33f)
            curveTo(7.0f, 21.4f, 7.6f, 22.0f, 8.33f, 22.0f)
            horizontalLineToRelative(7.33f)
            curveToRelative(0.74f, 0f, 1.34f, -0.6f, 1.34f, -1.33f)
            verticalLineTo(5.33f)
            curveTo(17.0f, 4.6f, 16.4f, 4.0f, 15.67f, 4.0f)
            close()
            moveTo(11.0f, 20.0f)
            verticalLineToRelative(-5.5f)
            horizontalLineTo(9.0f)
            lineTo(13.0f, 7.0f)
            verticalLineToRelative(5.5f)
            horizontalLineToRelative(2f)
            lineTo(11.0f, 20.0f)
            close()
        }
    }

    val Bluetooth: ImageVector by lazy {
        chopChopVector(name = "Bluetooth") {
            moveTo(17.71f, 7.71f)
            lineTo(12.0f, 2f)
            horizontalLineToRelative(-1.0f)
            verticalLineToRelative(7.59f)
            lineTo(6.41f, 5.0f)
            lineTo(5.0f, 6.41f)
            lineTo(10.59f, 12.0f)
            lineTo(5.0f, 17.59f)
            lineTo(6.41f, 19.0f)
            lineTo(11.0f, 14.41f)
            lineTo(11.0f, 22.0f)
            horizontalLineToRelative(1f)
            lineToRelative(5.71f, -5.71f)
            lineToRelative(-4.3f, -4.29f)
            lineToRelative(4.3f, -4.29f)
            close()
            moveTo(13.0f, 5.83f)
            lineToRelative(1.88f, 1.88f)
            lineTo(13.0f, 9.59f)
            lineTo(13.0f, 5.83f)
            close()
            moveTo(14.88f, 16.29f)
            lineTo(13.0f, 18.17f)
            verticalLineToRelative(-3.76f)
            lineToRelative(1.88f, 1.88f)
            close()
        }
    }
}
