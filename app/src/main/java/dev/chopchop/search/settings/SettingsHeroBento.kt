package dev.chopchop.search.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.theme.ChopChopIcons
import dev.chopchop.search.theme.SignalRed

@Composable
internal fun BentoHeroRow(
    readiness: DeviceReadiness,
    isServiceRunning: Boolean,
    themeMode: ThemeMode,
    selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
    selectedSensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    onToggleService: (Boolean) -> Unit,
    onOpenOverlay: () -> Unit,
    onFixOverlayPermission: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.testTag("bento_hero_row").fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MotionEngineHeroTile(
            readiness = readiness,
            isServiceRunning = isServiceRunning,
            selectedGesture = selectedGesture,
            selectedSensitivity = selectedSensitivity,
            onToggleService = onToggleService,
            onFixOverlayPermission = onFixOverlayPermission,
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
        )

        Column(
            modifier = Modifier.weight(0.9f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickSearchLauncherTile(
                onOpenOverlay = onOpenOverlay,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            ThemeModePillTile(
                themeMode = themeMode,
                onSelectThemeMode = onSelectThemeMode,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun MotionEngineHeroTile(
    readiness: DeviceReadiness,
    isServiceRunning: Boolean,
    selectedGesture: GestureType,
    selectedSensitivity: GestureSensitivity,
    onToggleService: (Boolean) -> Unit,
    onFixOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPermissionMissing = readiness == DeviceReadiness.NEEDS_PERMISSION
    val colors = MaterialTheme.colorScheme
    val (pillLabel, subtitleText) =
        when (readiness) {
            DeviceReadiness.READY -> "Ready" to "Listening · screen on only"
            DeviceReadiness.NEEDS_PERMISSION -> "Needs permission" to "Overlay permission required"
            DeviceReadiness.SENSOR_INACTIVE -> "Sensors paused" to "Service on · waiting for sensors"
            DeviceReadiness.STANDBY -> "Standby" to "Tap switch to activate"
        }
    val pillContainerColor = if (isPermissionMissing) SignalRed else colors.surfaceContainerHigh
    val pillContentColor =
        when {
            isPermissionMissing -> Color.White
            readiness == DeviceReadiness.STANDBY -> colors.onSurfaceVariant
            else -> colors.onSurface
        }
    val pillDotColor =
        when {
            isPermissionMissing -> Color.White
            readiness == DeviceReadiness.READY -> SignalRed
            readiness == DeviceReadiness.SENSOR_INACTIVE -> colors.onSurfaceVariant
            else -> colors.outline
        }
    val gestureLabel = if (selectedGesture == GestureType.DOUBLE_WRIST_TWIST) "Wrist Twist" else selectedGesture.label
    val tileModifier =
        if (isPermissionMissing) {
            modifier.testTag("motion_engine_hero_tile")
        } else {
            modifier
                .clip(MaterialTheme.shapes.large)
                .toggleable(
                    value = isServiceRunning,
                    role = Role.Switch,
                    onValueChange = onToggleService,
                ).testTag("motion_engine_hero_tile")
        }

    Surface(
        modifier = tileModifier,
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.weight(1f, fill = false).testTag("hero_readiness_pill"),
                    shape = RoundedCornerShape(50),
                    color = pillContainerColor,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(pillDotColor))
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = pillContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Switch(
                    checked = isServiceRunning,
                    onCheckedChange = if (isPermissionMissing) onToggleService else null,
                    modifier = Modifier.testTag("motion_engine_switch"),
                    colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = SignalRed,
                            checkedBorderColor = SignalRed,
                            uncheckedThumbColor = colors.onSurfaceVariant,
                            uncheckedTrackColor = colors.surfaceContainerHigh,
                            uncheckedBorderColor = colors.outlineVariant,
                        ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column {
                Text(
                    text = "Motion Engine",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (isPermissionMissing) {
                    Button(
                        onClick = onFixOverlayPermission,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("fix_overlay_permission_button"),
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = Color.White),
                    ) {
                        Text(
                            text = "Fix overlay permission",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceContainer,
                    ) {
                        Text(
                            text = "$gestureLabel · ${selectedSensitivity.label}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSearchLauncherTile(
    onOpenOverlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onOpenOverlay,
        modifier = modifier.testTag("quick_search_launcher_tile"),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val glyphColor = colors.onSurfaceVariant
                Canvas(modifier = Modifier.size(16.dp)) {
                    val dotRadius = 1.8.dp.toPx()
                    drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.25f, size.height * 0.25f))
                    drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.65f, size.height * 0.25f))
                    drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.25f, size.height * 0.65f))
                    drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.8f, size.height * 0.8f))
                }
                Icon(
                    imageVector = ChopChopIcons.OpenInNew,
                    contentDescription = null,
                    tint = glyphColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column {
                Text(
                    text = "Search",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Open overlay",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ThemeModePillTile(
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.testTag("theme_selector_tile"),
        shape = MaterialTheme.shapes.large,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Theme",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(50), color = colors.surfaceContainerHigh) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val isSelected = themeMode == mode
                        Surface(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 32.dp)
                                    .clip(RoundedCornerShape(50))
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { onSelectThemeMode(mode) },
                                    ).testTag("theme_mode_${mode.name.lowercase()}"),
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) colors.primary else Color.Transparent,
                        ) {
                            Box(modifier = Modifier.padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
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
