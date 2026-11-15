package dev.chopchop.search.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.theme.StatusAttention
import dev.chopchop.search.theme.StatusHealthy
import dev.chopchop.search.theme.StatusWarning

@Composable
internal fun BentoHeroRow(
    readiness: DeviceReadiness,
    isServiceRunning: Boolean,
    onToggleService: (Boolean) -> Unit,
    onOpenOverlay: () -> Unit,
    onFixOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (pillLabel, indicatorColor, subtitleText) =
        when (readiness) {
            DeviceReadiness.READY ->
                Triple("Ready", StatusHealthy, "Listening · screen on only")
            DeviceReadiness.NEEDS_PERMISSION ->
                Triple("Needs permission", StatusAttention, "Overlay permission required")
            DeviceReadiness.SENSOR_INACTIVE ->
                Triple("Sensors paused", StatusWarning, "Service on · waiting for sensors")
            DeviceReadiness.STANDBY ->
                Triple("Standby", MaterialTheme.colorScheme.outline, "Tap switch to activate")
        }

    Row(
        modifier =
            modifier
                .testTag("bento_hero_row")
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left Tile: Master Motion Engine Readiness Hero Tile
        Surface(
            modifier =
                Modifier
                    .weight(1.25f)
                    .fillMaxHeight()
                    .heightIn(min = 152.dp)
                    .semantics { role = Role.Switch }
                    .testTag("motion_engine_hero_tile")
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
                    Surface(
                        modifier = Modifier.testTag("hero_readiness_pill"),
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(indicatorColor),
                            )
                            Text(
                                text = pillLabel,
                                style =
                                    MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        letterSpacing = 0.3.sp,
                                    ),
                                color =
                                    if (readiness == DeviceReadiness.STANDBY) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Switch(
                        checked = isServiceRunning,
                        onCheckedChange = onToggleService,
                        modifier = Modifier.testTag("motion_engine_switch"),
                        colors =
                            SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                            ),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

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
                        text = subtitleText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (readiness == DeviceReadiness.NEEDS_PERMISSION) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onFixOverlayPermission,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .testTag("fix_overlay_permission_button"),
                            shape = RoundedCornerShape(50),
                            colors =
                                ButtonDefaults.buttonColors(
                                    containerColor = StatusAttention,
                                    contentColor = Color.White,
                                ),
                        ) {
                            Text(
                                text = "Fix overlay permission",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Right Tile: Quick Search Launcher
        Surface(
            onClick = onOpenOverlay,
            modifier =
                Modifier
                    .weight(0.75f)
                    .fillMaxHeight()
                    .heightIn(min = 152.dp)
                    .testTag("quick_search_launcher_tile"),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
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
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val dotRadius = 2.dp.toPx()
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.25f, size.height * 0.25f))
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.65f, size.height * 0.25f))
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.25f, size.height * 0.65f))
                        drawCircle(glyphColor, dotRadius, center = Offset(size.width * 0.8f, size.height * 0.8f))
                    }
                    Text(
                        text = "↗",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column {
                    Text(
                        text = "Search",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Open overlay",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
