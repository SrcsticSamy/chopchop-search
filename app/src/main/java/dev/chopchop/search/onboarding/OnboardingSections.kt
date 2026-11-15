package dev.chopchop.search.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.settings.GesturePracticePanel
import java.util.Locale

@Composable
internal fun RequiredPermissionsSection(
    permissionStatus: PermissionStatus,
    onAttemptOverlay: () -> Unit,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Section 1: Required Permissions Container
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "REQUIRED",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Overlay
                PermissionRow(
                    title = "Show search over any app",
                    subline = "Display over other apps",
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
}

@Composable
internal fun OptionalPermissionsSection(
    permissionStatus: PermissionStatus,
    oemGuide: OemBatteryGuide,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showOemSteps by remember { mutableStateOf(false) }

    // Section 2: Optional Permissions Container
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "OPTIONAL",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Foreground Notification
                PermissionRow(
                    title = "Keep gesture listening",
                    subline = "Foreground notification",
                    description = "Keeps sensor active in background while device is unlocked.",
                    isGranted = permissionStatus.hasNotificationPermission,
                    isRequired = false,
                    actionLabel = "Allow Notification",
                    onAction = { onAction(OnboardingAction.RequestNotificationPermission) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                // Unrestricted Battery & OEM Guide
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Prevent background sleep",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Battery optimization",
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        NothingStatusPill(
                            isGranted = permissionStatus.isIgnoringBatteryOptimizations,
                            grantedLabel = "Exempted",
                            pendingLabel = "Recommended",
                            isRequired = false,
                        )
                    }

                    Text(
                        text = "Prevents ${oemGuide.brand.displayName} from pausing background gesture detection.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.isIgnoringBatteryOptimizations) {
                        Button(
                            onClick = { onAction(OnboardingAction.RequestBatteryExemption) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.onSurface,
                                    contentColor = MaterialTheme.colorScheme.surface,
                                ),
                        ) {
                            Text(
                                text = "Allow Unrestricted Battery",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                            )
                        }
                    }

                    TextButton(
                        onClick = { showOemSteps = !showOemSteps },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(
                            text =
                                if (showOemSteps) {
                                    "Hide ${oemGuide.brand.displayName} guide ▴"
                                } else {
                                    "View ${oemGuide.brand.displayName} guide ▾"
                                },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    AnimatedVisibility(visible = showOemSteps) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = oemGuide.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = oemGuide.summary,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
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
                                                fontSize = 12.sp,
                                            ),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.widthIn(min = 20.dp),
                                    )
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = { onAction(OnboardingAction.OpenAppBatterySettings) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = "Open App Info",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                )
                            }
                            TextButton(
                                onClick = { onAction(OnboardingAction.OpenDontKillMyApp(oemGuide.dontKillMyAppUrl)) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = "Open ${oemGuide.brand.displayName} guide on dontkillmyapp.com",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                // Step 4: Contacts Search
                PermissionRow(
                    title = "Search your contacts",
                    subline = "Contacts access",
                    description = "Search contacts with instant Call & SMS buttons. Omitted if skipped.",
                    isGranted = permissionStatus.hasContactsPermission,
                    isRequired = false,
                    actionLabel = "Allow Contacts",
                    onAction = { onAction(OnboardingAction.RequestContactsPermission) },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)

                // Step 5: All Files Access
                PermissionRow(
                    title = "Search your files",
                    subline = "All files access",
                    description = "Index documents and downloads. Falls back to MediaStore if skipped.",
                    isGranted = permissionStatus.hasAllFilesPermission,
                    isRequired = false,
                    actionLabel = "Allow All Files",
                    onAction = { onAction(OnboardingAction.RequestAllFilesPermission) },
                )
            }
        }
    }
}

@Composable
internal fun TryGestureSection(
    uiState: OnboardingUiState,
    livePracticeReading: () -> Float,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "TRY THE GESTURE",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )

        val gestureName = uiState.selectedGesture.label.lowercase(Locale.ROOT)
        GesturePracticePanel(
            gestureType = uiState.selectedGesture,
            sensitivity = uiState.sensitivity,
            isPracticeMode = uiState.isPracticeMode,
            isSensorReady = uiState.permissionStatus.requiredGranted && uiState.isSensorListening,
            livePracticeReading = livePracticeReading,
            lastPracticeTrigger = uiState.lastPracticeTrigger,
            onTogglePracticeMode = { onAction(OnboardingAction.TogglePracticeMode(it)) },
            onSimulateTrigger = { onAction(OnboardingAction.SimulatePracticeTrigger) },
            inactiveHint =
                if (uiState.permissionStatus.requiredGranted) {
                    "Tap the switch above and perform $gestureName, or tap Test trigger."
                } else {
                    "Grant Display over other apps first to test live sensors, or tap Test trigger."
                },
        )
    }
}
