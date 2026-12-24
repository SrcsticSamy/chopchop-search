package dev.chopchop.search.overlay

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Stable
internal class OverlayDismissGestureState {
    val backProgress: Animatable<Float, AnimationVector1D> = Animatable(0f)
    var backSwipeEdge: Int by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
    val dragOffsetY: Animatable<Float, AnimationVector1D> = Animatable(0f)

    fun scrimAttenuation(maxDragRangePx: Float): Float {
        val dragFraction =
            if (maxDragRangePx > 0f) {
                (-dragOffsetY.value / maxDragRangePx).coerceIn(0f, 1f)
            } else {
                0f
            }
        return (1f - backProgress.value * 0.65f) * (1f - dragFraction * 0.65f)
    }

    fun cardScale(maxDragRangePx: Float): Float {
        val dragFraction =
            if (maxDragRangePx > 0f) {
                (-dragOffsetY.value / maxDragRangePx).coerceIn(0f, 1f)
            } else {
                0f
            }
        val backScale = 1f - 0.09f * backProgress.value
        val dragScale = 1f - 0.05f * dragFraction
        return backScale * dragScale
    }

    fun cardTranslationX(nudgePx: Float): Float {
        val sign = if (backSwipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
        return sign * nudgePx * backProgress.value
    }

    fun cardTranslationY(backShiftPx: Float): Float = dragOffsetY.value + backShiftPx * backProgress.value
}

@Composable
internal fun rememberOverlayDismissGestureState(): OverlayDismissGestureState = remember { OverlayDismissGestureState() }

@Composable
internal fun OverlayPredictiveBackEffect(
    enabled: Boolean,
    gestureState: OverlayDismissGestureState,
    onDismiss: () -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    PredictiveBackHandler(enabled = enabled) { progressFlow: Flow<BackEventCompat> ->
        try {
            progressFlow.collect { backEvent ->
                gestureState.backSwipeEdge = backEvent.swipeEdge
                gestureState.backProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
            }
            currentOnDismiss()
        } catch (_: CancellationException) {
            gestureState.backProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
            )
        }
    }
}

internal fun Modifier.overlaySwipeToDismiss(
    enabled: Boolean,
    gestureState: OverlayDismissGestureState,
    onDismiss: () -> Unit,
): Modifier =
    composed {
        val density = LocalDensity.current
        val coroutineScope = rememberCoroutineScope()
        val currentOnDismiss by rememberUpdatedState(onDismiss)
        val dismissThresholdPx = with(density) { 88.dp.toPx() }
        val velocityThresholdPxPerSec = with(density) { 850.dp.toPx() }

        pointerInput(enabled, gestureState) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val velocityTracker = VelocityTracker()
                velocityTracker.addPosition(down.uptimeMillis, down.position)
                var totalDragY = 0f
                var dragStarted = false

                val dragPointer =
                    awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                        if (overSlop < 0f) {
                            change.consume()
                            dragStarted = true
                            totalDragY = overSlop
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            coroutineScope.launch { gestureState.dragOffsetY.snapTo(totalDragY) }
                        }
                    }

                if (dragPointer != null && dragStarted) {
                    val completed =
                        verticalDrag(dragPointer.id) { change ->
                            val deltaY = change.positionChange().y
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            totalDragY = (totalDragY + deltaY).coerceAtMost(0f)
                            coroutineScope.launch { gestureState.dragOffsetY.snapTo(totalDragY) }
                        }
                    val velocityY = velocityTracker.calculateVelocity().y
                    if (completed && (totalDragY < -dismissThresholdPx || velocityY < -velocityThresholdPxPerSec)) {
                        currentOnDismiss()
                    } else {
                        coroutineScope.launch {
                            gestureState.dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
                            )
                        }
                    }
                }
            }
        }
    }

@Composable
internal fun OverlayDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .testTag("overlay_drag_handle")
                    .size(width = 32.dp, height = 3.5.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                        shape = RoundedCornerShape(50),
                    ),
        )
    }
}
