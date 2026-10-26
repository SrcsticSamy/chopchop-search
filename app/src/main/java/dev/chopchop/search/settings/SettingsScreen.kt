package dev.chopchop.search.settings

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import dev.chopchop.search.theme.ChopChopTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Main Settings screen for configuring ChopChop Search.
 *
 * FE Analogy: Settings page component displaying controlled form components
 * connected to store dispatchers via props (UDF pattern).
 */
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
) {
    val scrollState = rememberScrollState()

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

            // Section 4: Interactive Practice Card (Placeholder per M1)
            PracticePlaceholderCard(
                currentGesture = uiState.userSettings.selectedGesture,
            )

            // Section 5: Search Categories
            SearchCategoriesCard(
                enabledCategories = uiState.userSettings.enabledCategories,
                onCategoryToggled = onCategoryToggled,
            )

            // Section 5: Theming & Appearance
            AppearanceCard(
                themeMode = uiState.userSettings.themeMode,
                dynamicColor = uiState.userSettings.dynamicColor,
                onThemeModeSelected = onThemeModeSelected,
                onDynamicColorToggled = onDynamicColorToggled,
            )

            // Section 6: App Info
            AppInfoFooter()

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
                text = "Select the physical motion that summons the search overlay.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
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
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = gesture.label,
                                style = MaterialTheme.typography.bodyMedium,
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
    val sliderValue =
        when (selectedSensitivity) {
            GestureSensitivity.LOW -> 0f
            GestureSensitivity.MEDIUM -> 1f
            GestureSensitivity.HIGH -> 2f
        }
    var dragValue by remember(selectedSensitivity) { mutableStateOf(sliderValue) }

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
                    text = "Chop Sensitivity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = "Higher sensitivity triggers with a lighter chop. Lower sensitivity requires a firmer chop.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            Slider(
                value = dragValue,
                onValueChange = { value ->
                    dragValue = value
                    val newSensitivity =
                        when (value.roundToInt()) {
                            0 -> GestureSensitivity.LOW
                            1 -> GestureSensitivity.MEDIUM
                            else -> GestureSensitivity.HIGH
                        }
                    if (newSensitivity != selectedSensitivity) {
                        onSensitivityChanged(newSensitivity)
                    }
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
                    val isSelected = sensitivity == selectedSensitivity
                    val labelText =
                        when (sensitivity) {
                            GestureSensitivity.LOW -> "Low (Firm)"
                            GestureSensitivity.MEDIUM -> "Medium"
                            GestureSensitivity.HIGH -> "High (Light)"
                        }
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color =
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        modifier =
                            Modifier
                                .clickable { onSensitivityChanged(sensitivity) }
                                .padding(vertical = 4.dp, horizontal = 8.dp),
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
    selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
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
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "Test Search Overlay",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Text(
                text = "Open the translucent Spotlight overlay to test app querying, keyboard autofocus, and window blur.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Background Motion Service",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = if (isServiceRunning) "Running (${selectedGesture.label} active)" else "Stopped",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = onToggleService,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onRequestOverlayPermission,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Allow Display Over Other Apps",
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onOpenOverlay,
                modifier = Modifier.fillMaxWidth(),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Open Search Overlay",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PracticePlaceholderCard(currentGesture: GestureType) {
    var isSimulating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Vibration,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Gesture Practice",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text =
                    "Practice your ${currentGesture.label} motion. " +
                        "Real-time accelerometer stream and haptic calibration will activate in Milestone 6.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            OutlinedButton(
                onClick = {
                    isSimulating = true
                    scope.launch {
                        delay(1200)
                        isSimulating = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSimulating,
            ) {
                Text(if (isSimulating) "Simulating motion trigger..." else "Test Motion Confirmation")
            }

            AnimatedVisibility(visible = isSimulating) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${currentGesture.label} confirmed (Peak > 22 m/s²)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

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
                text = "Choose which local content categories are indexed by ChopChop.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )

            SearchCategory.entries.forEachIndexed { index, category ->
                val isChecked = enabledCategories.contains(category)
                val description =
                    when (category) {
                        SearchCategory.APPS -> "Installed apps and launcher activities"
                        SearchCategory.CONTACTS -> "Contacts with direct phone and SMS actions"
                        SearchCategory.FILES -> "Documents, PDFs, and downloads on storage"
                    }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onCategoryToggled(category, !isChecked) }
                            .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = isChecked,
                        onCheckedChange = { onCategoryToggled(category, it) },
                    )
                }

                if (index < SearchCategory.entries.size - 1) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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
                text = "Theme mode and Material You dynamic color options.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    val isSelected = mode == themeMode
                    FilterChip(
                        selected = isSelected,
                        onClick = { onThemeModeSelected(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onDynamicColorToggled(!dynamicColor) }
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dynamic Color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Derive theme palette from wallpaper on Android 12+",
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
private fun AppInfoFooter() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                )
                Text(
                    text = "ChopChop Search v1.0.0",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Privacy Guarantee: 0% network usage. Zero INTERNET permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Preview(name = "Light Mode", showBackground = true)
@Composable
private fun SettingsScreenPreviewLight() {
    ChopChopTheme(themeMode = ThemeMode.LIGHT) {
        SettingsScreen(
            uiState = SettingsUiState(userSettings = UserSettings()),
            onGestureSelected = {},
            onSensitivityChanged = {},
            onCategoryToggled = { _, _ -> },
            onThemeModeSelected = {},
            onDynamicColorToggled = {},
            onOpenOverlay = {},
        )
    }
}

@Preview(
    name = "Dark Mode",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsScreenPreviewDark() {
    ChopChopTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
            uiState = SettingsUiState(userSettings = UserSettings()),
            onGestureSelected = {},
            onSensitivityChanged = {},
            onCategoryToggled = { _, _ -> },
            onThemeModeSelected = {},
            onDynamicColorToggled = {},
            onOpenOverlay = {},
        )
    }
}
