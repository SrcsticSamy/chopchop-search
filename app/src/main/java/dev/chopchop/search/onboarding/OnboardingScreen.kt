package dev.chopchop.search.onboarding

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    permissionStatus: PermissionStatus,
    oemGuide: OemBatteryGuide,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onOpenAppBatterySettings: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRequestAllFilesPermission: () -> Unit,
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showOemSteps by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Scaffold(
        modifier = modifier,
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(16.dp),
                ) {
                    Button(
                        onClick = onFinishOnboarding,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text =
                                if (permissionStatus.requiredGranted) {
                                    "Finish Setup & Start ChopChop"
                                } else {
                                    "Continue to Settings (Skip for Now)"
                                },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header & Progress Pill Bar
            Text(
                text = "Welcome to ChopChop Search",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = "Grant permissions below. Optional permissions can be skipped with graceful fallback.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${permissionStatus.grantedCount} of ${permissionStatus.totalCount} permissions configured",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (permissionStatus.totalCount > 0) {
                                permissionStatus.grantedCount.toFloat() / permissionStatus.totalCount.toFloat()
                            } else {
                                0f
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(MaterialTheme.shapes.small),
                    )
                }
            }

            // Step 1 (Required): Display Over Other Apps
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "1. Display Over Other Apps",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        PermissionStatusBadge(
                            isGranted = permissionStatus.hasOverlayPermission,
                            grantedLabel = "Granted",
                            unmetLabel = "Required",
                        )
                    }

                    Text(
                        text = "Allows the search pill to float above any app when triggered",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.hasOverlayPermission) {
                        Button(
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Grant Overlay Access")
                        }
                    }
                }
            }

            // Step 2 (Required): Foreground Service Notification
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "2. Foreground Service Notification",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        PermissionStatusBadge(
                            isGranted = permissionStatus.hasNotificationPermission,
                            grantedLabel = "Granted",
                            unmetLabel = "Required",
                        )
                    }

                    Text(
                        text = "Keeps the 0%-standby motion service warm in the background",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.hasNotificationPermission) {
                        Button(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Allow Notification")
                        }
                    }
                }
            }

            // Step 3 (Recommended): Unrestricted Battery & OEM Guide
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "3. Unrestricted Battery",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        PermissionStatusBadge(
                            isGranted = permissionStatus.isIgnoringBatteryOptimizations,
                            grantedLabel = "Exempted",
                            unmetLabel = "Recommended",
                        )
                    }

                    Text(
                        text = "Prevents ${oemGuide.brand.displayName} from killing motion detection",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.isIgnoringBatteryOptimizations) {
                        Button(
                            onClick = onRequestBatteryExemption,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Allow Unrestricted Battery")
                        }
                    }

                    TextButton(
                        onClick = { showOemSteps = !showOemSteps },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (showOemSteps) {
                                "Hide ${oemGuide.brand.displayName} Steps"
                            } else {
                                "Show ${oemGuide.brand.displayName} Steps"
                            },
                        )
                    }

                    AnimatedVisibility(visible = showOemSteps) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = oemGuide.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = oemGuide.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            oemGuide.steps.forEach { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onOpenAppBatterySettings,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open App Info")
                            }
                        }
                    }
                }
            }

            // Step 4 (Optional): Contacts Search
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "4. Contacts Search",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        PermissionStatusBadge(
                            isGranted = permissionStatus.hasContactsPermission,
                            grantedLabel = "Granted",
                            unmetLabel = "Optional",
                        )
                    }

                    Text(
                        text = "Search contacts with instant Call & SMS buttons. If skipped, Contacts are omitted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.hasContactsPermission) {
                        Button(
                            onClick = onRequestContactsPermission,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Allow Contacts")
                        }
                    }
                }
            }

            // Step 5 (Optional): All Files Access
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors =
                    CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "5. All Files Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        PermissionStatusBadge(
                            isGranted = permissionStatus.hasAllFilesPermission,
                            grantedLabel = "Granted",
                            unmetLabel = "Optional",
                        )
                    }

                    Text(
                        text = "Index PDFs, Downloads, and Documents. If skipped, falls back to MediaStore",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (!permissionStatus.hasAllFilesPermission) {
                        Button(
                            onClick = onRequestAllFilesPermission,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Allow All Files")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusBadge(
    isGranted: Boolean,
    grantedLabel: String,
    unmetLabel: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color =
            if (isGranted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isGranted) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = if (isGranted) grantedLabel else unmetLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                    if (isGranted) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Preview(name = "Light Mode", showBackground = true)
@Preview(name = "Dark Mode", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    MaterialTheme {
        OnboardingScreen(
            permissionStatus = PermissionStatus(),
            oemGuide = OemBatteryGuideResolver.forManufacturer("generic"),
            onRequestOverlayPermission = {},
            onRequestNotificationPermission = {},
            onRequestBatteryExemption = {},
            onOpenAppBatterySettings = {},
            onRequestContactsPermission = {},
            onRequestAllFilesPermission = {},
            onFinishOnboarding = {},
        )
    }
}
