package dev.chopchop.search.theme

import androidx.compose.ui.graphics.vector.ImageVector

private val brightness6Icon: ImageVector by lazy {
    chopChopVector(name = "Brightness6") {
        moveTo(20.0f, 15.31f)
        lineTo(23.31f, 12.0f)
        lineTo(20.0f, 8.69f)
        verticalLineTo(4.0f)
        horizontalLineToRelative(-4.69f)
        lineTo(12.0f, 0.69f)
        lineTo(8.69f, 4.0f)
        horizontalLineTo(4.0f)
        verticalLineToRelative(4.69f)
        lineTo(0.69f, 12.0f)
        lineTo(4.0f, 15.31f)
        verticalLineTo(20.0f)
        horizontalLineToRelative(4.69f)
        lineTo(12.0f, 23.31f)
        lineTo(15.31f, 20.0f)
        horizontalLineTo(20.0f)
        verticalLineToRelative(-4.69f)
        close()
        moveTo(12.0f, 18.0f)
        verticalLineTo(6.0f)
        curveToRelative(3.31f, 0f, 6.0f, 2.69f, 6.0f, 6.0f)
        reflectiveCurveToRelative(-2.69f, 6.0f, -6.0f, 6.0f)
        close()
    }
}

private val codeIcon: ImageVector by lazy {
    chopChopVector(name = "Code") {
        moveTo(9.4f, 16.6f)
        lineTo(4.8f, 12.0f)
        lineToRelative(4.6f, -4.6f)
        lineTo(8.0f, 6.0f)
        lineToRelative(-6.0f, 6.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(1.4f, -1.4f)
        close()
        moveTo(14.6f, 16.6f)
        lineToRelative(4.6f, -4.6f)
        lineToRelative(-4.6f, -4.6f)
        lineTo(16.0f, 6.0f)
        lineToRelative(6.0f, 6.0f)
        lineToRelative(-6.0f, 6.0f)
        lineToRelative(-1.4f, -1.4f)
        close()
    }
}

private val darkModeIcon: ImageVector by lazy {
    chopChopVector(name = "DarkMode") {
        moveTo(12.0f, 3.0f)
        curveToRelative(-4.97f, 0f, -9.0f, 4.03f, -9.0f, 9.0f)
        reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
        reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
        curveToRelative(0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
        curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f)
        curveToRelative(-2.98f, 0f, -5.4f, -2.42f, -5.4f, -5.4f)
        curveToRelative(0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f)
        curveTo(12.92f, 3.04f, 12.46f, 3.0f, 12.0f, 3.0f)
        lineTo(12.0f, 3.0f)
        close()
    }
}

private val nfcIcon: ImageVector by lazy {
    chopChopVector(name = "Nfc") {
        moveTo(20.0f, 2f)
        lineTo(4.0f, 2f)
        curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
        verticalLineToRelative(16.0f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        horizontalLineToRelative(16.0f)
        curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2.0f)
        lineTo(22.0f, 4.0f)
        curveToRelative(0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
        close()
        moveTo(20.0f, 20.0f)
        lineTo(4.0f, 20.0f)
        lineTo(4.0f, 4.0f)
        horizontalLineToRelative(16.0f)
        verticalLineToRelative(16.0f)
        close()
        moveTo(18.0f, 6.0f)
        horizontalLineToRelative(-5.0f)
        curveToRelative(-1.1f, 0f, -2.0f, 0.9f, -2.0f, 2f)
        verticalLineToRelative(2.28f)
        curveToRelative(-0.6f, 0.35f, -1.0f, 0.98f, -1.0f, 1.72f)
        curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
        reflectiveCurveToRelative(2f, -0.9f, 2f, -2.0f)
        curveToRelative(0f, -0.74f, -0.4f, -1.38f, -1.0f, -1.72f)
        lineTo(13.0f, 8.0f)
        horizontalLineToRelative(3.0f)
        verticalLineToRelative(8.0f)
        lineTo(8.0f, 16.0f)
        lineTo(8.0f, 8.0f)
        horizontalLineToRelative(2f)
        lineTo(10.0f, 6.0f)
        lineTo(6.0f, 6.0f)
        verticalLineToRelative(12.0f)
        horizontalLineToRelative(12.0f)
        lineTo(18.0f, 6.0f)
        close()
    }
}

private val paletteIcon: ImageVector by lazy {
    chopChopVector(name = "Palette") {
        moveTo(12.0f, 2f)
        curveTo(6.49f, 2f, 2f, 6.49f, 2f, 12.0f)
        reflectiveCurveToRelative(4.49f, 10.0f, 10.0f, 10.0f)
        curveToRelative(1.38f, 0f, 2.5f, -1.12f, 2.5f, -2.5f)
        curveToRelative(0f, -0.61f, -0.23f, -1.2f, -0.64f, -1.67f)
        curveToRelative(-0.08f, -0.1f, -0.13f, -0.21f, -0.13f, -0.33f)
        curveToRelative(0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
        horizontalLineTo(16.0f)
        curveToRelative(3.31f, 0f, 6.0f, -2.69f, 6.0f, -6.0f)
        curveTo(22.0f, 6.04f, 17.51f, 2f, 12.0f, 2f)
        close()
        moveTo(17.5f, 13.0f)
        curveToRelative(-0.83f, 0f, -1.5f, -0.67f, -1.5f, -1.5f)
        curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
        reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
        curveTo(19.0f, 12.33f, 18.33f, 13.0f, 17.5f, 13.0f)
        close()
        moveTo(14.5f, 9.0f)
        curveTo(13.67f, 9.0f, 13.0f, 8.33f, 13.0f, 7.5f)
        curveTo(13.0f, 6.67f, 13.67f, 6.0f, 14.5f, 6.0f)
        reflectiveCurveTo(16.0f, 6.67f, 16.0f, 7.5f)
        curveTo(16.0f, 8.33f, 15.33f, 9.0f, 14.5f, 9.0f)
        close()
        moveTo(5.0f, 11.5f)
        curveTo(5.0f, 10.67f, 5.67f, 10.0f, 6.5f, 10.0f)
        reflectiveCurveTo(8.0f, 10.67f, 8.0f, 11.5f)
        curveTo(8.0f, 12.33f, 7.33f, 13.0f, 6.5f, 13.0f)
        reflectiveCurveTo(5.0f, 12.33f, 5.0f, 11.5f)
        close()
        moveTo(11.0f, 7.5f)
        curveTo(11.0f, 8.33f, 10.33f, 9.0f, 9.5f, 9.0f)
        reflectiveCurveTo(8.0f, 8.33f, 8.0f, 7.5f)
        curveTo(8.0f, 6.67f, 8.67f, 6.0f, 9.5f, 6.0f)
        reflectiveCurveTo(11.0f, 6.67f, 11.0f, 7.5f)
        close()
    }
}

private val securityIcon: ImageVector by lazy {
    chopChopVector(name = "Security") {
        moveTo(12.0f, 1f)
        lineTo(3.0f, 5.0f)
        verticalLineToRelative(6.0f)
        curveToRelative(0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
        curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
        lineTo(21.0f, 5.0f)
        lineToRelative(-9.0f, -4.0f)
        close()
        moveTo(12.0f, 11.99f)
        horizontalLineToRelative(7.0f)
        curveToRelative(-0.53f, 4.12f, -3.28f, 7.79f, -7.0f, 8.94f)
        lineTo(12.0f, 12.0f)
        lineTo(5.0f, 12.0f)
        lineTo(5.0f, 6.3f)
        lineToRelative(7.0f, -3.11f)
        verticalLineToRelative(8.8f)
        close()
    }
}

private val storageIcon: ImageVector by lazy {
    chopChopVector(name = "Storage") {
        moveTo(2f, 20.0f)
        horizontalLineToRelative(20.0f)
        verticalLineToRelative(-4.0f)
        lineTo(2f, 16.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(4.0f, 17.0f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(2f)
        lineTo(4.0f, 19.0f)
        verticalLineToRelative(-2.0f)
        close()
        moveTo(2f, 4.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(20.0f)
        lineTo(22.0f, 4.0f)
        lineTo(2f, 4.0f)
        close()
        moveTo(6.0f, 7.0f)
        lineTo(4.0f, 7.0f)
        lineTo(4.0f, 5.0f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(2f)
        close()
        moveTo(2f, 14.0f)
        horizontalLineToRelative(20.0f)
        verticalLineToRelative(-4.0f)
        lineTo(2f, 10.0f)
        verticalLineToRelative(4.0f)
        close()
        moveTo(4.0f, 11.0f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(2f)
        lineTo(4.0f, 13.0f)
        verticalLineToRelative(-2.0f)
        close()
    }
}

private val vpnKeyIcon: ImageVector by lazy {
    chopChopVector(name = "VpnKey") {
        moveTo(12.65f, 10.0f)
        curveTo(11.83f, 7.67f, 9.61f, 6.0f, 7.0f, 6.0f)
        curveToRelative(-3.31f, 0f, -6.0f, 2.69f, -6.0f, 6.0f)
        reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
        curveToRelative(2.61f, 0f, 4.83f, -1.67f, 5.65f, -4.0f)
        horizontalLineTo(17.0f)
        verticalLineToRelative(4.0f)
        horizontalLineToRelative(4.0f)
        verticalLineToRelative(-4.0f)
        horizontalLineToRelative(2f)
        verticalLineToRelative(-4.0f)
        horizontalLineTo(12.65f)
        close()
        moveTo(7.0f, 14.0f)
        curveToRelative(-1.1f, 0f, -2.0f, -0.9f, -2.0f, -2.0f)
        reflectiveCurveToRelative(0.9f, -2.0f, 2f, -2.0f)
        reflectiveCurveToRelative(2f, 0.9f, 2f, 2f)
        reflectiveCurveToRelative(-0.9f, 2f, -2.0f, 2f)
        close()
    }
}

private val wifiIcon: ImageVector by lazy {
    chopChopVector(name = "Wifi") {
        moveTo(1f, 9.0f)
        lineToRelative(2f, 2f)
        curveToRelative(4.97f, -4.97f, 13.03f, -4.97f, 18.0f, 0f)
        lineToRelative(2f, -2.0f)
        curveTo(16.93f, 2.93f, 7.08f, 2.93f, 1f, 9.0f)
        close()
        moveTo(9.0f, 17.0f)
        lineToRelative(3.0f, 3.0f)
        lineToRelative(3.0f, -3.0f)
        curveToRelative(-1.65f, -1.66f, -4.34f, -1.66f, -6.0f, 0f)
        close()
        moveTo(5.0f, 13.0f)
        lineToRelative(2f, 2f)
        curveToRelative(2.76f, -2.76f, 7.24f, -2.76f, 10.0f, 0f)
        lineToRelative(2f, -2.0f)
        curveTo(15.14f, 9.14f, 8.87f, 9.14f, 5.0f, 13.0f)
        close()
    }
}

internal val ChopChopIcons.Brightness6: ImageVector
    get() = brightness6Icon

internal val ChopChopIcons.Code: ImageVector
    get() = codeIcon

internal val ChopChopIcons.DarkMode: ImageVector
    get() = darkModeIcon

internal val ChopChopIcons.Nfc: ImageVector
    get() = nfcIcon

internal val ChopChopIcons.Palette: ImageVector
    get() = paletteIcon

internal val ChopChopIcons.Security: ImageVector
    get() = securityIcon

internal val ChopChopIcons.Storage: ImageVector
    get() = storageIcon

internal val ChopChopIcons.VpnKey: ImageVector
    get() = vpnKeyIcon

internal val ChopChopIcons.Wifi: ImageVector
    get() = wifiIcon
