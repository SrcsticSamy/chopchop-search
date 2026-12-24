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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
            text = "Required",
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
                title = "Show search over any app",
                description = "Allows search bar to float immediately above any running app.",
                isGranted = permissionStatus.hasOverlayPermission,
                isRequired = true,
                actionLabel = "Allow Overlay Access",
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
            text = "Optional",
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
                PermissionRow(
                    title = "Keep gesture listening",
                    description = "Keeps sensor active in background while device is unlocked.",
                    isGranted = permissionStatus.hasNotificationPermission,
                    isRequired = false,
                    actionLabel = "Allow",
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
                    title = "Search your contacts",
                    description = "Instant Call & SMS actions. Omitted if skipped.",
                    isGranted = permissionStatus.hasContactsPermission,
                    isRequired = false,
                    actionLabel = "Allow",
                    onAction = { onAction(OnboardingAction.RequestContactsPermission) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                PermissionRow(
                    title = "Search your files",
                    description = "Index documents and downloads. Falls back to media if skipped.",
                    isGranted = permissionStatus.hasAllFilesPermission,
                    isRequired = false,
                    actionLabel = "Allow",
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
                    text = "Prevent background sleep",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Prevents ${oemGuide.brand.displayName} from pausing background gesture detection.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isExempted) {
                StatusPill(
                    isGranted = true,
                    grantedLabel = "Exempted",
                    pendingLabel = "",
                    isRequired = false,
                )
            } else {
                CompactActionPill(
                    label = "Allow",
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
                        "Hide ${oemGuide.brand.displayName} guide"
                    } else {
                        "View ${oemGuide.brand.displayName} guide"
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
                    text = oemGuide.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = oemGuide.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                oemGuide.steps.forEachIndexed { index, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "${index + 1}.",
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 20.dp),
                        )
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                CompactActionPill(
                    label = "Open App Info",
                    onClick = onOpenAppBatterySettings,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
