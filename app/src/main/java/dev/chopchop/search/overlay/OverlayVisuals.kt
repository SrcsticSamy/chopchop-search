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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.rememberAppIcon
import dev.chopchop.search.theme.Brightness6
import dev.chopchop.search.theme.ChopChopIcons
import dev.chopchop.search.theme.Code
import dev.chopchop.search.theme.DarkMode
import dev.chopchop.search.theme.Nfc
import dev.chopchop.search.theme.Palette
import dev.chopchop.search.theme.Security
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.Storage
import dev.chopchop.search.theme.VpnKey
import dev.chopchop.search.theme.Wifi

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
    contentDescription: String? = null,
) {
    val icon = rememberAppIcon(app.packageName, app.className)
    AppIcon(
        icon = icon,
        contentDescription = contentDescription,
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
                    imageVector = ChopChopIcons.Apps,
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
            text = stringResource(R.string.overlay_top_match),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                imageVector = ChopChopIcons.KeyboardReturn,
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
        lower.contains("wi-fi") || lower.contains("wifi") || action.contains("wifi") -> ChopChopIcons.Wifi
        lower.contains("bluetooth") || action.contains("bluetooth") -> ChopChopIcons.Bluetooth
        lower.contains("battery") || action.contains("battery") || action.contains("power") -> ChopChopIcons.BatteryChargingFull
        lower.contains(
            "display",
        ) ||
            lower.contains("screen") ||
            lower.contains("brightness") ||
            action.contains("display") -> ChopChopIcons.Brightness6
        lower.contains(
            "sound",
        ) ||
            lower.contains("volume") ||
            lower.contains("audio") ||
            action.contains("sound") -> ChopChopIcons.VolumeUp
        lower.contains("storage") || action.contains("storage") -> ChopChopIcons.Storage
        lower.contains("nfc") || action.contains("nfc") -> ChopChopIcons.Nfc
        lower.contains("vpn") || action.contains("vpn") -> ChopChopIcons.VpnKey
        lower.contains("security") || lower.contains("lock") || action.contains("security") -> ChopChopIcons.Security
        lower.contains("developer") || action.contains("development") -> ChopChopIcons.Code
        lower.contains("accessibility") || action.contains("accessibility") -> ChopChopIcons.Accessibility
        lower.contains("location") || action.contains("location") -> Icons.Default.LocationOn
        lower.contains("dark") || lower.contains("night") -> ChopChopIcons.DarkMode
        lower.contains("wallpaper") || lower.contains("style") || lower.contains("glyph") -> ChopChopIcons.Palette
        lower.contains("notification") -> Icons.Default.Notifications
        lower.contains("airplane") -> ChopChopIcons.AirplanemodeActive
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
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(emptyTag),
        )
        content?.invoke()
    }
}
