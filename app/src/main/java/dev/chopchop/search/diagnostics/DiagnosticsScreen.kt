package dev.chopchop.search.diagnostics

import android.app.KeyguardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.theme.NothingRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    onDismiss: () -> Unit,
    onShareLog: () -> Unit,
    onClearLog: () -> Unit,
    onTestBackgroundLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val entries by DiagnosticsLogger.entries.collectAsState()
    val motionState by MotionSession.default.state.collectAsState()
    val isServiceRunning = motionState.isServiceRunning
    val isSensorListening = motionState.sensorListenersActive

    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val keyguardManager = remember(context) { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
    val sensorManager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }

    val hasAccelerometer =
        remember(sensorManager) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        }
    val hasGyroscope =
        remember(sensorManager) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        }

    var isInteractive by remember { mutableStateOf(powerManager?.isInteractive == true) }
    var isKeyguardLocked by remember { mutableStateOf(keyguardManager?.isKeyguardLocked == true) }
    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isBatteryOptimizedBypassed by remember {
        mutableStateOf(powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true)
    }

    LaunchedEffect(isServiceRunning) {
        while (isActive) {
            isInteractive = powerManager?.isInteractive == true
            isKeyguardLocked = keyguardManager?.isKeyguardLocked == true
            canDrawOverlays = Settings.canDrawOverlays(context)
            isBatteryOptimizedBypassed = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            delay(1000L)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            ) {
                Box(modifier = Modifier.size(width = 36.dp, height = 4.dp))
            }
        },
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
        ) {
            DiagnosticsHeader(
                isServiceRunning = isServiceRunning,
                onDismiss = onDismiss,
                onShareLog = onShareLog,
                onClearLog = onClearLog,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            )

            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    LiveStatusCards(
                        isServiceRunning = isServiceRunning,
                        isSensorListening = isSensorListening,
                        serviceStartTimeMs = motionState.serviceStartTimeMs,
                        hasAccelerometer = hasAccelerometer,
                        hasGyroscope = hasGyroscope,
                        isInteractive = isInteractive,
                        isKeyguardLocked = isKeyguardLocked,
                        canDrawOverlays = canDrawOverlays,
                        isBatteryOptimizedBypassed = isBatteryOptimizedBypassed,
                    )
                }

                item {
                    TestBackgroundLaunchCard(
                        onTestBackgroundLaunch = onTestBackgroundLaunch,
                    )
                }

                item {
                    EventLogHeader(count = entries.size)
                }

                if (entries.isEmpty()) {
                    item {
                        EmptyLogState()
                    }
                } else {
                    items(
                        items = entries,
                        key = { it.id },
                    ) { entry ->
                        LogEntryRow(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsHeader(
    isServiceRunning: Boolean,
    onDismiss: () -> Unit,
    onShareLog: () -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (isServiceRunning) Color(0xFF00E676) else NothingRed),
            )
            Text(
                text = "SYSTEM DIAGNOSTICS",
                style =
                    MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = onClearLog,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = "Clear",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Surface(
                onClick = onShareLog,
                shape = RoundedCornerShape(50),
                color = NothingRed,
            ) {
                Text(
                    text = "Share",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White,
                        ),
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close diagnostics",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LiveStatusCards(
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
        modifier = modifier.fillMaxWidth(),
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
private fun ServiceStatusCard(
    isServiceRunning: Boolean,
    serviceStartTimeMs: Long,
    modifier: Modifier = Modifier,
) {
    fun currentUptime(): Long =
        if (isServiceRunning && serviceStartTimeMs > 0L) {
            System.currentTimeMillis() - serviceStartTimeMs
        } else {
            0L
        }

    var uptimeMillis by remember { mutableLongStateOf(currentUptime()) }

    LaunchedEffect(isServiceRunning, serviceStartTimeMs) {
        while (isActive) {
            uptimeMillis = currentUptime()
            delay(1000L)
        }
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SERVICE",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isServiceRunning) Color(0xFF00E676) else NothingRed),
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
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Uptime: ${formatUptime(uptimeMillis)}",
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Restart: START_STICKY",
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SensorStatusCard(
    isSensorListening: Boolean,
    hasAccelerometer: Boolean,
    hasGyroscope: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SENSORS",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isSensorListening) Color(0xFF00E676) else MaterialTheme.colorScheme.outline),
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
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = "Gyro: ${if (hasGyroscope) "OK" else "N/A"}",
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ScreenLockCard(
    isInteractive: Boolean,
    isKeyguardLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SCREEN & LOCK",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PermissionsCard(
    canDrawOverlays: Boolean,
    isBatteryOptimizedBypassed: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "PERMISSIONS & BAL",
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TestBackgroundLaunchCard(
    onTestBackgroundLaunch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var countdownSeconds by remember { mutableIntStateOf(0) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "TEST BACKGROUND LAUNCH",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (countdownSeconds > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = NothingRed.copy(alpha = 0.15f),
                    ) {
                        Text(
                            text = "${countdownSeconds}s",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = NothingRed,
                                ),
                        )
                    }
                }
            }

            Text(
                text = "Tap, then immediately press Home. Tests if Android or OEM ROM blocks background activity launches.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = {
                    onTestBackgroundLaunch()
                    countdownSeconds = 3
                    scope.launch {
                        while (countdownSeconds > 0) {
                            delay(1000L)
                            countdownSeconds--
                        }
                    }
                },
                enabled = countdownSeconds == 0,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(50),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = NothingRed,
                        contentColor = Color.White,
                        disabledContainerColor = NothingRed.copy(alpha = 0.5f),
                        disabledContentColor = Color.White.copy(alpha = 0.8f),
                    ),
            ) {
                Text(
                    text =
                        if (countdownSeconds > 0) {
                            "Launching in ${countdownSeconds}s... Press Home now"
                        } else {
                            "Test Background Launch (3s)"
                        },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun EventLogHeader(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "EVENT LOG ($count)",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LogEntryRow(
    entry: DiagnosticsEntry,
    modifier: Modifier = Modifier,
) {
    val formattedTime = remember(entry.timestampMs) { formatLogTime(entry.timestampMs) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val (badgeBg, badgeText, badgeLabel) =
                        when (entry.level) {
                            LogLevel.INFO ->
                                Triple(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    "INFO",
                                )
                            LogLevel.WARN ->
                                Triple(
                                    Color(0xFFFF9800).copy(alpha = 0.15f),
                                    Color(0xFFFF9800),
                                    "WARN",
                                )
                            LogLevel.ERROR ->
                                Triple(
                                    NothingRed.copy(alpha = 0.15f),
                                    NothingRed,
                                    "ERR",
                                )
                        }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg,
                    ) {
                        Text(
                            text = badgeLabel,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = badgeText,
                                ),
                        )
                    }

                    Text(
                        text = entry.tag,
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Text(
                    text = formattedTime,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                text = entry.message,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun EmptyLogState(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DotMatrixSearchGlyph()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "NO EVENTS RECORDED",
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Diagnostics events appear here as motion gestures and system states change.",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private val SEARCH_GLYPH_PATTERN =
    arrayOf(
        intArrayOf(0, 1, 1, 1, 0, 0, 0),
        intArrayOf(1, 0, 0, 0, 1, 0, 0),
        intArrayOf(1, 0, 0, 0, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1),
    )

@Composable
private fun DotMatrixSearchGlyph(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveColor: Color = MaterialTheme.colorScheme.surface,
) {
    Canvas(modifier = modifier.size(32.dp)) {
        val rows = 7
        val cols = 7
        val dotRadius = 1.3.dp.toPx()
        val colSpacing = (size.width - 2 * dotRadius) / (cols - 1)
        val rowSpacing = (size.height - 2 * dotRadius) / (rows - 1)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val isActive = SEARCH_GLYPH_PATTERN[r][c] == 1
                val color = if (isActive) activeColor else inactiveColor.copy(alpha = 0.35f)
                drawCircle(
                    color = color,
                    radius = dotRadius,
                    center = Offset(dotRadius + c * colSpacing, dotRadius + r * rowSpacing),
                )
            }
        }
    }
}

private fun formatUptime(uptimeMillis: Long): String {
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

private val logTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US).withZone(ZoneId.systemDefault())

private fun formatLogTime(timestampMs: Long): String = logTimeFormatter.format(Instant.ofEpochMilli(timestampMs))
