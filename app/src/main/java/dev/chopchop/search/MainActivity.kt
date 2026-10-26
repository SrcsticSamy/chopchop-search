package dev.chopchop.search

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.settingsDataStore
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.service.ChopChopMotionService
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.theme.ChopChopTheme

/**
 * Main launcher activity displaying the ChopChop settings hub.
 *
 * FE Analogy: Root layout / App.tsx orchestrating state subscriptions and theme provider.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: SettingsViewModel by viewModels {
        val repository = DataStoreSettingsRepository(applicationContext.settingsDataStore)
        SettingsViewModel.provideFactory(repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            ChopChopMotionService.start(this)
        }
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isServiceRunning by ChopChopMotionService.isRunning.collectAsStateWithLifecycle()

            ChopChopTheme(
                themeMode = uiState.userSettings.themeMode,
                dynamicColor = uiState.userSettings.dynamicColor,
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SettingsScreen(
                        uiState = uiState,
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
                        onGestureSelected = viewModel::onGestureSelected,
                        onSensitivityChanged = viewModel::onSensitivityChanged,
                        onCategoryToggled = viewModel::onCategoryToggled,
                        onThemeModeSelected = viewModel::onThemeModeSelected,
                        onDynamicColorToggled = viewModel::onDynamicColorToggled,
                        onOpenOverlay = {
                            startActivity(Intent(this@MainActivity, OverlayActivity::class.java))
                        },
                    )
                }
            }
        }
    }
}
