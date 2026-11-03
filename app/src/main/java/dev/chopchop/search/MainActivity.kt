package dev.chopchop.search

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.onboarding.OemBatteryGuideResolver
import dev.chopchop.search.onboarding.OnboardingScreen
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.service.ChopChopMotionService
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.theme.ChopChopTheme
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
            DataStoreSettingsRepository.getInstance(applicationContext),
        )
    }

    override fun onStop() {
        ChopChopMotionService.setPracticeMode(false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DiagnosticsLogger.init(applicationContext)
        refreshPermissionStatus()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val permissionStatus by permissionStatusFlow.collectAsStateWithLifecycle()

            val isServiceRunning by ChopChopMotionService.isRunning.collectAsStateWithLifecycle()
            val isSensorListening by ChopChopMotionService.sensorListenersActiveFlow.collectAsStateWithLifecycle()
            val isPracticeMode by ChopChopMotionService.isPracticeMode.collectAsStateWithLifecycle()
            val liveReading = ChopChopMotionService.livePracticeReading.collectAsStateWithLifecycle()
            val lastTrigger by ChopChopMotionService.lastPracticeTrigger.collectAsStateWithLifecycle()
            val isRecordingCsv by ChopChopMotionService.isRecordingCsv.collectAsStateWithLifecycle()
            val recordedSampleCount by ChopChopMotionService.recordedSampleCount.collectAsStateWithLifecycle()

            val darkTheme =
                when (uiState.userSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle =
                        if (darkTheme) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                Color.TRANSPARENT,
                                Color.TRANSPARENT,
                            )
                        },
                    navigationBarStyle =
                        if (darkTheme) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(
                                Color.TRANSPARENT,
                                Color.TRANSPARENT,
                            )
                        },
                )
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                onDispose {}
            }

            ChopChopTheme(
                themeMode = uiState.userSettings.themeMode,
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
                                    ChopChopMotionService.start(this@MainActivity)
                                } else {
                                    ChopChopMotionService.stop(this@MainActivity)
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
                                val intent =
                                    Intent(this@MainActivity, OverlayActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    }
                                startActivity(intent)
                            },
                            onOpenOnboarding = {
                                showOnboardingManual = true
                            },
                            degradationWarnings = permissionStatus.degradationWarnings(),
                            isPracticeMode = isPracticeMode,
                            livePracticeReading = { liveReading.value },
                            lastPracticeTrigger = lastTrigger,
                            onTogglePracticeMode = { enabled ->
                                ChopChopMotionService.setPracticeMode(enabled)
                            },
                            onSimulatePracticeTrigger = {
                                ChopChopMotionService.simulatePracticeTrigger(
                                    gesture = uiState.userSettings.selectedGesture,
                                    sensitivity = uiState.userSettings.sensitivity,
                                )
                            },
                            isRecordingCsv = isRecordingCsv,
                            recordedSampleCount = recordedSampleCount,
                            onStartCsvRecording = {
                                ChopChopMotionService.startCsvRecording()
                            },
                            onStopAndShareCsv = {
                                val csvFile = ChopChopMotionService.stopAndExportCsv(this@MainActivity)
                                if (csvFile != null && csvFile.exists()) {
                                    val uri =
                                        FileProvider.getUriForFile(
                                            this@MainActivity,
                                            "$packageName.fileprovider",
                                            csvFile,
                                        )
                                    val shareIntent =
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    startActivity(Intent.createChooser(shareIntent, "Share Sensor CSV"))
                                }
                            },
                            isSensorListening = isSensorListening,
                            onShareLog = {
                                val logFile = DiagnosticsLogger.getLogFile(this@MainActivity)
                                val logText = DiagnosticsLogger.exportLogText()
                                logFile.writeText(
                                    if (logText.isNotBlank()) logText else "No diagnostics entries recorded.\n",
                                )
                                val uri =
                                    FileProvider.getUriForFile(
                                        this@MainActivity,
                                        "$packageName.fileprovider",
                                        logFile,
                                    )
                                val shareIntent =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "ChopChop Diagnostics Log")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                startActivity(Intent.createChooser(shareIntent, "Share Diagnostics Log"))
                            },
                            onClearLog = {
                                DiagnosticsLogger.clear(this@MainActivity)
                            },
                            onTestBackgroundLaunch = {
                                ChopChopMotionService.scheduleBackgroundOverlayTest(this@MainActivity, 3)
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
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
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
