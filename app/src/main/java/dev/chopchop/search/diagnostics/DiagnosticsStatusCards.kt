package dev.chopchop.search.diagnostics

import android.os.Process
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.NothingRed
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
                modifier = Modifier.weight(1f),
            )
            SensorStatusCard(
                isSensorListening = isSensorListening,
                hasAccelerometer = hasAccelerometer,
                hasGyroscope = hasGyroscope,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ScreenLockCard(
                isInteractive = isInteractive,
                isKeyguardLocked = isKeyguardLocked,
                modifier = Modifier.weight(1f),
            )
            PermissionsCard(
                canDrawOverlays = canDrawOverlays,
                isBatteryOptimizedBypassed = isBatteryOptimizedBypassed,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun ServiceStatusCard(
    isServiceRunning: Boolean,
    serviceStartTimeMs: Long,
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

    Surface(
        modifier = modifier.testTag("service_status_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardHeader("SERVICE")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier.size(7.dp).clip(CircleShape).background(if (isServiceRunning) Color(0xFF00E676) else NothingRed),
                )
                Text(
                    text = if (isServiceRunning) "ACTIVE" else "STOPPED",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "PID: ${Process.myPid()}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Uptime: ${formatUptime(uptimeMillis)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Restart: START_STICKY",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun SensorStatusCard(
    isSensorListening: Boolean,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("sensor_status_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardHeader("SENSORS")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier.size(7.dp).clip(CircleShape).background(
                            if (isSensorListening) Color(0xFF00E676) else MaterialTheme.colorScheme.outline,
                        ),
                )
                Text(
                    text = if (isSensorListening) "LISTENING" else "IDLE",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "Accel: ${if (hasAccelerometer) "OK" else "N/A"}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Gyro: ${if (hasGyroscope) "OK" else "N/A"}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ScreenLockCard(
    isInteractive: Boolean,
    isKeyguardLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("screen_lock_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardHeader("SCREEN & LOCK")
            Text(
                text = "Screen: ${if (isInteractive) "On" else "Off"}",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = "Lock: ${if (isKeyguardLocked) "Locked" else "Unlocked"}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun PermissionsCard(
    canDrawOverlays: Boolean,
    isBatteryOptimizedBypassed: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("permissions_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CardHeader("PERMISSIONS & BAL")
            Text(
                text = "Overlay: ${if (canDrawOverlays) "Granted" else "Missing"}",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                    ),
                color = if (canDrawOverlays) MaterialTheme.colorScheme.onSurface else NothingRed,
                maxLines = 1,
            )
            Text(
                text = "Battery: ${if (isBatteryOptimizedBypassed) "Bypassed" else "Restricted"}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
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
