package dev.chopchop.search.diagnostics

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal fun DrawScope.drawCardRowOutline(
    isFirst: Boolean,
    isLast: Boolean,
    cornerRadius: Dp,
    color: Color,
) {
    val strokePx = 1.dp.toPx()
    val half = strokePx / 2f
    val r = cornerRadius.toPx()
    val stroke = Stroke(width = strokePx)
    when {
        isFirst && isLast ->
            drawRoundRect(
                color = color,
                topLeft = Offset(half, half),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(r - half, r - half),
                style = stroke,
            )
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
            drawPath(path, color = color, style = stroke)
        }
        isLast -> {
            val path =
                Path().apply {
                    moveTo(half, 0f)
                    lineTo(half, size.height - r)
                    arcTo(Rect(half, size.height - 2 * r + half, 2 * r - half, size.height - half), 180f, -90f, false)
                    lineTo(size.width - r, size.height - half)
                    arcTo(
                        Rect(size.width - 2 * r + half, size.height - 2 * r + half, size.width - half, size.height - half),
                        90f,
                        -90f,
                        false,
                    )
                    lineTo(size.width - half, 0f)
                }
            drawPath(path, color = color, style = stroke)
        }
        else -> {
            drawLine(color, Offset(half, 0f), Offset(half, size.height), strokeWidth = strokePx)
            drawLine(color, Offset(size.width - half, 0f), Offset(size.width - half, size.height), strokeWidth = strokePx)
        }
    }
}
