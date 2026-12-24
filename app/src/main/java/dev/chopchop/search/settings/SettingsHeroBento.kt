package dev.chopchop.search.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.ThemeMode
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
            DeviceReadiness.READY ->
                stringResource(R.string.hero_readiness_ready_pill) to
                    stringResource(R.string.hero_readiness_ready_sub)
            DeviceReadiness.NEEDS_PERMISSION ->
                stringResource(R.string.hero_readiness_needs_perm_pill) to
                    stringResource(R.string.hero_readiness_needs_perm_sub)
            DeviceReadiness.SENSOR_INACTIVE ->
                stringResource(R.string.hero_readiness_sensor_inactive_pill) to
                    stringResource(R.string.hero_readiness_sensor_inactive_sub)
            DeviceReadiness.STANDBY ->
                stringResource(R.string.hero_readiness_standby_pill) to
                    stringResource(R.string.hero_readiness_standby_sub)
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
    val gestureLabel = stringResource(selectedGesture.shortLabelRes)
    val sensitivityLabel = stringResource(selectedSensitivity.labelRes)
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
                    text = stringResource(R.string.hero_motion_engine_title),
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
                            text = stringResource(R.string.hero_fix_overlay_permission),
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
                            text = stringResource(R.string.hero_gesture_sensitivity_summary, gestureLabel, sensitivityLabel),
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
