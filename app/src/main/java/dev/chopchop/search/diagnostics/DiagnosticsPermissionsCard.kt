package dev.chopchop.search.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.theme.DiagnosticsHealthy
import dev.chopchop.search.theme.LocalIsDarkTheme
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.SignalRedTextDark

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
    val isDark = LocalIsDarkTheme.current
    val missingOverlayColor = if (isDark) SignalRedTextDark else SignalRed

    StatusCard(
        tag = "permissions_card",
        title = stringResource(R.string.diagnostics_card_permissions),
        spacing = 0.dp,
        modifier = modifier,
    ) {
        PermissionStatusRow(
            label = stringResource(R.string.diagnostics_perm_overlay),
            statusText =
                if (canDrawOverlays) {
                    stringResource(R.string.onboarding_status_granted)
                } else {
                    stringResource(R.string.diagnostics_status_missing_required)
                },
            isGranted = canDrawOverlays,
            isRequired = true,
            dotColor = if (canDrawOverlays) DiagnosticsHealthy else SignalRed,
            statusTextColor = if (canDrawOverlays) MaterialTheme.colorScheme.onSurfaceVariant else missingOverlayColor,
            onFix = onFixOverlayPermission,
        )
        RowDivider()
        PermissionStatusRow(
            label = stringResource(R.string.diagnostics_perm_battery),
            statusText =
                if (isBatteryOptimizedBypassed) {
                    stringResource(R.string.diagnostics_status_unrestricted)
                } else {
                    stringResource(R.string.diagnostics_status_restricted)
                },
            isGranted = isBatteryOptimizedBypassed,
            isRequired = false,
            dotColor = if (isBatteryOptimizedBypassed) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            statusTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixBatteryExemption,
        )
        RowDivider()
        PermissionStatusRow(
            label = stringResource(R.string.diagnostics_perm_notifications),
            statusText =
                if (hasNotificationPermission) {
                    stringResource(R.string.onboarding_status_granted)
                } else {
                    stringResource(R.string.diagnostics_status_missing)
                },
            isGranted = hasNotificationPermission,
            isRequired = false,
            dotColor = if (hasNotificationPermission) DiagnosticsHealthy else MaterialTheme.colorScheme.outline,
            statusTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            onFix = onFixNotificationPermission,
        )
        RowDivider()
        PermissionStatusRow(
            label = stringResource(R.string.diagnostics_perm_usage_access),
            statusText =
                if (hasUsageAccessPermission) {
                    stringResource(R.string.onboarding_status_granted)
                } else {
                    stringResource(R.string.diagnostics_status_missing)
                },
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
                    modifier = Modifier.minimumInteractiveComponentSize().defaultMinSize(minWidth = 56.dp, minHeight = 36.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_fix_action),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onFix,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.minimumInteractiveComponentSize().defaultMinSize(minWidth = 56.dp, minHeight = 36.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_fix_action),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
