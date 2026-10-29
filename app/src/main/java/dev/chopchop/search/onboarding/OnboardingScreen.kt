package dev.chopchop.search.onboarding

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.ChopChopTheme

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
    var attemptedOverlay by remember { mutableStateOf(false) }
    var attemptedNotification by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    val requiredTotal = 2
    val requiredGrantedCount =
        (if (permissionStatus.hasOverlayPermission) 1 else 0) +
            (if (permissionStatus.hasNotificationPermission) 1 else 0)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!permissionStatus.requiredGranted) {
                            val warningText =
                                if (!permissionStatus.hasOverlayPermission) {
                                    "Gesture won't open search until overlay is allowed."
                                } else {
                                    "Notification permission required to keep gesture listening."
                                }
                            Text(
                                text = warningText,
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }

                        Button(
                            onClick = onFinishOnboarding,
                            enabled = permissionStatus.requiredGranted,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.onSurface,
                                    contentColor = MaterialTheme.colorScheme.surface,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                                ),
                        ) {
                            Text(
                                text = if (permissionStatus.allGranted) "Done" else "Finish setup",
                                style =
                                    MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                    ),
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }

                        if (permissionStatus.requiredGranted && !permissionStatus.allGranted) {
                            TextButton(
                                onClick = onFinishOnboarding,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = "Skip optional permissions",
                                    style =
                                        MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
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
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Required dots group
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProgressDot(
                                status =
                                    when {
                                        permissionStatus.hasOverlayPermission -> DotState.GRANTED
                                        attemptedOverlay -> DotState.MISSING_REQUIRED
                                        else -> DotState.PENDING_REQUIRED
                                    },
                            )
                            ProgressDot(
                                status =
                                    when {
                                        permissionStatus.hasNotificationPermission -> DotState.GRANTED
                                        attemptedNotification -> DotState.MISSING_REQUIRED
                                        else -> DotState.PENDING_REQUIRED
                                    },
                            )
                        }

                        Box(
                            modifier =
                                Modifier
                                    .size(width = 1.dp, height = 8.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant),
                        )

                        // Optional dots group
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(
                                permissionStatus.isIgnoringBatteryOptimizations,
                                permissionStatus.hasContactsPermission,
                                permissionStatus.hasAllFilesPermission,
                            ).forEach { granted ->
                                ProgressDot(
                                    status = if (granted) DotState.GRANTED else DotState.OPTIONAL_PENDING,
                                )
                            }
                        }
                    }

                    Text(
                        text = "$requiredGrantedCount of $requiredTotal required",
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
                        text = "Set up ChopChop",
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
                        text = "Configure permissions for gesture detection and instant search overlay.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Section 1: Required Permissions Container
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            // Step 1: Overlay
                            PermissionRow(
                                title = "Show search over any app",
                                subline = "Display over other apps",
                                description = "Allows search bar to float immediately above any running app.",
                                isGranted = permissionStatus.hasOverlayPermission,
                                isRequired = true,
                                actionLabel = "Allow Overlay Access",
                                onAction = {
                                    attemptedOverlay = true
                                    onRequestOverlayPermission()
                                },
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 0.5.dp,
                            )

                            // Step 2: Foreground Notification
                            PermissionRow(
                                title = "Keep gesture listening",
                                subline = "Foreground notification",
                                description = "Keeps sensor active in background while device is unlocked.",
                                isGranted = permissionStatus.hasNotificationPermission,
                                isRequired = true,
                                actionLabel = "Allow Notification",
                                onAction = {
                                    attemptedNotification = true
                                    onRequestNotificationPermission()
                                },
                            )
                        }
                    }
                }

                // Section 2: Optional Permissions Container
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            // Step 3: Unrestricted Battery & OEM Guide
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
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
                                            style =
                                                MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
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
                                        onClick = onRequestBatteryExemption,
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(50),
                                        colors =
                                            ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.onSurface,
                                                contentColor = MaterialTheme.colorScheme.surface,
                                            ),
                                    ) {
                                        Text(
                                            text = "Allow Unrestricted Battery",
                                            style =
                                                MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                ),
                                        )
                                    }
                                }

                                TextButton(
                                    onClick = { showOemSteps = !showOemSteps },
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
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
                                            style =
                                                MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                ),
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
                                            onClick = onOpenAppBatterySettings,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp),
                                            shape = RoundedCornerShape(50),
                                        ) {
                                            Text(
                                                text = "Open App Info",
                                                style =
                                                    MaterialTheme.typography.labelMedium.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.sp,
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 0.5.dp,
                            )

                            // Step 4: Contacts Search
                            PermissionRow(
                                title = "Search your contacts",
                                subline = "Contacts access",
                                description = "Search contacts with instant Call & SMS buttons. Omitted if skipped.",
                                isGranted = permissionStatus.hasContactsPermission,
                                isRequired = false,
                                actionLabel = "Allow Contacts",
                                onAction = onRequestContactsPermission,
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                thickness = 0.5.dp,
                            )

                            // Step 5: All Files Access
                            PermissionRow(
                                title = "Search your files",
                                subline = "All files access",
                                description = "Index documents and downloads. Falls back to MediaStore if skipped.",
                                isGranted = permissionStatus.hasAllFilesPermission,
                                isRequired = false,
                                actionLabel = "Allow All Files",
                                onAction = onRequestAllFilesPermission,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subline: String,
    description: String,
    isGranted: Boolean,
    isRequired: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(18.dp),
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
                    text = title,
                    style =
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subline,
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
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                shape = RoundedCornerShape(50),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = if (isRequired) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        contentColor = if (isRequired) Color.White else MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Text(
                    text = actionLabel,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        ),
                )
            }
        }
    }
}

private enum class DotState {
    GRANTED,
    PENDING_REQUIRED,
    MISSING_REQUIRED,
    OPTIONAL_PENDING,
}

@Composable
private fun ProgressDot(
    status: DotState,
    modifier: Modifier = Modifier,
) {
    val dotModifier = modifier.size(8.dp)
    when (status) {
        DotState.GRANTED -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface),
            )
        }
        DotState.MISSING_REQUIRED -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
        DotState.PENDING_REQUIRED -> {
            Box(
                modifier =
                    dotModifier
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
        DotState.OPTIONAL_PENDING -> {
            Box(
                modifier =
                    dotModifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
            )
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
    val isDark = isSystemInDarkTheme()
    val emeraldText = if (isDark) Color(0xFF6EE7A0) else Color(0xFF136C31)
    val emeraldBg = emeraldText.copy(alpha = if (isDark) 0.15f else 0.10f)

    Surface(
        shape = RoundedCornerShape(50),
        color =
            if (isGranted) {
                emeraldBg
            } else if (isRequired) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        modifier = modifier.heightIn(min = 24.dp),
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
                    tint = emeraldText,
                    modifier = Modifier.size(11.dp),
                )
            } else if (isRequired) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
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
                        emeraldText
                    } else if (isRequired) {
                        MaterialTheme.colorScheme.primary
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
