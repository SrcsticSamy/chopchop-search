package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.theme.SignalRed
import java.util.Locale

val PracticeTriggerEvent.gestureType: GestureType
    get() = gesture

@Composable
internal fun DotMatrixVisualizer(
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurface,
    inactiveColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    accentColor: Color = SignalRed,
) {
    val isRtl = LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Canvas(modifier = modifier.fillMaxWidth().height(28.dp).testTag("dot_matrix_visualizer")) {
        val progress = progressProvider()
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
    modifier: Modifier = Modifier,
    title: String? = null,
    inactiveHint: String? = null,
) {
    val resolvedTitle = title ?: stringResource(R.string.practice_title)
    val resolvedInactiveHint = inactiveHint ?: stringResource(R.string.practice_inactive_hint)
    val gestureLabel = stringResource(gestureType.labelRes)
    val threshold = if (gestureType == GestureType.DOUBLE_CHOP) sensitivity.thresholdMS2 else sensitivity.thresholdRadS
    val safeThreshold = if (threshold > 0f) threshold else 1f
    val progressProvider =
        androidx.compose.runtime.remember(livePracticeReading, safeThreshold) {
            { (livePracticeReading() / safeThreshold).coerceIn(0f, 1f) }
        }
    val isTriggered = lastPracticeTrigger != null
    val isActivelyPracticing = isPracticeMode && (isSensorReady || isTriggered)

    Surface(
        modifier = modifier.fillMaxWidth().testTag("gesture_practice_panel"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        if (isActivelyPracticing) {
                            SignalRed
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    Box(modifier = Modifier.size(9.dp).background(dotColor, CircleShape).testTag("practice_mode_indicator"))
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            resolvedTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        val hint = stringResource(R.string.practice_subtitle, gestureLabel.lowercase(Locale.getDefault()))
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodySmall,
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
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                )
            }

            AnimatedVisibility(visible = isPracticeMode) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    DotMatrixVisualizer(
                        progressProvider = progressProvider,
                        modifier = Modifier.padding(vertical = 4.dp),
                        accentColor = SignalRed,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PracticePercentLabel(progressProvider = progressProvider)
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = gestureLabel.lowercase(Locale.getDefault())
                        val trigger = lastPracticeTrigger?.gestureType?.let { stringResource(it.labelRes) }
                        val (statusText, statusTag) =
                            when {
                                isTriggered -> stringResource(R.string.practice_detected, trigger.orEmpty()) to "practice_trigger_pill"
                                isSensorReady -> stringResource(R.string.practice_listening, label) to "practice_listening_status"
                                else -> stringResource(R.string.practice_standby) to "practice_standby_status"
                            }

                        if (isTriggered) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = SignalRed,
                                modifier = Modifier.testTag(statusTag),
                            ) {
                                Text(
                                    text = statusText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        } else {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (isSensorReady) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                maxLines = 1,
                                modifier = Modifier.testTag(statusTag),
                            )
                        }
                    }

                    if (!isSensorReady) {
                        Text(
                            text = resolvedInactiveHint,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("practice_inactive_hint"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticePercentLabel(
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val percent = (progressProvider() * 100).toInt()
    Text(
        text = stringResource(R.string.practice_percent_format, percent),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.testTag("sensor_reading_readout"),
        maxLines = 1,
    )
}
