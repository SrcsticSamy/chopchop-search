package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.service.PracticeTriggerEvent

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
    onOpenOnboarding: () -> Unit = {},
    degradationWarnings: List<String> = emptyList(),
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
    var devModeTapCount by remember { mutableIntStateOf(0) }
    val isDeveloperMode = devModeTapCount >= 7

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "ChopChop Settings",
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    TextButton(onClick = onOpenOnboarding) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Setup Wizard",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Setup Wizard")
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ServiceHeroCard(
                    isServiceRunning = isServiceRunning,
                    onToggleService = onToggleService,
                    degradationWarnings = degradationWarnings,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onOpenOverlay = onOpenOverlay,
                    onOpenOnboarding = onOpenOnboarding,
                )
            }

            item {
                MotionAndSensitivityCard(
                    selectedGesture = uiState.userSettings.selectedGesture,
                    selectedSensitivity = uiState.userSettings.sensitivity,
                    onGestureSelected = onGestureSelected,
                    onSensitivityChanged = onSensitivityChanged,
                )
            }

            item {
                PracticeCard(
                    gestureType = uiState.userSettings.selectedGesture,
                    sensitivity = uiState.userSettings.sensitivity,
                    isPracticeMode = isPracticeMode,
                    livePracticeReading = livePracticeReading,
                    lastPracticeTrigger = lastPracticeTrigger,
                    onTogglePracticeMode = onTogglePracticeMode,
                    onSimulatePracticeTrigger = onSimulatePracticeTrigger,
                    isDeveloperMode = isDeveloperMode,
                    isRecordingCsv = isRecordingCsv,
                    recordedSampleCount = recordedSampleCount,
                    onStartCsvRecording = onStartCsvRecording,
                    onStopAndShareCsv = onStopAndShareCsv,
                )
            }

            item {
                SearchAndAppearanceCard(
                    enabledCategories = uiState.userSettings.enabledCategories,
                    themeMode = uiState.userSettings.themeMode,
                    dynamicColor = uiState.userSettings.dynamicColor,
                    onCategoryToggled = onCategoryToggled,
                    onThemeModeSelected = onThemeModeSelected,
                    onDynamicColorToggled = onDynamicColorToggled,
                )
            }

            item {
                AppInfoFooter(
                    recordedSampleCount = recordedSampleCount,
                    onTap = { devModeTapCount++ },
                )
            }
        }
    }
}

@Composable
private fun ServiceHeroCard(
    isServiceRunning: Boolean,
    onToggleService: (Boolean) -> Unit,
    degradationWarnings: List<String>,
    onRequestOverlayPermission: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenOnboarding: () -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isServiceRunning) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                ),
                    )
                    Column {
                        Text(
                            text = if (isServiceRunning) "Gesture Service Active" else "Gesture Service Stopped",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text =
                                if (isServiceRunning) {
                                    "Listening in background for gestures"
                                } else {
                                    "Enable to trigger search by gesture"
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = onToggleService,
                )
            }

            if (degradationWarnings.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Degradation Warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Background Optimization Needed",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        degradationWarnings.forEach { warning ->
                            Text(
                                text = "• $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        TextButton(
                            onClick = onOpenOnboarding,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(
                                text = "Grant Permissions",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onOpenOverlay,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Test Overlay",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Search Overlay")
                }
            }
        }
    }
}

@Composable
private fun MotionAndSensitivityCard(
    selectedGesture: GestureType,
    selectedSensitivity: GestureSensitivity,
    onGestureSelected: (GestureType) -> Unit,
    onSensitivityChanged: (GestureSensitivity) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Motion & Detection",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Trigger Gesture",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedGesture == GestureType.DOUBLE_CHOP,
                        onClick = { onGestureSelected(GestureType.DOUBLE_CHOP) },
                        label = { Text("Double Chop") },
                        leadingIcon =
                            if (selectedGesture == GestureType.DOUBLE_CHOP) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        modifier = Modifier.weight(1f),
                    )
                    FilterChip(
                        selected = selectedGesture == GestureType.DOUBLE_WRIST_TWIST,
                        onClick = { onGestureSelected(GestureType.DOUBLE_WRIST_TWIST) },
                        label = { Text("Wrist Twist") },
                        leadingIcon =
                            if (selectedGesture == GestureType.DOUBLE_WRIST_TWIST) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val currentSliderValue =
                    when (selectedSensitivity) {
                        GestureSensitivity.LOW -> 0f
                        GestureSensitivity.MEDIUM -> 1f
                        GestureSensitivity.HIGH -> 2f
                    }
                var dragValue by remember(selectedSensitivity) {
                    mutableFloatStateOf(currentSliderValue)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Sensitivity",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text =
                            when (dragValue.toInt().coerceIn(0, 2)) {
                                0 -> "Low"
                                1 -> "Medium (Recommended)"
                                else -> "High"
                            },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Slider(
                    value = dragValue,
                    onValueChange = { dragValue = it },
                    onValueChangeFinished = {
                        val sensitivity =
                            when (dragValue.toInt().coerceIn(0, 2)) {
                                0 -> GestureSensitivity.LOW
                                1 -> GestureSensitivity.MEDIUM
                                else -> GestureSensitivity.HIGH
                            }
                        onSensitivityChanged(sensitivity)
                    },
                    valueRange = 0f..2f,
                    steps = 1,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Low (Firm)", style = MaterialTheme.typography.bodySmall)
                    Text("Medium", style = MaterialTheme.typography.bodySmall)
                    Text("High (Light)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PracticeCard(
    gestureType: GestureType,
    sensitivity: GestureSensitivity,
    isPracticeMode: Boolean,
    livePracticeReading: Float,
    lastPracticeTrigger: PracticeTriggerEvent?,
    onTogglePracticeMode: (Boolean) -> Unit,
    onSimulatePracticeTrigger: () -> Unit,
    isDeveloperMode: Boolean = false,
    isRecordingCsv: Boolean,
    recordedSampleCount: Int,
    onStartCsvRecording: () -> Unit,
    onStopAndShareCsv: () -> Unit,
) {
    val targetThreshold =
        when (gestureType) {
            GestureType.DOUBLE_CHOP ->
                when (sensitivity) {
                    GestureSensitivity.LOW -> 16.0f
                    GestureSensitivity.MEDIUM -> 11.5f
                    GestureSensitivity.HIGH -> 8.0f
                }
            GestureType.DOUBLE_WRIST_TWIST ->
                when (sensitivity) {
                    GestureSensitivity.LOW -> 8.5f
                    GestureSensitivity.MEDIUM -> 6.5f
                    GestureSensitivity.HIGH -> 4.8f
                }
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Practice & Diagnostics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Test motion detection in real time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isPracticeMode,
                    onCheckedChange = onTogglePracticeMode,
                )
            }

            AnimatedVisibility(visible = isPracticeMode) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Live Peak Reading",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "${"%.1f".format(livePracticeReading)} / ${"%.1f".format(targetThreshold)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    val progress = (livePracticeReading / targetThreshold).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                    )

                    lastPracticeTrigger?.let { trigger ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Triggered",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "Gesture Detected!",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                                Text(
                                    text = "Peak: ${"%.1f".format(trigger.peakValue)}",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSimulatePracticeTrigger,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Simulate Gesture")
                        }
                        if (isDeveloperMode || isRecordingCsv) {
                            if (!isRecordingCsv) {
                                Button(
                                    onClick = onStartCsvRecording,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Record CSV")
                                }
                            } else {
                                Button(
                                    onClick = onStopAndShareCsv,
                                    modifier = Modifier.weight(1f),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                        ),
                                ) {
                                    Text("Stop & Share ($recordedSampleCount)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchAndAppearanceCard(
    enabledCategories: Set<SearchCategory>,
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Search & Appearance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enabled Search Categories",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SearchCategory.entries.forEach { category ->
                    val isChecked = enabledCategories.contains(category)
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text =
                                category.name
                                    .replace('_', ' ')
                                    .lowercase()
                                    .replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = isChecked,
                            onCheckedChange = { onCategoryToggled(category, it) },
                        )
                    }
                }
            }

            HorizontalDivider()

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeSelected(mode) },
                            label = {
                                Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Dynamic Color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Use Material You wallpaper colors (Android 12+)",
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
private fun AppInfoFooter(
    recordedSampleCount: Int,
    onTap: () -> Unit = {},
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onTap)
                .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "Recorded samples: $recordedSampleCount",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Privacy Guarantee: 0% network usage. Zero INTERNET permission.",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "ChopChop Search • 100% on-device private index",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    SettingsScreen(
        uiState = SettingsUiState(),
        onGestureSelected = {},
        onSensitivityChanged = {},
        onCategoryToggled = { _, _ -> },
        onThemeModeSelected = {},
        onDynamicColorToggled = {},
    )
}
