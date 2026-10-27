package dev.chopchop.search.onboarding

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.ChopChopTheme

private val NothingRed = Color(0xFFD71921)
private val NothingEmerald = Color(0xFF00C853)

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
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    if (permissionStatus.requiredGranted) {
                        Button(
                            onClick = onFinishOnboarding,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = NothingRed,
                                    contentColor = Color.White,
                                ),
                        ) {
                            Text(
                                text = "Complete Setup",
                                style =
                                    MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                    ),
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        Button(
                            onClick = onFinishOnboarding,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                        ) {
                            Text(
                                text = "Skip for Now",
                                style =
                                    MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                    ),
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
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
                    .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top Progress Row & Step Dots
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val stepsGranted =
                        listOf(
                            permissionStatus.hasOverlayPermission,
                            permissionStatus.hasNotificationPermission,
                            permissionStatus.isIgnoringBatteryOptimizations,
                            permissionStatus.hasContactsPermission,
                            permissionStatus.hasAllFilesPermission,
                        )

                    stepsGranted.forEach { granted ->
                        Box(
                            modifier =
                                Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (granted) NothingRed else MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                        )
                    }
                }

                Text(
                    text = "0${permissionStatus.grantedCount} / 0${permissionStatus.totalCount}",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Clean Editorial Header
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Setup ChopChop",
                    style =
                        MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif,
                            letterSpacing = (-0.5).sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Configure essential permissions for gesture detection and instant search overlay.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Step 1: Overlay
            PermissionSquircleTile(
                title = "Display Over Other Apps",
                description = "Allows the search command bar to float immediately above any running app.",
                isGranted = permissionStatus.hasOverlayPermission,
                isRequired = true,
                actionLabel = "Allow Overlay Access",
                onAction = onRequestOverlayPermission,
            )

            // Step 2: Foreground Notification
            PermissionSquircleTile(
                title = "Foreground Service Notification",
                description = "Keeps the 0% standby motion sensor engine active while device is unlocked.",
                isGranted = permissionStatus.hasNotificationPermission,
                isRequired = true,
                actionLabel = "Allow Notification",
                onAction = onRequestNotificationPermission,
            )

            // Step 3: Unrestricted Battery & OEM Guide
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Unrestricted Battery",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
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
                            onClick = onRequestBatteryExemption,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.onSurface,
                                    contentColor = MaterialTheme.colorScheme.surface,
                                ),
                        ) {
                            Text(
                                text = "Allow Unrestricted Battery",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }

                    TextButton(
                        onClick = { showOemSteps = !showOemSteps },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text =
                                if (showOemSteps) {
                                    "Hide ${oemGuide.brand.displayName} guide ▴"
                                } else {
                                    "View ${oemGuide.brand.displayName} guide ▾"
                                },
                            style =
                                MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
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
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 0.5.dp,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = oemGuide.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = oemGuide.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            oemGuide.steps.forEach { step ->
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onOpenAppBatterySettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(50),
                            ) {
                                Text(
                                    text = "Open App Info",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }

            // Step 4: Contacts Search
            PermissionSquircleTile(
                title = "Contacts Search",
                description = "Search contacts with instant Call & SMS buttons. If skipped, contacts are omitted.",
                isGranted = permissionStatus.hasContactsPermission,
                isRequired = false,
                actionLabel = "Allow Contacts",
                onAction = onRequestContactsPermission,
            )

            // Step 5: All Files Access
            PermissionSquircleTile(
                title = "All Files Access",
                description = "Index documents and downloads. If skipped, search falls back to MediaStore files.",
                isGranted = permissionStatus.hasAllFilesPermission,
                isRequired = false,
                actionLabel = "Allow All Files",
                onAction = onRequestAllFilesPermission,
            )
        }
    }
}

@Composable
private fun PermissionSquircleTile(
    title: String,
    description: String,
    isGranted: Boolean,
    isRequired: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                NothingStatusPill(
                    isGranted = isGranted,
                    grantedLabel = "Granted",
                    pendingLabel = if (isRequired) "Required" else "Optional",
                    isRequired = isRequired,
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!isGranted) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = if (isRequired) NothingRed else MaterialTheme.colorScheme.onSurface,
                            contentColor = if (isRequired) Color.White else MaterialTheme.colorScheme.surface,
                        ),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
}

@Composable
private fun NothingStatusPill(
    isGranted: Boolean,
    grantedLabel: String,
    pendingLabel: String,
    isRequired: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color =
            if (isGranted) {
                NothingEmerald.copy(alpha = 0.12f)
            } else if (isRequired) {
                NothingRed.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isGranted) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = NothingEmerald,
                    modifier = Modifier.size(11.dp),
                )
            } else if (isRequired) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(NothingRed),
                )
            }
            Text(
                text = if (isGranted) grantedLabel else pendingLabel,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                color =
                    if (isGranted) {
                        NothingEmerald
                    } else if (isRequired) {
                        NothingRed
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
    ChopChopTheme {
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
