package dev.chopchop.search.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.theme.ChopChopIcons

@Composable
internal fun RequiredPermissionsSection(
    permissionStatus: PermissionStatus,
    onAttemptOverlay: () -> Unit,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.onboarding_section_required),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            PermissionRow(
                title = stringResource(R.string.onboarding_overlay_title),
                description = stringResource(R.string.onboarding_overlay_desc),
                isGranted = permissionStatus.hasOverlayPermission,
                isRequired = true,
                actionLabel = stringResource(R.string.onboarding_overlay_action),
                onAction = {
                    onAttemptOverlay()
                    onAction(OnboardingAction.RequestOverlayPermission)
                },
            )
        }
    }
}

@Composable
internal fun OptionalPermissionsSection(
    permissionStatus: PermissionStatus,
    oemGuide: OemBatteryGuide,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showOemSteps by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.onboarding_section_optional),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                val allowLabel = stringResource(R.string.onboarding_action_allow)
                PermissionRow(
                    title = stringResource(R.string.onboarding_notif_title),
                    description = stringResource(R.string.onboarding_notif_desc),
                    isGranted = permissionStatus.hasNotificationPermission,
                    isRequired = false,
                    actionLabel = allowLabel,
                    onAction = { onAction(OnboardingAction.RequestNotificationPermission) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                BatteryOptimizationRow(
                    isExempted = permissionStatus.isIgnoringBatteryOptimizations,
                    oemGuide = oemGuide,
                    showOemSteps = showOemSteps,
                    onToggleGuide = { showOemSteps = !showOemSteps },
                    onRequestBatteryExemption = { onAction(OnboardingAction.RequestBatteryExemption) },
                    onOpenAppBatterySettings = { onAction(OnboardingAction.OpenAppBatterySettings) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                PermissionRow(
                    title = stringResource(R.string.onboarding_contacts_title),
                    description = stringResource(R.string.onboarding_contacts_desc),
                    isGranted = permissionStatus.hasContactsPermission,
                    isRequired = false,
                    actionLabel = allowLabel,
                    onAction = { onAction(OnboardingAction.RequestContactsPermission) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                PermissionRow(
                    title = stringResource(R.string.onboarding_files_title),
                    description = stringResource(R.string.onboarding_files_desc),
                    isGranted = permissionStatus.hasAllFilesPermission,
                    isRequired = false,
                    actionLabel = allowLabel,
                    onAction = { onAction(OnboardingAction.RequestAllFilesPermission) },
                )
            }
        }
    }
}

@Composable
private fun BatteryOptimizationRow(
    isExempted: Boolean,
    oemGuide: OemBatteryGuide,
    showOemSteps: Boolean,
    onToggleGuide: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenAppBatterySettings: () -> Unit,
) {
    val brandDisplayName = stringResource(oemGuide.brand.displayNameRes)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_battery_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.onboarding_battery_desc, brandDisplayName),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isExempted) {
                StatusPill(
                    isGranted = true,
                    grantedLabel = stringResource(R.string.onboarding_status_exempted),
                    pendingLabel = "",
                    isRequired = false,
                )
            } else {
                CompactActionPill(
                    label = stringResource(R.string.onboarding_action_allow),
                    onClick = onRequestBatteryExemption,
                )
            }
        }

        OutlinedButton(
            onClick = onToggleGuide,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.minimumInteractiveComponentSize().defaultMinSize(minHeight = 34.dp),
        ) {
            Text(
                text =
                    if (showOemSteps) {
                        stringResource(R.string.onboarding_hide_guide, brandDisplayName)
                    } else {
                        stringResource(R.string.onboarding_view_guide, brandDisplayName)
                    },
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (showOemSteps) ChopChopIcons.ExpandLess else ChopChopIcons.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }

        AnimatedVisibility(visible = showOemSteps) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                Text(
                    text = stringResource(oemGuide.titleRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = stringResource(oemGuide.summaryRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                oemGuide.stepResIds.forEachIndexed { index, stepResId ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_step_number, index + 1),
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 20.dp),
                        )
                        Text(
                            text = stringResource(stepResId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                CompactActionPill(
                    label = stringResource(R.string.onboarding_open_app_info),
                    onClick = onOpenAppBatterySettings,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
