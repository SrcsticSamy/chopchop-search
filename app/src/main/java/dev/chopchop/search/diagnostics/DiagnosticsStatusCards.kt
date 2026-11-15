package dev.chopchop.search.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.DiagnosticsHealthy
import dev.chopchop.search.theme.SignalRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

@Composable
internal fun LiveStatusCards(
    isServiceRunning: Boolean,
    isSensorListening: Boolean,
    serviceStartTimeMs: Long,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
    isInteractive: Boolean,
    isKeyguardLocked: Boolean,
    canDrawOverlays: Boolean,
    isBatteryOptimizedBypassed: Boolean,
    hasNotificationPermission: Boolean = true,
    hasUsageAccessPermission: Boolean = false,
    onFixOverlayPermission: () -> Unit = {},
    onFixNotificationPermission: () -> Unit = {},
    onFixBatteryExemption: () -> Unit = {},
    onFixUsageAccessPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("live_status_cards"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ServiceStatusCard(
                isServiceRunning = isServiceRunning,
                serviceStartTimeMs = serviceStartTimeMs,
                isSensorListening = isSensorListening,
                modifier = Modifier.weight(1f),
            )
            SensorStatusCard(
                isSensorListening = isSensorListening,
                hasAccelerometer = hasAccelerometer,
                hasGyroscope = hasGyroscope,
                modifier = Modifier.weight(1f),
            )
        }
        ScreenLockCard(
            isInteractive = isInteractive,
            isKeyguardLocked = isKeyguardLocked,
            modifier = Modifier.fillMaxWidth(),
        )
        PermissionsCard(
            canDrawOverlays = canDrawOverlays,
            isBatteryOptimizedBypassed = isBatteryOptimizedBypassed,
            hasNotificationPermission = hasNotificationPermission,
            hasUsageAccessPermission = hasUsageAccessPermission,
            onFixOverlayPermission = onFixOverlayPermission,
            onFixNotificationPermission = onFixNotificationPermission,
            onFixBatteryExemption = onFixBatteryExemption,
            onFixUsageAccessPermission = onFixUsageAccessPermission,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ServiceStatusCard(
    isServiceRunning: Boolean,
    serviceStartTimeMs: Long,
    isSensorListening: Boolean = false,
    modifier: Modifier = Modifier,
) {
    fun currentUptime(): Long = if (isServiceRunning && serviceStartTimeMs > 0L) System.currentTimeMillis() - serviceStartTimeMs else 0L

    var uptimeMillis by remember { mutableLongStateOf(currentUptime()) }

    LaunchedEffect(isServiceRunning, serviceStartTimeMs) {
        while (isActive) {
            uptimeMillis = currentUptime()
            delay(1000L)
        }
    }

    StatusCard(tag = "service_status_card", title = "SERVICE", modifier = modifier) {
        StatusBadgeRow(
            dotColor = if (isServiceRunning) DiagnosticsHealthy else SignalRed,
            label = if (isServiceRunning) "Active" else "Stopped",
        )
        CardMetaText("Uptime: ${formatUptime(uptimeMillis)}")
        CardMetaText("Sensor: ${if (isSensorListening) "Listening" else "Idle"}")
    }
}

@Composable
internal fun SensorStatusCard(
    isSensorListening: Boolean,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
    modifier: Modifier = Modifier,
) {
    StatusCard(tag = "sensor_status_card", title = "SENSORS", modifier = modifier) {
        StatusBadgeRow(
            dotColor = if (isSensorListening) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            label = if (isSensorListening) "Listening" else "Idle",
        )
        CardMetaText("Accel: ${if (hasAccelerometer) "OK" else "N/A"}")
        CardMetaText("Gyro: ${if (hasGyroscope) "OK" else "N/A"}")
    }
}

@Composable
internal fun ScreenLockCard(
    isInteractive: Boolean,
    isKeyguardLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    StatusCard(tag = "screen_lock_card", title = "SCREEN & LOCK", modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Screen: ${if (isInteractive) "On" else "Off"}",
                style = cardTitleStyle(FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            CardMetaText("Lock: ${if (isKeyguardLocked) "Locked" else "Unlocked"}")
        }
    }
}

@Composable
internal fun PermissionsCard(
    canDrawOverlays: Boolean,
    isBatteryOptimizedBypassed: Boolean,
    hasNotificationPermission: Boolean = true,
    hasUsageAccessPermission: Boolean = false,
    onFixOverlayPermission: () -> Unit = {},
    onFixNotificationPermission: () -> Unit = {},
    onFixBatteryExemption: () -> Unit = {},
    onFixUsageAccessPermission: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    StatusCard(
        tag = "permissions_card",
        title = "PERMISSIONS & BACKGROUND LAUNCH",
        spacing = 10.dp,
        modifier = modifier,
    ) {
        PermissionStatusRow(
            label = "Overlay",
            statusText = if (canDrawOverlays) "Granted" else "Missing",
            isGranted = canDrawOverlays,
            statusColor = if (canDrawOverlays) DiagnosticsHealthy else SignalRed,
            onFix = onFixOverlayPermission,
        )
        PermissionStatusRow(
            label = "Battery",
            statusText = if (isBatteryOptimizedBypassed) "Unrestricted" else "Restricted",
            isGranted = isBatteryOptimizedBypassed,
            statusColor = if (isBatteryOptimizedBypassed) DiagnosticsHealthy else MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixBatteryExemption,
        )
        PermissionStatusRow(
            label = "Notifications",
            statusText = if (hasNotificationPermission) "Granted" else "Missing",
            isGranted = hasNotificationPermission,
            statusColor = if (hasNotificationPermission) DiagnosticsHealthy else MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixNotificationPermission,
        )
        PermissionStatusRow(
            label = "Usage Access",
            statusText = if (hasUsageAccessPermission) "Granted" else "Missing",
            isGranted = hasUsageAccessPermission,
            statusColor = if (hasUsageAccessPermission) DiagnosticsHealthy else MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixUsageAccessPermission,
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    statusText: String,
    isGranted: Boolean,
    statusColor: Color,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColor))
            Column {
                Text(
                    text = label,
                    style = cardTitleStyle(FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = statusText,
                    style = cardMetaStyle(),
                    color = if (isGranted) MaterialTheme.colorScheme.onSurfaceVariant else statusColor,
                    maxLines = 1,
                )
            }
        }
        if (!isGranted) {
            OutlinedButton(
                onClick = onFix,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 36.dp),
            ) {
                Text(
                    text = "Fix",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        ),
                    color = SignalRed,
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    tag: String,
    title: String,
    modifier: Modifier = Modifier,
    spacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.testTag(tag),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            CardHeader(title)
            content()
        }
    }
}

@Composable
private fun StatusBadgeRow(
    dotColor: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            style = cardTitleStyle(FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CardMetaText(text: String) {
    Text(
        text = text,
        style = cardMetaStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
private fun CardHeader(text: String) {
    Text(
        text = text,
        style =
            MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.5.sp,
            ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun cardTitleStyle(weight: FontWeight) =
    MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = weight,
        fontSize = 12.sp,
    )

@Composable
private fun cardMetaStyle() =
    MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
    )

internal fun formatUptime(uptimeMillis: Long): String {
    if (uptimeMillis <= 0L) return "0s"
    val seconds = (uptimeMillis / 1000) % 60
    val minutes = (uptimeMillis / (1000 * 60)) % 60
    val hours = uptimeMillis / (1000 * 60 * 60)
    return when {
        hours > 0 -> String.format(Locale.US, "%dh %dm %ds", hours, minutes, seconds)
        minutes > 0 -> String.format(Locale.US, "%dm %ds", minutes, seconds)
        else -> String.format(Locale.US, "%ds", seconds)
    }
}
