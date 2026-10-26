package dev.chopchop.search.settings

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.service.PracticeTriggerEvent
import dev.chopchop.search.theme.ChopChopTheme
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onGestureSelected: (GestureType) -> Unit,
    onSensitivityChanged: (GestureSensitivity) -> Unit,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isServiceRunning: Boolean = false,
    onToggleService: (Boolean) -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
    onOpenOverlay: () -> Unit = {},
    isPracticeMode: Boolean = false,
    livePracticeReading: Float = 0f,
    lastPracticeTrigger: PracticeTriggerEvent? = null,
    onTogglePracticeMode: (Boolean) -> Unit = {},
    onSimulatePracticeTrigger: () -> Unit = {},
    isRecordingCsv: Boolean = false,
    recordedSampleCount: Int = 0,
    onStartCsvRecording: () -> Unit = {},
    onStopAndShareCsv: () -> Unit = {},
) {
    val scrollState = rememberScrollState()

    DisposableEffect(Unit) {
        onDispose {
            onTogglePracticeMode(false)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "ChopChop Settings",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors =
                    TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Section 1: Trigger Gesture
            GestureSelectionCard(
                selectedGesture = uiState.userSettings.selectedGesture,
                onGestureSelected = onGestureSelected,
            )

            // Section 2: Sensitivity
            SensitivityCard(
                selectedSensitivity = uiState.userSettings.sensitivity,
                onSensitivityChanged = onSensitivityChanged,
            )

            // Section 3: Quick Launch Search Overlay (Milestone 2)
            OverlayLaunchCard(
                isServiceRunning = isServiceRunning,
                onToggleService = onToggleService,
                onRequestOverlayPermission = onRequestOverlayPermission,
                onOpenOverlay = onOpenOverlay,
                selectedGesture = uiState.userSettings.selectedGesture,
            )

            // Section 4: Live Interactive Practice Card (Milestone 6)
            PracticeCard(
                currentGesture = uiState.userSettings.selectedGesture,
                sensitivity = uiState.userSettings.sensitivity,
                isPracticeMode = isPracticeMode,
                livePracticeReading = livePracticeReading,
                lastPracticeTrigger = lastPracticeTrigger,
                onTogglePracticeMode = onTogglePracticeMode,
                onSimulatePracticeTrigger = onSimulatePracticeTrigger,
            )

            // Section 5: Search Categories
            SearchCategoriesCard(
                enabledCategories = uiState.userSettings.enabledCategories,
                onCategoryToggled = onCategoryToggled,
            )

            // Section 6: Theming & Appearance
            AppearanceCard(
                themeMode = uiState.userSettings.themeMode,
                dynamicColor = uiState.userSettings.dynamicColor,
                onThemeModeSelected = onThemeModeSelected,
                onDynamicColorToggled = onDynamicColorToggled,
            )

            // Section 7: App Info & 7-Tap Hidden Developer Sensor Recorder
            AppInfoFooter(
                isRecordingCsv = isRecordingCsv,
                recordedSampleCount = recordedSampleCount,
                onStartCsvRecording = onStartCsvRecording,
                onStopAndShareCsv = onStopAndShareCsv,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GestureSelectionCard(
    selectedGesture: GestureType,
    onGestureSelected: (GestureType) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Trigger Gesture",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Choose which physical motion triggers the search overlay",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            Column(modifier = Modifier.selectableGroup()) {
                GestureType.entries.forEach { gesture ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = (gesture == selectedGesture),
                                    onClick = { onGestureSelected(gesture) },
                                    role = Role.RadioButton,
                                ).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = (gesture == selectedGesture),
                            onClick = null,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = gesture.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = gesture.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensitivityCard(
    selectedSensitivity: GestureSensitivity,
    onSensitivityChanged: (GestureSensitivity) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Gesture Sensitivity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Adjust threshold to prevent accidental triggers",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            val currentStep =
                when (selectedSensitivity) {
                    GestureSensitivity.LOW -> 0f
                    GestureSensitivity.MEDIUM -> 1f
                    GestureSensitivity.HIGH -> 2f
                }

            Slider(
                value = currentStep,
                onValueChange = { value ->
                    val newSensitivity =
                        when (value.roundToInt()) {
                            0 -> GestureSensitivity.LOW
                            1 -> GestureSensitivity.MEDIUM
                            else -> GestureSensitivity.HIGH
                        }
                    onSensitivityChanged(newSensitivity)
                },
                valueRange = 0f..2f,
                steps = 1,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GestureSensitivity.entries.forEach { sensitivity ->
                    Text(
                        text = sensitivity.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight =
                            if (sensitivity == selectedSensitivity) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                        color =
                            if (sensitivity == selectedSensitivity) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun OverlayLaunchCard(
    isServiceRunning: Boolean,
    onToggleService: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenOverlay: () -> Unit,
    selectedGesture: GestureType,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Gesture Service & Overlay",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Enable background sensor monitoring to detect ${selectedGesture.label.lowercase()} triggers anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background Motion Service",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = if (isServiceRunning) "Running — listening for gestures" else "Stopped",
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (isServiceRunning) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = onToggleService,
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRequestOverlayPermission,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Grant Overlay",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }

                Button(
                    onClick = onOpenOverlay,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Open Overlay",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun PracticeCard(
    currentGesture: GestureType,
    sensitivity: GestureSensitivity,
    isPracticeMode: Boolean,
    livePracticeReading: Float,
    lastPracticeTrigger: PracticeTriggerEvent?,
    onTogglePracticeMode: (Boolean) -> Unit,
    onSimulatePracticeTrigger: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Vibration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Interactive Practice Mode",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text =
                    "Practice ${currentGesture.label.lowercase()} motions without launching the search overlay. " +
                        "Real-time sensor magnitude and peak metrics appear below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onTogglePracticeMode(!isPracticeMode) },
                    modifier = Modifier.weight(1.3f),
                    colors =
                        if (isPracticeMode) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                ) {
                    Icon(
                        imageVector = if (isPracticeMode) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPracticeMode) "Stop Practice" else "Start Live Practice",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onSimulatePracticeTrigger,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Simulate",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            if (isPracticeMode) {
                val targetThreshold =
                    when (currentGesture) {
                        GestureType.DOUBLE_CHOP -> sensitivity.thresholdMS2
                        GestureType.DOUBLE_WRIST_TWIST -> sensitivity.thresholdRadS
                    }
                val unit =
                    when (currentGesture) {
                        GestureType.DOUBLE_CHOP -> "m/s²"
                        GestureType.DOUBLE_WRIST_TWIST -> "rad/s"
                    }
                val progress = (livePracticeReading / (targetThreshold * 1.5f)).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                    )
                    Text(
                        text =
                            String.format(
                                Locale.US,
                                "Live sensor peak: %.1f %s (Target: %.1f %s)",
                                livePracticeReading,
                                unit,
                                targetThreshold,
                                unit,
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(
                visible = lastPracticeTrigger != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                lastPracticeTrigger?.let { trigger ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors =
                            CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            val formattedPeak = String.format(Locale.US, "%.1f", trigger.peakValue)
                            val confirmationText =
                                "${trigger.gesture.label} confirmed! (#${trigger.triggerCount} • $formattedPeak ${trigger.unit})"
                            Text(
                                text = confirmationText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PracticePlaceholderCard(currentGesture: GestureType) {
    PracticeCard(
        currentGesture = currentGesture,
        sensitivity = GestureSensitivity.MEDIUM,
        isPracticeMode = false,
        livePracticeReading = 0f,
        lastPracticeTrigger = null,
        onTogglePracticeMode = {},
        onSimulatePracticeTrigger = {},
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchCategoriesCard(
    enabledCategories: Set<SearchCategory>,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Search Categories",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Select which sources are queried during search",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchCategory.entries.forEach { category ->
                    val isSelected = category in enabledCategories
                    FilterChip(
                        selected = isSelected,
                        onClick = { onCategoryToggled(category, !isSelected) },
                        label = { Text(category.label) },
                        leadingIcon =
                            if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                    )
                                }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceCard(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Theme mode",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            )

            Column(modifier = Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = (mode == themeMode),
                                    onClick = { onThemeModeSelected(mode) },
                                    role = Role.RadioButton,
                                ).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = (mode == themeMode),
                            onClick = null,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "Dynamic Color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Use system wallpaper colors (Android 12+)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = dynamicColor,
                    onCheckedChange = onDynamicColorToggled,
                )
            }
        }
    }
}

@Composable
private fun DeveloperSensorRecorderCard(
    isRecordingCsv: Boolean,
    recordedSampleCount: Int,
    onStartCsvRecording: () -> Unit,
    onStopAndShareCsv: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DeveloperMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = "Developer Sensor Recorder (CSV)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            Text(
                text = "Records raw accelerometer and gyroscope sensor frames at 50Hz into CSV for calibration and trace replay tests.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Text(
                text = "Recorded samples: $recordedSampleCount (50Hz accel + gyro)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )

            Button(
                onClick = {
                    if (isRecordingCsv) {
                        onStopAndShareCsv()
                    } else {
                        onStartCsvRecording()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors =
                    if (isRecordingCsv) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                        )
                    },
            ) {
                Icon(
                    imageVector = if (isRecordingCsv) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecordingCsv) "Stop & Export CSV" else "Start Recording CSV",
                )
            }
        }
    }
}

@Composable
private fun AppInfoFooter(
    isRecordingCsv: Boolean = false,
    recordedSampleCount: Int = 0,
    onStartCsvRecording: () -> Unit = {},
    onStopAndShareCsv: () -> Unit = {},
) {
    var versionTapCount by remember { mutableIntStateOf(0) }
    var isDevModeUnlocked by remember { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isDevModeUnlocked || isRecordingCsv) {
            DeveloperSensorRecorderCard(
                isRecordingCsv = isRecordingCsv,
                recordedSampleCount = recordedSampleCount,
                onStartCsvRecording = onStartCsvRecording,
                onStopAndShareCsv = onStopAndShareCsv,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier =
                Modifier.clickable {
                    versionTapCount++
                    if (versionTapCount >= 7) {
                        isDevModeUnlocked = true
                    }
                },
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.height(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "ChopChop Search v1.0.0",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text =
                if (isDevModeUnlocked) {
                    "Developer Mode Unlocked • CSV Recorder Enabled"
                } else if (versionTapCount > 2) {
                    "${7 - versionTapCount} taps to unlock developer mode"
                } else {
                    "Moto-style chop-chop gesture search"
                },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Preview(name = "Light Mode", showBackground = true)
@Preview(name = "Dark Mode", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ChopChopTheme {
        SettingsScreen(
            uiState = SettingsUiState(userSettings = UserSettings()),
            onGestureSelected = {},
            onSensitivityChanged = {},
            onCategoryToggled = { _, _ -> },
            onThemeModeSelected = {},
            onDynamicColorToggled = {},
        )
    }
}
