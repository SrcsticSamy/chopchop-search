package dev.chopchop.search

import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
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
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.onboarding.OnboardingScreen
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.theme.ChopChopTheme

class MainActivity : ComponentActivity() {
    private val container by lazy { appContainer() }

    private val permissionLauncher: ActivityResultLauncher<String> =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            viewModel.refreshReadiness()
            effectHandler.onPermissionResult(granted)
        }

    private val effectHandler by lazy {
        ControlCenterEffectHandler(
            activity = this,
            permissionLauncher = permissionLauncher,
        )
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
                viewModel.effects.collect(effectHandler::handle)
            }

            val darkTheme =
                when (uiState.userSettings.themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

            DisposableEffect(darkTheme) {
                val barStyle =
                    if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        )
                    }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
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

    private fun handleOpenSearchIntent(intent: Intent?): Boolean {
        if (intent?.action == ACTION_OPEN_SEARCH) {
            val overlayIntent =
                Intent(this, OverlayActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    )
                }
            val options = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            startActivity(overlayIntent, options)
            return true
        }
        return false
    }

    companion object {
        const val ACTION_OPEN_SEARCH = "dev.chopchop.search.action.OPEN_SEARCH"
    }
}
