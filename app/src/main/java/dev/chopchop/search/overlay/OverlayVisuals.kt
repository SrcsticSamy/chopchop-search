package dev.chopchop.search.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.rememberAppIcon
import dev.chopchop.search.theme.SignalRed

@Composable
internal fun DotMatrixGlyph(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
) {
    Canvas(modifier = modifier) {
        val dotRadius = 1.5.dp.toPx()
        val stepX = size.width / 4f
        val stepY = size.height / 4f
        for (row in 0..4) {
            for (col in 0..4) {
                val isAccent = (row == col || row + col == 4)
                drawCircle(
                    color = if (isAccent) accentColor else inactiveColor,
                    radius = dotRadius,
                    center = Offset(col * stepX, row * stepY),
                )
            }
        }
    }
}

/**
 * Lazily loads and renders an [AppItem]'s launcher icon from [dev.chopchop.search.search.AppIconCache].
 */
@Composable
internal fun AppIcon(
    app: AppItem,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    val icon = rememberAppIcon(app.packageName, app.className)
    AppIcon(
        icon = icon,
        contentDescription = app.label,
        modifier = modifier,
        shape = shape,
    )
}

/**
 * App Icon renderer for Compose [androidx.compose.ui.graphics.ImageBitmap] with fallback.
 */
@Composable
internal fun AppIcon(
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = contentDescription,
            modifier = modifier.clip(shape),
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
internal fun TopMatchLabel(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(5.dp)
                    .background(color = SignalRed, shape = CircleShape),
        )
        Text(
            text = "Top match",
            style =
                TextStyle(
                    fontSize = 11.sp,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        )
    }
}

@Composable
internal fun HeroEnterBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(36.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.26f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardReturn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

internal fun resolveSettingIcon(setting: SettingItem): ImageVector {
    val lower = setting.title.lowercase()
    val action = setting.intentAction.orEmpty().lowercase()
    return when {
        lower.contains("wi-fi") || lower.contains("wifi") || action.contains("wifi") -> Icons.Default.Wifi
        lower.contains("bluetooth") || action.contains("bluetooth") -> Icons.Default.Bluetooth
        lower.contains("battery") || action.contains("battery") || action.contains("power") -> Icons.Default.BatteryChargingFull
        lower.contains(
            "display",
        ) ||
            lower.contains("screen") ||
            lower.contains("brightness") ||
            action.contains("display") -> Icons.Default.Brightness6
        lower.contains(
            "sound",
        ) ||
            lower.contains("volume") ||
            lower.contains("audio") ||
            action.contains("sound") -> Icons.AutoMirrored.Filled.VolumeUp
        lower.contains("storage") || action.contains("storage") -> Icons.Default.Storage
        lower.contains("nfc") || action.contains("nfc") -> Icons.Default.Nfc
        lower.contains("vpn") || action.contains("vpn") -> Icons.Default.VpnKey
        lower.contains("security") || lower.contains("lock") || action.contains("security") -> Icons.Default.Security
        lower.contains("developer") || action.contains("development") -> Icons.Default.Code
        lower.contains("accessibility") || action.contains("accessibility") -> Icons.Default.Accessibility
        lower.contains("location") || action.contains("location") -> Icons.Default.LocationOn
        lower.contains("dark") || lower.contains("night") -> Icons.Default.DarkMode
        lower.contains("wallpaper") || lower.contains("style") || lower.contains("glyph") -> Icons.Default.Palette
        lower.contains("notification") -> Icons.Default.Notifications
        lower.contains("airplane") -> Icons.Default.AirplanemodeActive
        else -> Icons.Default.Settings
    }
}

@Composable
internal fun EmptyCategoryState(
    message: String,
    modifier: Modifier = Modifier,
    emptyTag: String = "empty_state_text",
    content: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DotMatrixGlyph(
            modifier = Modifier.size(24.dp),
            accentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
        )
        Text(
            text = message,
            style =
                TextStyle(
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                ),
            modifier = Modifier.testTag(emptyTag),
        )
        content?.invoke()
    }
}
