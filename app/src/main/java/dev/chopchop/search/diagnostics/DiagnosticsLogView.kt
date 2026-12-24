package dev.chopchop.search.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chopchop.search.R
import dev.chopchop.search.theme.LocalIsDarkTheme
import dev.chopchop.search.theme.SignalRed
import dev.chopchop.search.theme.SignalRedTextDark
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WarnBadgeBgLight = Color(0xFFFFFBEB)
private val WarnBadgeTextLight = Color(0xFF92400E)
private val WarnBadgeBgDark = Color(0xFF292110)
private val WarnBadgeTextDark = Color(0xFFFBBF24)

@Composable
internal fun EventLogHeader(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("event_log_header"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.diagnostics_event_log_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun LogEntryCardRow(
    entry: DiagnosticsEntry,
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier = Modifier,
) {
    val cornerRadius = 20.dp
    val shape =
        when {
            isFirst && isLast -> RoundedCornerShape(cornerRadius)
            isFirst -> RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius)
            isLast -> RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius)
            else -> RectangleShape
        }
    val borderColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .drawWithContent {
                    drawContent()
                    val strokePx = 1.dp.toPx()
                    val half = strokePx / 2f
                    val r = cornerRadius.toPx()
                    val stroke = Stroke(width = strokePx)
                    when {
                        isFirst && isLast -> {
                            drawRoundRect(
                                color = borderColor,
                                topLeft = Offset(half, half),
                                size =
                                    androidx.compose.ui.geometry
                                        .Size(size.width - strokePx, size.height - strokePx),
                                cornerRadius =
                                    androidx.compose.ui.geometry
                                        .CornerRadius(r - half, r - half),
                                style = stroke,
                            )
                        }
                        isFirst -> {
                            val path =
                                Path().apply {
                                    moveTo(half, size.height)
                                    lineTo(half, r)
                                    arcTo(Rect(half, half, 2 * r - half, 2 * r - half), 180f, 90f, false)
                                    lineTo(size.width - r, half)
                                    arcTo(Rect(size.width - 2 * r + half, half, size.width - half, 2 * r - half), 270f, 90f, false)
                                    lineTo(size.width - half, size.height)
                                }
                            drawPath(path, color = borderColor, style = stroke)
                        }
                        isLast -> {
                            val path =
                                Path().apply {
                                    moveTo(half, 0f)
                                    lineTo(half, size.height - r)
                                    arcTo(
                                        Rect(half, size.height - 2 * r + half, 2 * r - half, size.height - half),
                                        180f,
                                        -90f,
                                        false,
                                    )
                                    lineTo(size.width - r, size.height - half)
                                    arcTo(
                                        Rect(
                                            size.width - 2 * r + half,
                                            size.height - 2 * r + half,
                                            size.width - half,
                                            size.height - half,
                                        ),
                                        90f,
                                        -90f,
                                        false,
                                    )
                                    lineTo(size.width - half, 0f)
                                }
                            drawPath(path, color = borderColor, style = stroke)
                        }
                        else -> {
                            drawLine(borderColor, Offset(half, 0f), Offset(half, size.height), strokeWidth = strokePx)
                            drawLine(
                                borderColor,
                                Offset(size.width - half, 0f),
                                Offset(size.width - half, size.height),
                                strokeWidth = strokePx,
                            )
                        }
                    }
                },
    ) {
        LogEntryRow(entry = entry)
        if (!isLast) {
            HorizontalDivider(
                color = borderColor,
                thickness = 0.5.dp,
            )
        }
    }
}

@Composable
internal fun LogEntryRow(
    entry: DiagnosticsEntry,
    modifier: Modifier = Modifier,
) {
    val formattedTime = remember(entry.timestampMs) { formatLogTime(entry.timestampMs) }
    val isDark = LocalIsDarkTheme.current

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("log_entry_row")
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val (badgeBg, badgeText, badgeLabel) =
                    when (entry.level) {
                        LogLevel.INFO ->
                            Triple(
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                stringResource(R.string.diagnostics_log_level_info),
                            )
                        LogLevel.WARN ->
                            Triple(
                                if (isDark) WarnBadgeBgDark else WarnBadgeBgLight,
                                if (isDark) WarnBadgeTextDark else WarnBadgeTextLight,
                                stringResource(R.string.diagnostics_log_level_warn),
                            )
                        LogLevel.ERROR ->
                            Triple(
                                SignalRed.copy(alpha = if (isDark) 0.18f else 0.12f),
                                if (isDark) SignalRedTextDark else SignalRed,
                                stringResource(R.string.diagnostics_log_level_error),
                            )
                    }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = badgeLabel,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style =
                            MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = badgeText,
                            ),
                    )
                }

                Text(
                    text = entry.tag,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = formattedTime,
                style =
                    MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = entry.message,
            style =
                MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun EmptyLogState(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("empty_log_state"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DotMatrixSearchGlyph()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.diagnostics_empty_log_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.diagnostics_empty_log_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

internal val SEARCH_GLYPH_PATTERN =
    arrayOf(
        intArrayOf(0, 1, 1, 1, 0, 0, 0),
        intArrayOf(1, 0, 0, 0, 1, 0, 0),
        intArrayOf(1, 0, 0, 0, 1, 0, 0),
        intArrayOf(0, 1, 1, 1, 0, 0, 0),
        intArrayOf(0, 0, 0, 0, 1, 0, 0),
        intArrayOf(0, 0, 0, 0, 0, 1, 0),
        intArrayOf(0, 0, 0, 0, 0, 0, 1),
    )

@Composable
internal fun DotMatrixSearchGlyph(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    inactiveColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    Canvas(
        modifier =
            modifier
                .size(32.dp)
                .testTag("dot_matrix_search_glyph"),
    ) {
        val rows = 7
        val cols = 7
        val dotRadius = 1.3.dp.toPx()
        val colSpacing = (size.width - 2 * dotRadius) / (cols - 1)
        val rowSpacing = (size.height - 2 * dotRadius) / (rows - 1)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val isActive = SEARCH_GLYPH_PATTERN[r][c] == 1
                val color = if (isActive) activeColor else inactiveColor.copy(alpha = 0.5f)
                drawCircle(
                    color = color,
                    radius = dotRadius,
                    center = Offset(dotRadius + c * colSpacing, dotRadius + r * rowSpacing),
                )
            }
        }
    }
}

internal val logTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US).withZone(ZoneId.systemDefault())

internal fun formatLogTime(timestampMs: Long): String = logTimeFormatter.format(Instant.ofEpochMilli(timestampMs))
