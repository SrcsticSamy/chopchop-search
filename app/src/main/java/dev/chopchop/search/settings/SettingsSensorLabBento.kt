package dev.chopchop.search.settings

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.theme.NothingRed
import java.util.Locale

@Composable
internal fun DeveloperLabHeader(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("developer_lab_header"),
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
internal fun SensorLabBento(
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
        when (gestureType to sensitivity) {
            GestureType.DOUBLE_CHOP to GestureSensitivity.LOW -> 16.0f
            GestureType.DOUBLE_CHOP to GestureSensitivity.MEDIUM -> 11.5f
            GestureType.DOUBLE_CHOP to GestureSensitivity.HIGH -> 8.0f
            GestureType.DOUBLE_WRIST_TWIST to GestureSensitivity.LOW -> 8.5f
            GestureType.DOUBLE_WRIST_TWIST to GestureSensitivity.MEDIUM -> 6.5f
            GestureType.DOUBLE_WRIST_TWIST to GestureSensitivity.HIGH -> 4.8f
            else -> 10.0f
        }
    val unitLabel = if (gestureType == GestureType.DOUBLE_CHOP) "m/s²" else "rad/s"

    Surface(
        modifier = modifier.fillMaxWidth().testTag("sensor_lab_bento"),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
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
                    modifier = Modifier.testTag("practice_mode_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = NothingRed),
                )
            }

            AnimatedVisibility(visible = isPracticeMode) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DotMatrixVisualizer(
                        progress = { (livePracticeReading() / targetThreshold).coerceIn(0f, 1f) },
                        modifier = Modifier.padding(vertical = 4.dp),
                    )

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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSimulatePracticeTrigger,
                            modifier = Modifier.weight(1f).testTag("simulate_trigger_button"),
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
                            val buttonText = if (!isRecordingCsv) "Record CSV" else "Stop ($recordedSampleCount)"
                            val buttonClick = if (!isRecordingCsv) onStartCsvRecording else onStopAndShareCsv
                            val buttonTag = if (!isRecordingCsv) "record_csv_button" else "stop_csv_button"
                            Button(
                                onClick = buttonClick,
                                modifier = Modifier.weight(1f).testTag(buttonTag),
                                shape = RoundedCornerShape(50),
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = NothingRed,
                                        contentColor = Color.White,
                                    ),
                            ) {
                                Text(
                                    text = buttonText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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
        modifier = modifier.testTag("sensor_reading_readout"),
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
                .height(28.dp)
                .testTag("dot_matrix_visualizer"),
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
                drawCircle(color = dotColor, radius = dotRadius, center = Offset(cx, cy))
            }
        }
    }
}
