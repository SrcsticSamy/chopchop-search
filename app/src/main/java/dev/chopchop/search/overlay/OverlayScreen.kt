package dev.chopchop.search.overlay

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.chopchop.search.R
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.theme.ChopChopTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Root Spotlight overlay composable styled as a dot-matrix monochrome + Signal Red search sheet:
 * - Floating squircle Bento command sheet (28.dp corner geometry)
 * - Signal Red (0xFFD71921) focal indicators
 * - Integrated 20.dp pill search bar with clean geometric typography
 * - 4-up squircle launcher dock and 2-column bento app pill grid
 */
@Composable
fun OverlayScreen(
    uiState: OverlayUiState,
    onAction: (OverlayAction) -> Unit = {},
    modifier: Modifier = Modifier,
    isBlurEnabled: Boolean = false,
    isDismissing: Boolean = false,
    imeTargetBottomPx: Int = 0,
    isImeAnimating: Boolean = false,
    onBeginDismiss: () -> Unit = {},
    onExitFadeComplete: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val isInspectionMode = LocalInspectionMode.current

    val categories = uiState.enabledCategories
    val initialPage = uiState.selectedPageIndex.coerceIn(0, (categories.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialPage) { categories.size }

    var isVisible by remember { mutableStateOf(isInspectionMode) }
    var isClosingWithoutLaunch by remember { mutableStateOf(false) }
    val effectiveDismissing = isDismissing || isClosingWithoutLaunch
    var localQuery by rememberSaveable { mutableStateOf(uiState.query) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentQuery by rememberUpdatedState(uiState.query)
    val currentIsDismissing by rememberUpdatedState(effectiveDismissing)
    val currentOnExitFadeComplete by rememberUpdatedState(onExitFadeComplete)
    val currentOnAction by rememberUpdatedState(onAction)

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME && !currentIsDismissing) {
                    if (currentQuery.isEmpty()) {
                        localQuery = ""
                        if (pagerState.currentPage != 0) coroutineScope.launch { pagerState.scrollToPage(0) }
                    }
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(categories, uiState.selectedPageIndex) {
        val maxPage = (categories.size - 1).coerceAtLeast(0)
        val targetPage = uiState.selectedPageIndex.coerceIn(0, maxPage)
        if (pagerState.currentPage > maxPage) {
            pagerState.scrollToPage(maxPage)
        } else if (!pagerState.isScrollInProgress && pagerState.targetPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    LaunchedEffect(uiState.query) { if (uiState.query.isEmpty() && localQuery.isNotEmpty()) localQuery = "" }

    LaunchedEffect(effectiveDismissing) {
        if (!effectiveDismissing) {
            isVisible = true
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // Sync settled swipe to ViewModel only when user scrolls to a different page
    LaunchedEffect(categories, pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.selectedPageIndex) {
            categories.getOrNull(pagerState.settledPage)?.let { onAction(OverlayAction.CategorySelected(it)) }
        }
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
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

    val motionProgress = remember { Animatable(if (isInspectionMode) 1f else 0f) }
    val latestImeBottomPx by rememberUpdatedState(currentImeBottomPx)
    val currentIsImeAnimating by rememberUpdatedState(isImeAnimating)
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
            currentOnAction(OverlayAction.DismissRequested)
        } else if (isVisible) {
            motionProgress.animateTo(1f, tween(160, easing = FastOutSlowInEasing))
        }
    }

    val currentOnBeginDismiss by rememberUpdatedState(onBeginDismiss)
    val currentCategories by rememberUpdatedState(categories)
    val currentSelectedCategory by rememberUpdatedState(uiState.selectedCategory)
    val triggerDismiss =
        remember(keyboardController) {
            {
                if (!currentIsDismissing) {
                    isClosingWithoutLaunch = true
                    currentOnBeginDismiss()
                    keyboardController?.hide()
                }
            }
        }
    val dispatchLaunchAction: (OverlayAction) -> Unit =
        remember(keyboardController) {
            { action: OverlayAction ->
                if (!currentIsDismissing) {
                    currentOnBeginDismiss()
                    keyboardController?.hide()
                    currentOnAction(action)
                }
            }
        }
    val onQueryChange =
        remember {
            { newText: String ->
                if (!currentIsDismissing) {
                    localQuery = newText
                    currentOnAction(OverlayAction.QueryChanged(newText))
                }
            }
        }
    val onClearQuery =
        remember(focusRequester, keyboardController) {
            {
                if (!currentIsDismissing) {
                    localQuery = ""
                    currentOnAction(OverlayAction.ClearQuery)
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        }
    val onGo =
        remember(pagerState) {
            {
                if (!currentIsDismissing) {
                    val cats = currentCategories
                    val defaultCat = cats.firstOrNull() ?: SearchCategory.APPS
                    val page = if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.settledPage
                    val active = cats.getOrNull(page)
                    currentOnAction(OverlayAction.ImeGo(active?.takeIf { it != defaultCat || currentSelectedCategory != defaultCat }))
                }
            }
        }
    val onCategorySelected: (Int) -> Unit =
        remember(coroutineScope, pagerState) {
            { index: Int ->
                coroutineScope.launch { pagerState.animateScrollToPage(index) }
                currentCategories.getOrNull(index)?.let { currentOnAction(OverlayAction.CategorySelected(it)) }
            }
        }
    val onLoadMoreFiles = remember { { currentOnAction(OverlayAction.LoadMoreFiles) } }
    BackHandler(enabled = !effectiveDismissing) { triggerDismiss() }

    val maxCardHeight =
        if (isLandscape || effectiveOpenImePx > 0) {
            500.dp
        } else {
            minOf(500.dp, (configuration.screenHeightDp * 0.50f).dp)
        }

    val dismissSearchCd = stringResource(R.string.overlay_dismiss_cd)
    Box(
        modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = (if (isBlurEnabled) 0.24f else 0.40f) * motionProgress.value) }
            .testTag("overlay_scrim")
            .semantics { contentDescription = dismissSearchCd }
            .clickable(interactionSource = null, indication = null, onClick = triggerDismiss),
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag("overlay_card")
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(16.dp, if (isLandscape) 8.dp else 24.dp, 16.dp, (if (isLandscape) 8.dp else 12.dp) + bottomInsetDp)
                    .heightIn(max = maxCardHeight)
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .graphicsLayer {
                        val t = motionProgress.value
                        val scale = if (isClosingWithoutLaunch) 0.97f + 0.03f * t else 1f
                        alpha = t
                        scaleX = scale
                        scaleY = scale
                        translationY = ((if (isClosingWithoutLaunch) 10.dp else 12.dp) * (1f - t)).toPx()
                    }.clickable(interactionSource = null, indication = null, onClick = {}),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(if (isLandscape) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 12.dp),
            ) {
                OverlaySearchBar(
                    query = localQuery,
                    onQueryChange = onQueryChange,
                    onClearQuery = onClearQuery,
                    onGo = onGo,
                    focusRequester = focusRequester,
                    minHeight = if (isLandscape) 48.dp else 56.dp,
                    enabled = true,
                )

                OverlayCategoryPager(
                    pagerState = pagerState,
                    categories = categories,
                    localQuery = localQuery,
                    uiState = uiState,
                    onDispatchLaunchAction = dispatchLaunchAction,
                    onLoadMoreFiles = onLoadMoreFiles,
                    modifier = Modifier.weight(1f),
                )

                BentoCategoryTabBar(
                    categories = categories,
                    currentPage = { pagerState.currentPage },
                    matchCounts = uiState.categoryCounts,
                    query = uiState.query,
                    isScrollInProgress = { pagerState.isScrollInProgress },
                    onCategorySelected = onCategorySelected,
                )
            }
        }
    }
}

@Preview(name = "Zero-State Light", showBackground = true)
@Composable
private fun OverlayScreenZeroStatePreviewLight() {
    val apps = listOf(AppItem("Camera", "com.android.camera", "CameraActivity"), AppItem("Chrome", "com.android.chrome", "Main"))
    ChopChopTheme { OverlayScreen(OverlayUiState(SearchSnapshot(query = "", isZeroState = true, zeroStateApps = apps))) }
}

@Preview(name = "Expanded State Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OverlayScreenExpandedPreviewDark() {
    val top = AppItem("Chrome", "com.android.chrome", "Main")
    ChopChopTheme { OverlayScreen(OverlayUiState(SearchSnapshot("chr", false, listOf(top), topAppHit = top))) }
}
