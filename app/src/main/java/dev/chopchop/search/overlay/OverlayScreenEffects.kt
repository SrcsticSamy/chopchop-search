package dev.chopchop.search.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class OverlayImeInsets(
    val effectiveOpenImePx: Int,
    val currentImeBottomPx: Int,
    val bottomInsetDp: Dp,
)

@Composable
internal fun rememberOverlayImeInsets(
    imeTargetBottomPx: Int,
    isLandscape: Boolean,
    effectiveDismissing: Boolean,
): OverlayImeInsets {
    val density = LocalDensity.current
    val currentImeBottomPx = WindowInsets.ime.getBottom(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    var rememberedPortraitImePx by rememberSaveable { mutableIntStateOf(0) }
    var rememberedLandscapeImePx by rememberSaveable { mutableIntStateOf(0) }
    val rememberedImeForOrientation = if (isLandscape) rememberedLandscapeImePx else rememberedPortraitImePx
    LaunchedEffect(imeTargetBottomPx, isLandscape, effectiveDismissing) {
        if (!effectiveDismissing && imeTargetBottomPx > 0) {
            if (isLandscape) rememberedLandscapeImePx = imeTargetBottomPx else rememberedPortraitImePx = imeTargetBottomPx
        }
    }
    val effectiveOpenImePx = maxOf(currentImeBottomPx, imeTargetBottomPx, rememberedImeForOrientation)
    var frozenImeBottomPx by remember { mutableIntStateOf(effectiveOpenImePx) }
    SideEffect { if (!effectiveDismissing) frozenImeBottomPx = effectiveOpenImePx }
    val insetImePx = if (effectiveDismissing) frozenImeBottomPx else effectiveOpenImePx
    val bottomInsetDp = with(density) { maxOf(insetImePx, navBarBottomPx).toDp() }
    return OverlayImeInsets(
        effectiveOpenImePx = effectiveOpenImePx,
        currentImeBottomPx = currentImeBottomPx,
        bottomInsetDp = bottomInsetDp,
    )
}

@Composable
internal fun rememberOverlayMotionProgress(
    isVisible: Boolean,
    isClosingWithoutLaunch: Boolean,
    currentImeBottomPx: Int,
    isImeAnimating: Boolean,
    onExitFadeComplete: () -> Unit,
    onDismissRequested: () -> Unit,
): Animatable<Float, AnimationVector1D> {
    val isInspectionMode = LocalInspectionMode.current
    val motionProgress = remember { Animatable(if (isInspectionMode) 1f else 0f) }
    val latestImeBottomPx by rememberUpdatedState(currentImeBottomPx)
    val currentIsImeAnimating by rememberUpdatedState(isImeAnimating)
    val currentOnExitFadeComplete by rememberUpdatedState(onExitFadeComplete)
    val currentOnDismissRequested by rememberUpdatedState(onDismissRequested)

    LaunchedEffect(isVisible, isClosingWithoutLaunch) {
        if (isClosingWithoutLaunch) {
            coroutineScope {
                val fadeJob =
                    launch {
                        motionProgress.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
                        currentOnExitFadeComplete()
                    }
                val imeJob =
                    launch {
                        withTimeoutOrNull(400) {
                            snapshotFlow { latestImeBottomPx <= 0 && !currentIsImeAnimating }.first { it }
                        }
                    }
                fadeJob.join()
                imeJob.join()
            }
            currentOnDismissRequested()
        } else if (isVisible) {
            motionProgress.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
        }
    }

    return motionProgress
}
