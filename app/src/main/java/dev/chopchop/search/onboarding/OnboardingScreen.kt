package dev.chopchop.search.onboarding

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.ChopChopTheme

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionStatus = uiState.permissionStatus
    val oemGuide = uiState.oemGuide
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
                            onClick = { onAction(OnboardingAction.FinishOnboarding) },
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
                                onClick = { onAction(OnboardingAction.FinishOnboarding) },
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
                RequiredPermissionsSection(
                    permissionStatus = permissionStatus,
                    onAttemptOverlay = { attemptedOverlay = true },
                    onAttemptNotification = { attemptedNotification = true },
                    onAction = onAction,
                )

                // Section 2: Optional Permissions Container
                OptionalPermissionsSection(
                    permissionStatus = permissionStatus,
                    oemGuide = oemGuide,
                    onAction = onAction,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingScreenPreview() {
    ChopChopTheme {
        OnboardingScreen(
            uiState = OnboardingUiState(),
            onAction = {},
        )
    }
}
