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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.chopchop.search.R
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
    val context = LocalContext.current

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
                item(key = "top_editorial_header", contentType = "editorial_header") {
                    TopEditorialHeader(
                        onOpenOnboarding = { onAction(SettingsAction.OpenOnboarding) },
                    )
                }

                // 2. Missing Permissions Pill Banner (if any)
                if (uiState.degradationWarningResIds.isNotEmpty()) {
                    item(key = "degradation_pill_banner", contentType = "degradation_banner") {
                        DegradationPillBanner(
                            warningResIds = uiState.degradationWarningResIds,
                            onFixClicked = { onAction(SettingsAction.OpenOnboarding) },
                        )
                    }
                }

                // 3. Bento Hero Row (Status/Readiness + Search Launcher + Theme Mode)
                item(key = "bento_hero_row", contentType = "bento_hero") {
                    BentoHeroRow(
                        readiness = uiState.readiness,
                        isServiceRunning = uiState.isServiceRunning,
                        themeMode = uiState.userSettings.themeMode,
                        selectedGesture = uiState.userSettings.selectedGesture,
                        selectedSensitivity = uiState.userSettings.sensitivity,
                        onToggleService = { onAction(SettingsAction.ToggleService(it)) },
                        onOpenOverlay = { onAction(SettingsAction.OpenOverlay) },
                        onFixOverlayPermission = { onAction(SettingsAction.RequestOverlayPermission) },
                        onSelectThemeMode = { onAction(SettingsAction.SelectThemeMode(it)) },
                    )
                }

                // 4. Gesture, Sensitivity & Practice Panel
                item(key = "gesture_sensitivity_bento", contentType = "gesture_bento") {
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
                    )
                }

                // 5. Search Index, Privacy & History Controls
                item(key = "search_index_bento", contentType = "search_index_bento") {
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

                // 6. Developer Lab (CSV recording & System Diagnostics) behind 7-tap unlock
                item(key = "developer_lab_bento", contentType = "developer_lab") {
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

                            SystemDiagnosticsBento(
                                isServiceRunning = uiState.isServiceRunning,
                                isSensorListening = uiState.isSensorListening,
                                onOpenDiagnostics = { showDiagnosticsSheet = true },
                            )
                        }
                    }
                }

                // 7. Minimalist Footer with Dev Unlock Feedback
                item(key = "brand_footer", contentType = "brand_footer") {
                    BrandFooter(
                        isDeveloperUnlocked = isDeveloperUnlocked,
                        feedbackText = devFeedbackText,
                        onFooterTapped = {
                            if (!isDeveloperUnlocked) {
                                devTapCount++
                                when {
                                    devTapCount in 3..6 -> {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val remaining = 7 - devTapCount
                                        devFeedbackText =
                                            context.resources.getQuantityString(
                                                R.plurals.dev_lab_unlock_countdown,
                                                remaining,
                                                remaining,
                                            )
                                    }
                                    devTapCount >= 7 -> {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isDeveloperUnlocked = true
                                        devFeedbackText = context.getString(R.string.dev_lab_unlocked)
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
