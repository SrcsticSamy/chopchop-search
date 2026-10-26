package dev.chopchop.search

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.settingsDataStore
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.service.ChopChopMotionService
import dev.chopchop.search.settings.SettingsScreen
import dev.chopchop.search.settings.SettingsViewModel
import dev.chopchop.search.theme.ChopChopTheme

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
            val isPracticeMode by ChopChopMotionService.isPracticeMode.collectAsStateWithLifecycle()
            val livePracticeReading by ChopChopMotionService.livePracticeReading.collectAsStateWithLifecycle()
            val lastPracticeTrigger by ChopChopMotionService.lastPracticeTrigger.collectAsStateWithLifecycle()
            val isRecordingCsv by ChopChopMotionService.isRecordingCsv.collectAsStateWithLifecycle()
            val recordedSampleCount by ChopChopMotionService.recordedSampleCount.collectAsStateWithLifecycle()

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
                        isPracticeMode = isPracticeMode,
                        livePracticeReading = livePracticeReading,
                        lastPracticeTrigger = lastPracticeTrigger,
                        onTogglePracticeMode = { enabled ->
                            ChopChopMotionService.setPracticeMode(enabled)
                        },
                        onSimulatePracticeTrigger = {
                            ChopChopMotionService.simulatePracticeTrigger(
                                uiState.userSettings.selectedGesture,
                                uiState.userSettings.sensitivity,
                            )
                        },
                        isRecordingCsv = isRecordingCsv,
                        recordedSampleCount = recordedSampleCount,
                        onStartCsvRecording = {
                            ChopChopMotionService.startCsvRecording()
                        },
                        onStopAndShareCsv = {
                            val file = ChopChopMotionService.stopAndExportCsv(this@MainActivity)
                            if (file != null) {
                                try {
                                    val uri =
                                        FileProvider.getUriForFile(
                                            this@MainActivity,
                                            "${applicationContext.packageName}.fileprovider",
                                            file,
                                        )
                                    val shareIntent =
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                    startActivity(Intent.createChooser(shareIntent, "Share Sensor Trace CSV"))
                                } catch (_: Exception) {
                                    Toast
                                        .makeText(
                                            this@MainActivity,
                                            "Saved trace to ${file.name}",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
