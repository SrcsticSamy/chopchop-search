package dev.chopchop.search.overlay

import android.app.ActivityOptions
import android.os.Bundle
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

internal fun buildScaleUpLaunchOptions(
    rootView: View,
    bounds: Rect?,
): Bundle? {
    val rect = bounds ?: return null
    val width = rect.width.roundToInt()
    val height = rect.height.roundToInt()
    if (width <= 0 || height <= 0) return null
    return runCatching {
        ActivityOptions
            .makeScaleUpAnimation(
                rootView,
                rect.left.roundToInt(),
                rect.top.roundToInt(),
                width,
                height,
            ).toBundle()
    }.getOrNull()
}

internal data class OverlayImeInsets(
    val effectiveOpenImePx: Int,
    val bottomInsetDp: Dp,
)

@Composable
internal fun rememberOverlayImeInsets(
    imeAnimatedBottomPx: Int,
    isImeAnimating: Boolean,
    isLandscape: Boolean,
    effectiveDismissing: Boolean,
): OverlayImeInsets {
    val context = LocalContext.current
    val density = LocalDensity.current
    val currentImeBottomPx = WindowInsets.ime.getBottom(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    var persistedImePx by remember(isLandscape) {
        mutableIntStateOf(OverlayWindowEffects.readPersistedImeHeightPx(context, isLandscape))
    }
    val liveImePx = maxOf(currentImeBottomPx, imeAnimatedBottomPx)

    LaunchedEffect(liveImePx, navBarBottomPx, isLandscape, isImeAnimating, effectiveDismissing) {
        if (!isImeAnimating && !effectiveDismissing && liveImePx > navBarBottomPx) {
            persistedImePx = liveImePx
            OverlayWindowEffects.persistImeHeightPxIfValid(context, isLandscape, liveImePx, navBarBottomPx)
        }
    }

    val effectiveOpenImePx = maxOf(liveImePx, persistedImePx)
    var frozenImeBottomPx by remember { mutableIntStateOf(effectiveOpenImePx) }
    SideEffect { if (!effectiveDismissing) frozenImeBottomPx = effectiveOpenImePx }
    val insetImePx = if (effectiveDismissing) frozenImeBottomPx else effectiveOpenImePx
    val bottomInsetDp = with(density) { maxOf(insetImePx, navBarBottomPx).toDp() }
    return OverlayImeInsets(
        effectiveOpenImePx = effectiveOpenImePx,
        bottomInsetDp = bottomInsetDp,
    )
}

@Composable
internal fun rememberOverlayMotionProgress(
    isVisible: Boolean,
    isClosingWithoutLaunch: Boolean,
    isImeAnimating: Boolean = false,
    exitInitialVelocity: () -> Float = { 0f },
    onExitFadeComplete: () -> Unit,
    onDismissRequested: () -> Unit,
): Animatable<Float, AnimationVector1D> {
    val isInspectionMode = LocalInspectionMode.current
    val density = LocalDensity.current
    val motionProgress = remember { Animatable(if (isInspectionMode) 1f else 0f) }
    val currentIsImeAnimating by rememberUpdatedState(isImeAnimating)
    val latestImeBottomPx by rememberUpdatedState(WindowInsets.ime.getBottom(density))
    val currentOnExitFadeComplete by rememberUpdatedState(onExitFadeComplete)
    val currentOnDismissRequested by rememberUpdatedState(onDismissRequested)
    val currentExitInitialVelocity by rememberUpdatedState(exitInitialVelocity)

    LaunchedEffect(isVisible, isClosingWithoutLaunch) {
        if (isClosingWithoutLaunch) {
            coroutineScope {
                launch {
                    motionProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = 700f),
                        initialVelocity = currentExitInitialVelocity(),
                    )
                    currentOnExitFadeComplete()
                }
                launch {
                    withTimeoutOrNull(300L) {
                        snapshotFlow { !currentIsImeAnimating && latestImeBottomPx <= 0 }
                            .first { it }
                    }
                }
            }
            currentOnDismissRequested()
        } else if (isVisible) {
            motionProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
            )
        }
    }

    return motionProgress
}
