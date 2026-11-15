package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.chopchop.search.diagnostics.DiagnosticsSheet
import dev.chopchop.search.theme.ChopChopTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    livePracticeReading: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    var devTapCount by rememberSaveable { mutableIntStateOf(0) }
    var isDeveloperUnlocked by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsSheet by rememberSaveable { mutableStateOf(false) }
    var devFeedbackText by remember { mutableStateOf<String?>(null) }
    val hapticFeedback = LocalHapticFeedback.current

    LaunchedEffect(devFeedbackText) {
        if (devFeedbackText != null) {
            delay(2500L)
            devFeedbackText = null
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Top Editorial Header
                item {
                    TopEditorialHeader(
                        onOpenOnboarding = { onAction(SettingsAction.OpenOnboarding) },
                    )
                }

                // 2. Missing Permissions Pill Banner (if any)
                if (uiState.degradationWarnings.isNotEmpty()) {
                    item {
                        DegradationPillBanner(
                            warnings = uiState.degradationWarnings,
                            onFixClicked = { onAction(SettingsAction.OpenOnboarding) },
                        )
                    }
                }

                // 3. Bento Hero Row (Status/Readiness + Search Launcher)
                item {
                    BentoHeroRow(
                        readiness = uiState.readiness,
                        isServiceRunning = uiState.isServiceRunning,
                        onToggleService = { onAction(SettingsAction.ToggleService(it)) },
                        onOpenOverlay = { onAction(SettingsAction.OpenOverlay) },
                        onFixOverlayPermission = { onAction(SettingsAction.RequestOverlayPermission) },
                    )
                }

                // 4. Gesture, Sensitivity & Practice Panel
                item {
                    GestureAndSensitivityBento(
                        selectedGesture = uiState.userSettings.selectedGesture,
                        selectedSensitivity = uiState.userSettings.sensitivity,
                        isPracticeMode = uiState.isPracticeMode,
                        isSensorReady = uiState.isServiceRunning && uiState.isSensorListening,
                        livePracticeReading = livePracticeReading,
                        lastPracticeTrigger = uiState.lastPracticeTrigger,
                        onGestureSelected = { onAction(SettingsAction.SelectGesture(it)) },
                        onSensitivityChanged = { onAction(SettingsAction.ChangeSensitivity(it)) },
                        onTogglePracticeMode = { onAction(SettingsAction.TogglePracticeMode(it)) },
                        onSimulateTrigger = { onAction(SettingsAction.SimulatePracticeTrigger) },
                    )
                }

                // 5. Search Index, Privacy & History Controls
                item {
                    SearchIndexBentoRow(
                        enabledCategories = uiState.userSettings.enabledCategories,
                        onCategoryToggled = { category, enabled ->
                            onAction(SettingsAction.ToggleCategory(category, enabled))
                        },
                        hasUsageAccessPermission = uiState.permissionStatus.hasUsageAccessPermission,
                        onRequestUsageAccess = { onAction(SettingsAction.RequestUsageAccessPermission) },
                        availableApps = uiState.availableApps,
                        hiddenApps = uiState.userSettings.hiddenApps,
                        usageHistoryCleared = uiState.usageHistoryCleared,
                        onClearUsageHistory = { onAction(SettingsAction.ClearUsageHistory) },
                        onToggleAppHidden = { packageName, hidden ->
                            onAction(SettingsAction.ToggleAppHidden(packageName, hidden))
                        },
                    )
                }

                // 6. Appearance Bento
                item {
                    AppearanceBento(
                        themeMode = uiState.userSettings.themeMode,
                        onThemeModeSelected = { onAction(SettingsAction.SelectThemeMode(it)) },
                    )
                }

                // 7. System Diagnostics Bento (always visible)
                item {
                    SystemDiagnosticsBento(
                        isServiceRunning = uiState.isServiceRunning,
                        isSensorListening = uiState.isSensorListening,
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                    )
                }

                // 8. Developer Lab (CSV recording only) behind 7-tap unlock
                item {
                    AnimatedVisibility(
                        visible = isDeveloperUnlocked,
                        enter = fadeIn() + expandVertically(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            DeveloperLabHeader()

                            SensorLabBento(
                                isRecordingCsv = uiState.isRecordingCsv,
                                recordedSampleCount = uiState.recordedSampleCount,
                                onStartCsvRecording = { onAction(SettingsAction.StartCsvRecording) },
                                onStopAndShareCsv = { onAction(SettingsAction.StopAndShareCsv) },
                            )
                        }
                    }
                }

                // 9. Minimalist Footer with Dev Unlock Feedback
                item {
                    NothingFooter(
                        isDeveloperUnlocked = isDeveloperUnlocked,
                        feedbackText = devFeedbackText,
                        onFooterTapped = {
                            if (!isDeveloperUnlocked) {
                                devTapCount++
                                when {
                                    devTapCount in 3..6 -> {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val remaining = 7 - devTapCount
                                        val pluralSuffix = if (remaining > 1) "s" else ""
                                        devFeedbackText = "Tap $remaining more time$pluralSuffix to unlock Developer Lab"
                                    }
                                    devTapCount >= 7 -> {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isDeveloperUnlocked = true
                                        devFeedbackText = "Developer Lab Unlocked"
                                    }
                                    else -> {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }

        if (showDiagnosticsSheet) {
            DiagnosticsSheet(
                onDismiss = { showDiagnosticsSheet = false },
                onShareLog = { onAction(SettingsAction.ShareDiagnosticsLog) },
                onClearLog = { onAction(SettingsAction.ClearDiagnosticsLog) },
                onTestBackgroundLaunch = { onAction(SettingsAction.TestBackgroundLaunch) },
                onFixOverlayPermission = { onAction(SettingsAction.RequestOverlayPermission) },
                onFixNotificationPermission = { onAction(SettingsAction.RequestNotificationPermission) },
                onFixBatteryExemption = { onAction(SettingsAction.RequestBatteryExemption) },
                onFixUsageAccessPermission = { onAction(SettingsAction.RequestUsageAccessPermission) },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ChopChopTheme {
        SettingsScreen(
            uiState = SettingsUiState(),
            onAction = {},
        )
    }
}
