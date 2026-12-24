package dev.chopchop.search.diagnostics

import android.app.KeyguardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.PowerManager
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.R
import dev.chopchop.search.appContainer
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.onboarding.AndroidDeviceReadinessReader
import dev.chopchop.search.theme.DiagnosticsHealthy
import dev.chopchop.search.theme.OutlinedPillButton
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.StatusDot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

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
    val entries by DiagnosticsLogger.entries.collectAsStateWithLifecycle()
    val motionState by motionSession.state.collectAsStateWithLifecycle()
    val isServiceRunning = motionState.isServiceRunning
    val isSensorListening = motionState.sensorListenersActive
    val serviceStartTimeMs = motionState.serviceStartTimeMs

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
    var uptimeMillis by remember {
        mutableLongStateOf(
            if (isServiceRunning && serviceStartTimeMs > 0L) System.currentTimeMillis() - serviceStartTimeMs else 0L,
        )
    }

    LaunchedEffect(isServiceRunning, serviceStartTimeMs) {
        while (isActive) {
            val (interactive, keyguardLocked, permissions) =
                withContext(Dispatchers.Default) {
                    Triple(
                        powerManager?.isInteractive == true,
                        keyguardManager?.isKeyguardLocked == true,
                        readinessReader.readPermissionStatus(),
                    )
                }
            isInteractive = interactive
            isKeyguardLocked = keyguardLocked
            permissionStatus = permissions
            uptimeMillis =
                if (isServiceRunning && serviceStartTimeMs > 0L) {
                    System.currentTimeMillis() - serviceStartTimeMs
                } else {
                    0L
                }
            delay(1000L)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.outline,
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
            ) {
                item(key = "live_status_cards", contentType = "status_cards") {
                    LiveStatusCards(
                        isServiceRunning = isServiceRunning,
                        isSensorListening = isSensorListening,
                        uptimeMillis = uptimeMillis,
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
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                item(key = "test_background_launch_card", contentType = "test_card") {
                    TestBackgroundLaunchCard(
                        onTestBackgroundLaunch = onTestBackgroundLaunch,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                item(key = "event_log_header", contentType = "log_header") {
                    EventLogHeader(
                        count = entries.size,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                if (entries.isEmpty()) {
                    item(key = "empty_log_state", contentType = "empty_log") {
                        EmptyLogState()
                    }
                } else {
                    itemsIndexed(
                        items = entries,
                        key = { _, entry -> entry.id },
                        contentType = { _, _ -> "log_entry" },
                    ) { index, entry ->
                        LogEntryCardRow(
                            entry = entry,
                            isFirst = index == 0,
                            isLast = index == entries.lastIndex,
                        )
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
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusDot(color = if (isServiceRunning) DiagnosticsHealthy else SignalRed)
            Text(
                text = stringResource(R.string.settings_diagnostics_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedPillButton(
                label = stringResource(R.string.diagnostics_clear),
                onClick = onClearLog,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                textStyle = MaterialTheme.typography.labelLarge,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )

            OutlinedPillButton(
                label = stringResource(R.string.diagnostics_share),
                onClick = onShareLog,
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = MaterialTheme.colorScheme.outline,
                contentColor = MaterialTheme.colorScheme.onSurface,
                textStyle = MaterialTheme.typography.labelLarge,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.diagnostics_close_cd),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
