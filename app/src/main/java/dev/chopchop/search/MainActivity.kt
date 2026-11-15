package dev.chopchop.search

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.onboarding.OnboardingScreen
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.service.ChopChopMotionService
import dev.chopchop.search.settings.ControlCenterEffect
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.theme.ChopChopTheme
import java.io.File

class MainActivity : ComponentActivity() {
    private val container by lazy { appContainer() }

    private var requestedNotificationsOnce = false
    private var requestedContactsOnce = false
    private var pendingPermission: String? = null
    private var pendingPermissionHadRationale = false
    private var pendingPermissionLaunchElapsedMs = 0L

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            val perm = pendingPermission
            val hadRationale = pendingPermissionHadRationale
            val elapsedMs = SystemClock.elapsedRealtime() - pendingPermissionLaunchElapsedMs
            pendingPermission = null
            viewModel.refreshReadiness()
            if (!granted &&
                perm != null &&
                !hadRationale &&
                !shouldShowRequestPermissionRationale(perm) &&
                elapsedMs < 250L
            ) {
                if (perm == Manifest.permission.POST_NOTIFICATIONS) {
                    openAppNotificationSettings()
                } else {
                    openAppDetailsSettings()
                }
            }
        }

    private val viewModel: SettingsViewModel by viewModels {
        SettingsViewModel.provideFactory(
            repository = container.settingsRepository,
            readinessReader = container.readinessReader,
            motionSession = container.motionSession,
            cacheDirProvider = { applicationContext.cacheDir },
            searchCatalog = container.searchCatalog,
        )
    }

    override fun onStop() {
        viewModel.onHostStopped()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshReadiness()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (handleOpenSearchIntent(intent)) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (handleOpenSearchIntent(intent)) {
            finish()
            return
        }
        enableEdgeToEdge()
        DiagnosticsLogger.init(applicationContext)
        viewModel.refreshReadiness()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val liveReading = viewModel.livePracticeReading.collectAsStateWithLifecycle()

            LaunchedEffect(viewModel) {
                viewModel.effects.collect(::handleEffect)
            }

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
                    if (uiState.shouldShowOnboarding) {
                        OnboardingScreen(
                            uiState = uiState.onboardingUiState,
                            onAction = viewModel::onOnboardingAction,
                            livePracticeReading = { liveReading.value },
                        )
                    } else {
                        SettingsScreen(
                            uiState = uiState,
                            onAction = viewModel::onAction,
                            livePracticeReading = { liveReading.value },
                        )
                    }
                }
            }
        }
    }

    private fun handleEffect(effect: ControlCenterEffect) {
        when (effect) {
            is ControlCenterEffect.SetMotionServiceEnabled -> {
                if (effect.enabled) {
                    ChopChopMotionService.start(this)
                } else {
                    ChopChopMotionService.stop(this)
                }
            }
            ControlCenterEffect.OpenOverlay -> {
                val intent =
                    Intent(this, OverlayActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                startActivity(intent)
            }
            ControlCenterEffect.ScheduleBackgroundOverlayTest -> {
                ChopChopMotionService.scheduleBackgroundOverlayTest(this, 3)
            }
            is ControlCenterEffect.ShareCsvFile -> {
                shareFile(
                    file = effect.file,
                    mimeType = "text/csv",
                    chooserTitle = "Share Sensor CSV",
                )
            }
            is ControlCenterEffect.ShareDiagnosticsLogFile -> {
                shareFile(
                    file = effect.file,
                    mimeType = "text/plain",
                    chooserTitle = "Share Diagnostics Log",
                    subject = "ChopChop Diagnostics Log",
                )
            }
            ControlCenterEffect.RequestOverlayPermission -> {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName"),
                    ),
                )
            }
            ControlCenterEffect.RequestNotificationPermission -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (requestedNotificationsOnce &&
                        !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                    ) {
                        openAppNotificationSettings()
                    } else {
                        requestedNotificationsOnce = true
                        pendingPermission = Manifest.permission.POST_NOTIFICATIONS
                        pendingPermissionHadRationale =
                            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                        pendingPermissionLaunchElapsedMs = SystemClock.elapsedRealtime()
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
            ControlCenterEffect.RequestBatteryExemption -> {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                }.onFailure {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }.onFailure { e ->
                        DiagnosticsLogger.warn("MainActivity", "Failed to open battery optimization settings: ${e.message}")
                    }
                }
            }
            ControlCenterEffect.OpenAppBatterySettings -> {
                openAppDetailsSettings()
            }
            ControlCenterEffect.RequestContactsPermission -> {
                if (requestedContactsOnce &&
                    !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
                ) {
                    openAppDetailsSettings()
                } else {
                    requestedContactsOnce = true
                    pendingPermission = Manifest.permission.READ_CONTACTS
                    pendingPermissionHadRationale =
                        shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
                    pendingPermissionLaunchElapsedMs = SystemClock.elapsedRealtime()
                    permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
            }
            ControlCenterEffect.RequestAllFilesPermission -> {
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
                        }.onFailure { e ->
                            DiagnosticsLogger.warn("MainActivity", "Failed to open all files access settings: ${e.message}")
                        }
                    }
                }
            }
            ControlCenterEffect.RequestUsageAccessPermission -> {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_USAGE_ACCESS_SETTINGS,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                }.onFailure {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }.onFailure { e ->
                        DiagnosticsLogger.warn("MainActivity", "Failed to open usage access settings: ${e.message}")
                    }
                }
            }
            is ControlCenterEffect.OpenUrl -> {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effect.url)))
                }.onFailure { e ->
                    DiagnosticsLogger.warn("MainActivity", "Failed to open URL ${effect.url}: ${e.message}")
                }
            }
        }
    }

    private fun openAppDetailsSettings() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName"),
                ),
            )
        }.onFailure { e ->
            DiagnosticsLogger.warn("MainActivity", "Failed to open app details settings: ${e.message}")
        }
    }

    private fun openAppNotificationSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                },
            )
        }.onFailure { e ->
            DiagnosticsLogger.warn("MainActivity", "Failed to open notification settings: ${e.message}")
            openAppDetailsSettings()
        }
    }

    private fun shareFile(
        file: File,
        mimeType: String,
        chooserTitle: String,
        subject: String? = null,
    ) {
        if (!file.exists()) return
        val uri =
            FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                file,
            )
        val shareIntent =
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (subject != null) {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    private fun handleOpenSearchIntent(intent: Intent?): Boolean {
        if (intent?.action == ACTION_OPEN_SEARCH) {
            val overlayIntent =
                Intent(this, OverlayActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                }
            startActivity(overlayIntent)
            return true
        }
        return false
    }

    companion object {
        const val ACTION_OPEN_SEARCH = "dev.chopchop.search.action.OPEN_SEARCH"
    }
}
