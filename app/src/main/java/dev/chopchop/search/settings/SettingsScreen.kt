package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.diagnostics.DiagnosticsSheet
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.theme.ChopChopTheme
import dev.chopchop.search.theme.NothingRed
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onGestureSelected: (GestureType) -> Unit,
    onSensitivityChanged: (GestureSensitivity) -> Unit,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    onThemeModeSelected: (ThemeMode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onDynamicColorToggled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isServiceRunning: Boolean = false,
    onToggleService: (Boolean) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onRequestOverlayPermission: () -> Unit = {},
    onOpenOverlay: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    degradationWarnings: List<String> = emptyList(),
    isPracticeMode: Boolean = false,
    livePracticeReading: () -> Float = { 0f },
    lastPracticeTrigger: PracticeTriggerEvent? = null,
    onTogglePracticeMode: (Boolean) -> Unit = {},
    onSimulatePracticeTrigger: () -> Unit = {},
    isRecordingCsv: Boolean = false,
    recordedSampleCount: Int = 0,
    onStartCsvRecording: () -> Unit = {},
    onStopAndShareCsv: () -> Unit = {},
    isSensorListening: Boolean = false,
    onShareLog: () -> Unit = {},
    onClearLog: () -> Unit = {},
    onTestBackgroundLaunch: () -> Unit = {},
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
                        onOpenOnboarding = onOpenOnboarding,
                    )
                }

                // 2. Missing Permissions Pill Banner (if any)
                if (degradationWarnings.isNotEmpty()) {
                    item {
                        DegradationPillBanner(
                            warnings = degradationWarnings,
                            onFixClicked = onOpenOnboarding,
                        )
                    }
                }

                // 3. Bento Row 1: Asymmetric 2-Column Hero Grid
                item {
                    BentoHeroRow(
                        isServiceRunning = isServiceRunning,
                        onToggleService = onToggleService,
                        onOpenOverlay = onOpenOverlay,
                        themeMode = uiState.userSettings.themeMode,
                        onThemeModeSelected = onThemeModeSelected,
                    )
                }

                // 4. Bento Row 2: Search Index 4-Up Bento Grid
                item {
                    SearchIndexBentoRow(
                        enabledCategories = uiState.userSettings.enabledCategories,
                        onCategoryToggled = onCategoryToggled,
                    )
                }

                // 5. Bento Row 3: Gesture & Sensitivity Module
                item {
                    GestureAndSensitivityBento(
                        selectedGesture = uiState.userSettings.selectedGesture,
                        selectedSensitivity = uiState.userSettings.sensitivity,
                        onGestureSelected = onGestureSelected,
                        onSensitivityChanged = onSensitivityChanged,
                    )
                }

                // 6. Developer Lab (Sensor Lab & Diagnostics) behind 7-tap unlock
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
                                gestureType = uiState.userSettings.selectedGesture,
                                sensitivity = uiState.userSettings.sensitivity,
                                isPracticeMode = isPracticeMode,
                                livePracticeReading = livePracticeReading,
                                lastPracticeTrigger = lastPracticeTrigger,
                                onTogglePracticeMode = onTogglePracticeMode,
                                onSimulatePracticeTrigger = onSimulatePracticeTrigger,
                                isDeveloperUnlocked = isDeveloperUnlocked,
                                isRecordingCsv = isRecordingCsv,
                                recordedSampleCount = recordedSampleCount,
                                onStartCsvRecording = onStartCsvRecording,
                                onStopAndShareCsv = onStopAndShareCsv,
                            )

                            SystemDiagnosticsBento(
                                isServiceRunning = isServiceRunning,
                                isSensorListening = isSensorListening,
                                onOpenDiagnostics = { showDiagnosticsSheet = true },
                            )
                        }
                    }
                }

                // 7. Minimalist Footer with Dev Unlock Feedback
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
                onShareLog = onShareLog,
                onClearLog = onClearLog,
                onTestBackgroundLaunch = onTestBackgroundLaunch,
            )
        }
    }
}

@Composable
private fun TopEditorialHeader(
    onOpenOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DotMatrixHeaderGlyph()
            Text(
                text = "ChopChop",
                style =
                    MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        letterSpacing = (-1.0).sp,
                    ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            onClick = onOpenOnboarding,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp, minWidth = 48.dp),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Setup",
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DegradationPillBanner(
    warnings: List<String>,
    onFixClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(NothingRed),
                )
                Text(
                    text = warnings.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                onClick = onFixClicked,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp, minWidth = 48.dp),
                shape = RoundedCornerShape(50),
                color = NothingRed,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Fix",
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoHeroRow(
    isServiceRunning: Boolean,
    onToggleService: (Boolean) -> Unit,
    onOpenOverlay: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left Tile: Master Motion Engine (Hero Tile)
        Surface(
            modifier =
                Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .heightIn(min = 168.dp)
                    .semantics { role = Role.Switch }
                    .clickable { onToggleService(!isServiceRunning) },
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val glyphColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val dotRadius = 2.2.dp.toPx()
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.22f, size.height * 0.5f))
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.5f, size.height * 0.32f))
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.78f, size.height * 0.5f))
                    }

                    // Status pill with red dot when active
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isServiceRunning) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(NothingRed),
                                )
                            }
                            Text(
                                text = if (isServiceRunning) "ACTIVE" else "STANDBY",
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 0.5.sp,
                                    ),
                                color =
                                    if (isServiceRunning) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column {
                    Text(
                        text = "Motion Engine",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isServiceRunning) "Listening · screen on only" else "Tap to activate",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right Column: Search Overlay & Theme Selection Tiles
        Column(
            modifier =
                Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .heightIn(min = 168.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top-Right: Quick Search Launcher
            Surface(
                onClick = onOpenOverlay,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Search",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Open overlay ↗",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Bottom-Right: 3-Option Theme Segmented Control
            Surface(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "THEME",
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.5.sp,
                            ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val modes =
                            listOf(
                                ThemeMode.SYSTEM to "System",
                                ThemeMode.LIGHT to "Light",
                                ThemeMode.DARK to "Dark",
                            )

                        modes.forEach { (mode, label) ->
                            val isSelected = themeMode == mode
                            Surface(
                                onClick = { onThemeModeSelected(mode) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50),
                                color =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        Color.Transparent
                                    },
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color =
                                            if (isSelected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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
private fun SearchIndexBentoRow(
    enabledCategories: Set<SearchCategory>,
    onCategoryToggled: (SearchCategory, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "SEARCH INDEX",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        val categories =
            listOf(
                SearchCategory.APPS to "Apps",
                SearchCategory.SETTINGS to "Settings",
                SearchCategory.CONTACTS to "Contacts",
                SearchCategory.FILES to "Files",
            )

        val chunked = categories.chunked(2)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            chunked.forEach { rowCategories ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowCategories.forEach { (cat, title) ->
                        val isChecked = enabledCategories.contains(cat)
                        Surface(
                            onClick = { onCategoryToggled(cat, !isChecked) },
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .semantics { role = Role.Switch },
                            shape = RoundedCornerShape(24.dp),
                            color =
                                if (isChecked) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isChecked) {
                                                    NothingRed
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                            ),
                                )
                                Column {
                                    Text(
                                        text = title,
                                        fontSize = 15.sp,
                                        fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                        color =
                                            if (isChecked) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isChecked) "Active" else "Off",
                                        fontSize = 12.sp,
                                        color =
                                            if (isChecked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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
private fun GestureAndSensitivityBento(
    selectedGesture: GestureType,
    selectedSensitivity: GestureSensitivity,
    onGestureSelected: (GestureType) -> Unit,
    onSensitivityChanged: (GestureSensitivity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thresholdDisplay =
        when (selectedGesture) {
            GestureType.DOUBLE_CHOP ->
                when (selectedSensitivity) {
                    GestureSensitivity.LOW -> "16.0 m/s²"
                    GestureSensitivity.MEDIUM -> "11.5 m/s²"
                    GestureSensitivity.HIGH -> "8.0 m/s²"
                }
            GestureType.DOUBLE_WRIST_TWIST ->
                when (selectedSensitivity) {
                    GestureSensitivity.LOW -> "8.5 rad/s"
                    GestureSensitivity.MEDIUM -> "6.5 rad/s"
                    GestureSensitivity.HIGH -> "4.8 rad/s"
                }
        }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Trigger Gesture",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = thresholdDisplay,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.surfaceVariant,
            )

            val gestures =
                listOf(
                    GestureType.DOUBLE_CHOP to Pair("Double Chop", "Two crisp downward chops"),
                    GestureType.DOUBLE_WRIST_TWIST to Pair("Wrist Twist", "Two quick wrist rotations"),
                )

            gestures.forEach { (gesture, info) ->
                val isSelected = selectedGesture == gesture
                val (title, desc) = info

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onGestureSelected(gesture) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = desc,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isSelected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier =
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(NothingRed),
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            // Sensitivity row: plain row with crisp active pill chips
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sensitivity",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sensitivities =
                        listOf(
                            GestureSensitivity.LOW to "Low",
                            GestureSensitivity.MEDIUM to "Medium",
                            GestureSensitivity.HIGH to "High",
                        )

                    sensitivities.forEach { (sens, label) ->
                        val isCurrent = selectedSensitivity == sens
                        Surface(
                            onClick = { onSensitivityChanged(sens) },
                            shape = RoundedCornerShape(50),
                            color =
                                if (isCurrent) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    Color.Transparent
                                },
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp, minWidth = 48.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color =
                                        if (isCurrent) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorLabBento(
    gestureType: GestureType,
    sensitivity: GestureSensitivity,
    isPracticeMode: Boolean,
    livePracticeReading: () -> Float = { 0f },
    lastPracticeTrigger: PracticeTriggerEvent?,
    onTogglePracticeMode: (Boolean) -> Unit,
    onSimulatePracticeTrigger: () -> Unit,
    isDeveloperUnlocked: Boolean,
    isRecordingCsv: Boolean,
    recordedSampleCount: Int,
    onStartCsvRecording: () -> Unit,
    onStopAndShareCsv: () -> Unit,
    modifier: Modifier = Modifier,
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
    val unitLabel = if (gestureType == GestureType.DOUBLE_CHOP) "m/s²" else "rad/s"

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(if (isPracticeMode) NothingRed else MaterialTheme.colorScheme.outline),
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = "Sensor Lab",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = "Test chop & twist without opening overlay",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isPracticeMode,
                    onCheckedChange = onTogglePracticeMode,
                    colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = NothingRed,
                        ),
                )
            }

            AnimatedVisibility(visible = isPracticeMode) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 24-Column × 3-Row Canvas Dot-Matrix Visualizer
                    DotMatrixVisualizer(
                        progress = { (livePracticeReading() / targetThreshold).coerceIn(0f, 1f) },
                        modifier = Modifier.padding(vertical = 4.dp),
                    )

                    // Readout & Trigger Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SensorReadingReadout(
                            readingProvider = livePracticeReading,
                            unitLabel = unitLabel,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (lastPracticeTrigger != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = NothingRed.copy(alpha = 0.15f),
                            ) {
                                Text(
                                    text = "Triggered!",
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style =
                                        MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = NothingRed,
                                        ),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Text(
                                text = "Ready",
                                style =
                                    MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                maxLines = 1,
                            )
                        }
                    }

                    // Action Pill Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSimulatePracticeTrigger,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = "Simulate Trigger",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (isDeveloperUnlocked) {
                            if (!isRecordingCsv) {
                                Button(
                                    onClick = onStartCsvRecording,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(50),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = NothingRed,
                                            contentColor = Color.White,
                                        ),
                                ) {
                                    Text(
                                        text = "Record CSV",
                                        style =
                                            MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Button(
                                    onClick = onStopAndShareCsv,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(50),
                                    colors =
                                        ButtonDefaults.buttonColors(
                                            containerColor = NothingRed,
                                            contentColor = Color.White,
                                        ),
                                ) {
                                    Text(
                                        text = "Stop ($recordedSampleCount)",
                                        style =
                                            MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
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
private fun SystemDiagnosticsBento(
    isServiceRunning: Boolean,
    isSensorListening: Boolean,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusSummary =
        when {
            isServiceRunning && isSensorListening -> "ACTIVE · LISTENING"
            isServiceRunning -> "ACTIVE · IDLE"
            else -> "STANDBY"
        }

    Surface(
        onClick = onOpenDiagnostics,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isServiceRunning) NothingRed else MaterialTheme.colorScheme.outlineVariant),
                    )
                    Text(
                        text = "System Diagnostics",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "Live states, background launch test, and event log",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = statusSummary,
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.5.sp,
                            ),
                        color =
                            if (isServiceRunning) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        maxLines = 1,
                    )
                    Text(
                        text = "↗",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorReadingReadout(
    readingProvider: () -> Float,
    unitLabel: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = String.format(Locale.US, "%.1f %s", readingProvider(), unitLabel),
        style =
            MaterialTheme.typography.titleMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DotMatrixVisualizer(
    progress: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accentRed: Color = NothingRed,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(28.dp),
    ) {
        val cols = 24
        val rows = 3
        val dotRadius = 2.8.dp.toPx()
        val totalActiveCols = (progress() * cols).toInt().coerceIn(0, cols)
        val colSpacing = (size.width - 2 * dotRadius) / (cols - 1).coerceAtLeast(1)
        val rowSpacing = (size.height - 2 * dotRadius) / (rows - 1).coerceAtLeast(1)

        for (c in 0 until cols) {
            val isColActive = c < totalActiveCols
            val isPeakZone = c >= (cols - 5)
            val dotColor =
                when {
                    !isColActive -> inactiveColor
                    isPeakZone -> accentRed
                    else -> activeColor
                }
            val colIndex = if (isRtl) (cols - 1 - c) else c
            val cx = dotRadius + colIndex * colSpacing
            for (r in 0 until rows) {
                val cy = dotRadius + r * rowSpacing
                drawCircle(
                    color = dotColor,
                    radius = dotRadius,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

@Composable
private fun DotMatrixHeaderGlyph(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Canvas(modifier = modifier.size(16.dp)) {
        val rows = 5
        val cols = 5
        val dotRadius = 1.3.dp.toPx()
        val colSpacing = (size.width - 2 * dotRadius) / (cols - 1)
        val rowSpacing = (size.height - 2 * dotRadius) / (rows - 1)

        // 5x5 iconic glyph: top & bottom bars with open center
        val pattern =
            arrayOf(
                intArrayOf(0, 1, 1, 1, 0),
                intArrayOf(1, 0, 0, 0, 1),
                intArrayOf(1, 0, 0, 0, 0),
                intArrayOf(1, 0, 0, 0, 1),
                intArrayOf(0, 1, 1, 1, 0),
            )

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val isActive = pattern[r][c] == 1
                drawCircle(
                    color = if (isActive) activeColor else inactiveColor.copy(alpha = 0.35f),
                    radius = dotRadius,
                    center = Offset(dotRadius + c * colSpacing, dotRadius + r * rowSpacing),
                )
            }
        }
    }
}

@Composable
private fun DeveloperLabHeader(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(modifier = Modifier.size(12.dp)) {
            val rows = 5
            val cols = 5
            val dotRadius = 1.0.dp.toPx()
            val colSpacing = (size.width - 2 * dotRadius) / (cols - 1)
            val rowSpacing = (size.height - 2 * dotRadius) / (rows - 1)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val isCenter = r in 1..3 && c in 1..3
                    val color = if (isCenter) NothingRed else Color(0xFF8A8D93).copy(alpha = 0.35f)
                    drawCircle(
                        color = color,
                        radius = dotRadius,
                        center = Offset(dotRadius + c * colSpacing, dotRadius + r * rowSpacing),
                    )
                }
            }
        }
        Text(
            text = "DEVELOPER LAB",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NothingFooter(
    isDeveloperUnlocked: Boolean,
    feedbackText: String?,
    onFooterTapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onFooterTapped)
                .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = feedbackText != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = feedbackText ?: "",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    color = if (isDeveloperUnlocked) NothingRed else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (isDeveloperUnlocked) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(NothingRed),
                )
                Text(
                    text = "DEV LAB ACTIVE",
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp,
                        ),
                    color = NothingRed,
                )
            }
        }

        Text(
            text = "ChopChop · Nothing OS Edition",
            style =
                MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ChopChopTheme {
        SettingsScreen(
            uiState = SettingsUiState(),
            onGestureSelected = {},
            onSensitivityChanged = {},
            onCategoryToggled = { _, _ -> },
            onThemeModeSelected = {},
            onDynamicColorToggled = {},
        )
    }
}
