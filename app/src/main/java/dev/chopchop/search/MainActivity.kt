package dev.chopchop.search

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.onboarding.OemBatteryGuideResolver
import dev.chopchop.search.onboarding.OnboardingScreen
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.service.ChopChopService
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.ui.theme.ChopChopTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val permissionStatusFlow = MutableStateFlow(PermissionStatus())

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) {
            refreshPermissionStatus()
        }

    private val viewModel: SettingsViewModel by viewModels {
        SettingsViewModel.provideFactory(
            SettingsRepository.create(applicationContext),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPermissionStatus()

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val permissionStatus by permissionStatusFlow.collectAsState()

            val isServiceRunning by ChopChopService.isRunning.collectAsState()
            val isPracticeMode by ChopChopService.isPracticeMode.collectAsState()
            val liveReading by ChopChopService.liveReading.collectAsState()
            val lastTrigger by ChopChopService.lastTrigger.collectAsState()
            val isRecordingCsv by ChopChopService.isRecordingCsv.collectAsState()
            val recordedSampleCount by ChopChopService.recordedSampleCount.collectAsState()

            val darkTheme =
                when (uiState.userSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

            ChopChopTheme(
                darkTheme = darkTheme,
                dynamicColor = uiState.userSettings.dynamicColor,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    var showOnboardingManual by remember { mutableStateOf(false) }
                    val oemGuide =
                        remember {
                            OemBatteryGuideResolver.forManufacturer(Build.MANUFACTURER ?: "")
                        }

                    if (!uiState.isLoading && (!uiState.userSettings.hasCompletedOnboarding || showOnboardingManual)) {
                        OnboardingScreen(
                            permissionStatus = permissionStatus,
                            oemGuide = oemGuide,
                            selectedGesture = uiState.userSettings.gestureType,
                            selectedSensitivity = uiState.userSettings.sensitivity,
                            onGestureSelected = viewModel::onGestureSelected,
                            onSensitivityChanged = viewModel::onSensitivityChanged,
                            onRequestOverlayPermission = {
                                startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:$packageName"),
                                    ),
                                )
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestBatteryExemption = {
                                runCatching {
                                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            },
                            onOpenAppBatterySettings = {
                                runCatching {
                                    startActivity(
                                        Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.parse("package:$packageName"),
                                        ),
                                    )
                                }
                            },
                            onRequestContactsPermission = {
                                permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            },
                            onRequestAllFilesPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    runCatching {
                                        startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                                Uri.parse("package:$packageName"),
                                            ),
                                        )
                                    }.onFailure {
                                        runCatching {
                                            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                                        }
                                    }
                                }
                            },
                            onFinishOnboarding = {
                                showOnboardingManual = false
                                viewModel.onCompleteOnboarding()
                            },
                        )
                    } else {
                        SettingsScreen(
                            uiState = uiState,
                            onGestureSelected = viewModel::onGestureSelected,
                            onSensitivityChanged = viewModel::onSensitivityChanged,
                            onCategoryToggled = viewModel::onCategoryToggled,
                            onThemeModeSelected = viewModel::onThemeModeSelected,
                            onDynamicColorToggled = viewModel::onDynamicColorToggled,
                            isServiceRunning = isServiceRunning,
                            onToggleService = { enabled ->
                                if (enabled) {
                                    ChopChopService.start(this@MainActivity)
                                } else {
                                    ChopChopService.stop(this@MainActivity)
                                }
                            },
                            onRequestOverlayPermission = {
                                startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:$packageName"),
                                    ),
                                )
                            },
                            onOpenOverlay = {
                                ChopChopService.showOverlay(this@MainActivity)
                            },
                            onOpenOnboarding = {
                                showOnboardingManual = true
                            },
                            degradationWarnings = permissionStatus.degradationWarnings(),
                            isPracticeMode = isPracticeMode,
                            livePracticeReading = liveReading,
                            lastPracticeTrigger = lastTrigger,
                            onTogglePracticeMode = { enabled ->
                                ChopChopService.togglePracticeMode(enabled)
                            },
                            onSimulatePracticeTrigger = {
                                ChopChopService.simulateTrigger()
                            },
                            isRecordingCsv = isRecordingCsv,
                            recordedSampleCount = recordedSampleCount,
                            onStartCsvRecording = {
                                ChopChopService.startRecordingCsv(this@MainActivity)
                            },
                            onStopAndShareCsv = {
                                ChopChopService.stopAndShareCsv(this@MainActivity)
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    private fun refreshPermissionStatus() {
        val overlay = Settings.canDrawOverlays(this)
        val notification =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        val battery =
            getSystemService(PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(packageName) == true
        val contacts =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_CONTACTS,
            ) == PackageManager.PERMISSION_GRANTED
        val allFiles =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            }
        permissionStatusFlow.value =
            PermissionStatus(
                hasOverlayPermission = overlay,
                hasNotificationPermission = notification,
                isIgnoringBatteryOptimizations = battery,
                hasContactsPermission = contacts,
                hasAllFilesPermission = allFiles,
            )
    }
}
