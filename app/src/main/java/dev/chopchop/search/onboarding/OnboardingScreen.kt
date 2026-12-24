package dev.chopchop.search.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.theme.ChopChopTheme
import dev.chopchop.search.theme.LocalIsDarkTheme
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.SignalRedTextDark

@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionStatus = uiState.permissionStatus
    val oemGuide = uiState.oemGuide
    var attemptedOverlay by rememberSaveable { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val isDark = LocalIsDarkTheme.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            OnboardingBottomBar(
                requiredGranted = permissionStatus.requiredGranted,
                allGranted = permissionStatus.allGranted,
                attemptedOverlay = attemptedOverlay,
                isDark = isDark,
                onFinish = { onAction(OnboardingAction.FinishOnboarding) },
            )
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
                OnboardingProgressSummary(
                    hasOverlayPermission = permissionStatus.hasOverlayPermission,
                    optionalStates =
                        listOf(
                            permissionStatus.hasNotificationPermission,
                            permissionStatus.isIgnoringBatteryOptimizations,
                            permissionStatus.hasContactsPermission,
                            permissionStatus.hasAllFilesPermission,
                        ),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.onboarding_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                RequiredPermissionsSection(
                    permissionStatus = permissionStatus,
                    onAttemptOverlay = { attemptedOverlay = true },
                    onAction = onAction,
                )

                OptionalPermissionsSection(
                    permissionStatus = permissionStatus,
                    oemGuide = oemGuide,
                    onAction = onAction,
                )
            }
        }
    }
}

@Composable
private fun OnboardingBottomBar(
    requiredGranted: Boolean,
    allGranted: Boolean,
    attemptedOverlay: Boolean,
    isDark: Boolean,
    onFinish: () -> Unit,
) {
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
                if (!requiredGranted) {
                    Text(
                        text =
                            if (attemptedOverlay) {
                                stringResource(R.string.onboarding_overlay_still_off)
                            } else {
                                stringResource(R.string.onboarding_overlay_hint)
                            },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (isDark) SignalRedTextDark else SignalRed,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }

                Button(
                    onClick = onFinish,
                    enabled = requiredGranted,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(50),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        ),
                ) {
                    Text(
                        text =
                            when {
                                !requiredGranted -> stringResource(R.string.onboarding_finish_setup)
                                allGranted -> stringResource(R.string.onboarding_finish_setup)
                                else -> stringResource(R.string.onboarding_continue)
                            },
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.privacy_guarantee),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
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
