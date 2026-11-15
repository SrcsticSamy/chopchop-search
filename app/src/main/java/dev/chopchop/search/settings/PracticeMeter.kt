package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.theme.StatusHealthy
import dev.chopchop.search.theme.StatusWarning
import java.util.Locale

val PracticeTriggerEvent.gestureType: GestureType
    get() = gesture

@Composable
internal fun DotMatrixVisualizer(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    accentColor: Color = StatusHealthy,
) {
    val isRtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Canvas(modifier = modifier.fillMaxWidth().height(28.dp).testTag("dot_matrix_visualizer")) {
        val dotR = 2.8.dp.toPx()
        val activeCols = (progress * 24).toInt().coerceIn(0, 24)
        val colDx = (size.width - 2 * dotR) / 23
        val rowDx = (size.height - 2 * dotR) / 2
        for (c in 0 until 24) {
            val color =
                when {
                    c >= activeCols -> inactiveColor
                    c >= 19 -> accentColor
                    else -> activeColor
                }
            val cx = dotR + (if (isRtl) 23 - c else c) * colDx
            for (r in 0 until 3) drawCircle(color, dotR, Offset(cx, dotR + r * rowDx))
        }
    }
}

@Composable
internal fun GesturePracticePanel(
    gestureType: GestureType,
    sensitivity: GestureSensitivity,
    isPracticeMode: Boolean,
    isSensorReady: Boolean,
    livePracticeReading: () -> Float,
    lastPracticeTrigger: PracticeTriggerEvent?,
    onTogglePracticeMode: (Boolean) -> Unit,
    onSimulateTrigger: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Practice gesture",
    inactiveHint: String = "Turn on ChopChop above to test live sensor, or tap Test trigger.",
) {
    val threshold = if (gestureType == GestureType.DOUBLE_CHOP) sensitivity.thresholdMS2 else sensitivity.thresholdRadS
    val safeThreshold = if (threshold > 0f) threshold else 1f
    val progressProvider = { (livePracticeReading() / safeThreshold).coerceIn(0f, 1f) }
    val isTriggered = lastPracticeTrigger != null

    Surface(
        modifier = modifier.fillMaxWidth().testTag("gesture_practice_panel"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                    val dotColor =
                        when {
                            !isPracticeMode -> MaterialTheme.colorScheme.outline
                            isTriggered || isSensorReady -> StatusHealthy
                            else -> StatusWarning
                        }
                    Box(modifier = Modifier.size(9.dp).background(dotColor, CircleShape).testTag("practice_mode_indicator"))
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        val hint = "Test ${gestureType.label.lowercase(Locale.ROOT)} without opening overlay"
                        Text(
                            hint,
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
                    modifier = Modifier.testTag("practice_mode_switch"),
                    colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                )
            }

            AnimatedVisibility(visible = isPracticeMode) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DotMatrixVisualizer(
                        progress = progressProvider(),
                        modifier = Modifier.padding(vertical = 4.dp),
                        accentColor = StatusHealthy,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val percent = (progressProvider() * 100).toInt()
                        Text(
                            text = "$percent%",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sensor_reading_readout"),
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = gestureType.label.lowercase(Locale.ROOT)
                        val trigger = lastPracticeTrigger?.gestureType?.label
                        val (statusText, statusTag) =
                            when {
                                isTriggered -> "Detected $trigger!" to "practice_trigger_pill"
                                isSensorReady -> "Listening for $label..." to "practice_listening_status"
                                else -> "Standby" to "practice_standby_status"
                            }
                        val statusColor = if (isTriggered || isSensorReady) StatusHealthy else StatusWarning

                        if (isTriggered) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.15f),
                                modifier = Modifier.testTag(statusTag),
                            ) {
                                val padMod = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                Text(statusText, modifier = padMod, color = statusColor, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        } else {
                            Text(
                                statusText,
                                color = statusColor,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                modifier = Modifier.testTag(statusTag),
                            )
                        }
                    }

                    if (!isSensorReady) {
                        Text(inactiveHint, color = StatusWarning, fontSize = 12.sp, modifier = Modifier.testTag("practice_inactive_hint"))
                    }

                    val btnMod = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("simulate_trigger_button")
                    OutlinedButton(onClick = onSimulateTrigger, modifier = btnMod, shape = RoundedCornerShape(50)) {
                        Text("Test trigger", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}
