package dev.chopchop.search.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.DiagnosticsHealthy
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.SignalRedTextDark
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ServiceStatusCard(
                isServiceRunning = isServiceRunning,
                serviceStartTimeMs = serviceStartTimeMs,
                isInteractive = isInteractive,
                isKeyguardLocked = isKeyguardLocked,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            SensorStatusCard(
                isSensorListening = isSensorListening,
                hasAccelerometer = hasAccelerometer,
                hasGyroscope = hasGyroscope,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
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
    isInteractive: Boolean = true,
    isKeyguardLocked: Boolean = false,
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

    StatusCard(tag = "service_status_card", title = "Service", modifier = modifier) {
        StatusBadgeRow(
            dotColor = if (isServiceRunning) DiagnosticsHealthy else SignalRed,
            label = if (isServiceRunning) "Active" else "Stopped",
        )
        CardTelemetryText("Uptime: ${formatUptime(uptimeMillis)}")
        Text(
            text = "Screen ${if (isInteractive) "On" else "Off"} · ${if (isKeyguardLocked) "Locked" else "Unlocked"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
internal fun SensorStatusCard(
    isSensorListening: Boolean,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
    modifier: Modifier = Modifier,
) {
    StatusCard(tag = "sensor_status_card", title = "Sensors", modifier = modifier) {
        StatusBadgeRow(
            dotColor = if (isSensorListening) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            label = if (isSensorListening) "Listening" else "Idle",
        )
        CardTelemetryText("Accel: ${if (hasAccelerometer) "OK" else "N/A"}")
        CardTelemetryText("Gyro: ${if (hasGyroscope) "OK" else "N/A"}")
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
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val missingOverlayColor = if (isDark) SignalRedTextDark else SignalRed

    StatusCard(
        tag = "permissions_card",
        title = "Permissions & Background Launch",
        spacing = 0.dp,
        modifier = modifier,
    ) {
        PermissionStatusRow(
            label = "Overlay",
            statusText = if (canDrawOverlays) "Granted" else "Missing (Required)",
            isGranted = canDrawOverlays,
            isRequired = true,
            dotColor = if (canDrawOverlays) DiagnosticsHealthy else SignalRed,
            statusTextColor = if (canDrawOverlays) MaterialTheme.colorScheme.onSurfaceVariant else missingOverlayColor,
            onFix = onFixOverlayPermission,
        )
        RowDivider()
        PermissionStatusRow(
            label = "Battery",
            statusText = if (isBatteryOptimizedBypassed) "Unrestricted" else "Restricted",
            isGranted = isBatteryOptimizedBypassed,
            isRequired = false,
            dotColor = if (isBatteryOptimizedBypassed) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            statusTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixBatteryExemption,
        )
        RowDivider()
        PermissionStatusRow(
            label = "Notifications",
            statusText = if (hasNotificationPermission) "Granted" else "Missing",
            isGranted = hasNotificationPermission,
            isRequired = false,
            dotColor = if (hasNotificationPermission) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            statusTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixNotificationPermission,
        )
        RowDivider()
        PermissionStatusRow(
            label = "Usage Access",
            statusText = if (hasUsageAccessPermission) "Granted" else "Missing",
            isGranted = hasUsageAccessPermission,
            isRequired = false,
            dotColor = if (hasUsageAccessPermission) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            statusTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixUsageAccessPermission,
        )
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        thickness = 0.5.dp,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

@Composable
private fun PermissionStatusRow(
    label: String,
    statusText: String,
    isGranted: Boolean,
    isRequired: Boolean,
    dotColor: Color,
    statusTextColor: Color,
    onFix: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusTextColor,
                    maxLines = 1,
                )
            }
        }
        if (!isGranted) {
            if (isRequired) {
                Button(
                    onClick = onFix,
                    shape = RoundedCornerShape(50),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = SignalRed,
                            contentColor = Color.White,
                        ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 36.dp),
                ) {
                    Text(
                        text = "Fix",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onFix,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 56.dp, minHeight = 36.dp),
                ) {
                    Text(
                        text = "Fix",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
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
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = if (spacing == 0.dp) 10.dp else 2.dp),
            )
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
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun CardTelemetryText(text: String) {
    Text(
        text = text,
        style =
            MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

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
