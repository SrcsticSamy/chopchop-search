package dev.chopchop.search.diagnostics

import android.app.KeyguardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.appContainer
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.onboarding.AndroidDeviceReadinessReader
import dev.chopchop.search.theme.NothingRed
import dev.chopchop.search.theme.StatusAttention
import dev.chopchop.search.theme.StatusHealthy
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsSheet(
    onDismiss: () -> Unit,
    onShareLog: () -> Unit,
    onClearLog: () -> Unit,
    onTestBackgroundLaunch: () -> Unit,
    onFixOverlayPermission: () -> Unit = {},
    onFixNotificationPermission: () -> Unit = {},
    onFixBatteryExemption: () -> Unit = {},
    onFixUsageAccessPermission: () -> Unit = {},
    motionSession: MotionSession = LocalContext.current.appContainer().motionSession,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val entries by DiagnosticsLogger.entries.collectAsState()
    val motionState by motionSession.state.collectAsState()
    val isServiceRunning = motionState.isServiceRunning
    val isSensorListening = motionState.sensorListenersActive

    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val keyguardManager = remember(context) { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
    val sensorManager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val readinessReader = remember(context) { AndroidDeviceReadinessReader(context) }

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
    var permissionStatus by remember { mutableStateOf(readinessReader.readPermissionStatus()) }

    LaunchedEffect(isServiceRunning) {
        while (isActive) {
            isInteractive = powerManager?.isInteractive == true
            isKeyguardLocked = keyguardManager?.isKeyguardLocked == true
            permissionStatus = readinessReader.readPermissionStatus()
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
                        canDrawOverlays = permissionStatus.hasOverlayPermission,
                        isBatteryOptimizedBypassed = permissionStatus.isIgnoringBatteryOptimizations,
                        hasNotificationPermission = permissionStatus.hasNotificationPermission,
                        hasUsageAccessPermission = permissionStatus.hasUsageAccessPermission,
                        onFixOverlayPermission = onFixOverlayPermission,
                        onFixNotificationPermission = onFixNotificationPermission,
                        onFixBatteryExemption = onFixBatteryExemption,
                        onFixUsageAccessPermission = onFixUsageAccessPermission,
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
                        .background(if (isServiceRunning) StatusHealthy else StatusAttention),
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
