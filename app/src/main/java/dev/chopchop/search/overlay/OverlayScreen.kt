package dev.chopchop.search.overlay

import android.content.res.Configuration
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.launch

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
    imeAnimatedBottomPx: Int = 0,
    isImeAnimating: Boolean = false,
    onBlurProgressChanged: (Float) -> Unit = {},
    onBeginDismiss: () -> Unit = {},
    onExitFadeComplete: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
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
    val density = LocalDensity.current
    val hostView = LocalView.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var cardBounds by remember { mutableStateOf<Rect?>(null) }
    val dismissGestureState = rememberOverlayDismissGestureState()
    val imeInsets = rememberOverlayImeInsets(imeAnimatedBottomPx, isImeAnimating, isLandscape, effectiveDismissing)
    val motionProgress =
        rememberOverlayMotionProgress(
            isVisible = isVisible,
            isClosingWithoutLaunch = isClosingWithoutLaunch,
            isImeAnimating = isImeAnimating,
            onExitFadeComplete = onExitFadeComplete,
            onDismissRequested = { currentOnAction(OverlayAction.DismissRequested) },
        )
    val maxDragRangePx = with(density) { 176.dp.toPx() }
    val currentOnBlurProgressChanged by rememberUpdatedState(onBlurProgressChanged)
    LaunchedEffect(maxDragRangePx) {
        snapshotFlow {
            (motionProgress.value.coerceIn(0f, 1f) * dismissGestureState.scrimAttenuation(maxDragRangePx))
                .coerceIn(0f, 1f)
        }.collect { progress -> currentOnBlurProgressChanged(progress) }
    }

    val currentOnBeginDismiss by rememberUpdatedState(onBeginDismiss)
    val currentCategories by rememberUpdatedState(categories)
    val currentSelectedCategory by rememberUpdatedState(uiState.selectedCategory)
    val triggerDismiss =
        remember(focusManager) {
            {
                if (!currentIsDismissing) {
                    focusManager.clearFocus(force = true)
                    isClosingWithoutLaunch = true
                    currentOnBeginDismiss()
                }
            }
        }
    val dispatchLaunchAction: (OverlayAction) -> Unit =
        remember(focusManager, hostView) {
            { action: OverlayAction ->
                if (!currentIsDismissing) {
                    focusManager.clearFocus(force = true)
                    val resolvedAction =
                        if (action is OverlayAction.AppClicked && action.launchOptions == null) {
                            action.copy(launchOptions = buildScaleUpLaunchOptions(hostView.rootView, cardBounds))
                        } else {
                            action
                        }
                    currentOnAction(resolvedAction)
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
        remember(focusManager, pagerState, hostView) {
            {
                if (!currentIsDismissing) {
                    focusManager.clearFocus(force = true)
                    val cats = currentCategories
                    val defaultCat = cats.firstOrNull() ?: SearchCategory.APPS
                    val page = if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.settledPage
                    val active = cats.getOrNull(page)
                    currentOnAction(
                        OverlayAction.ImeGo(
                            visibleCategory = active?.takeIf { it != defaultCat || currentSelectedCategory != defaultCat },
                            launchOptions = buildScaleUpLaunchOptions(hostView.rootView, cardBounds),
                        ),
                    )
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
    OverlayPredictiveBackEffect(
        enabled = !effectiveDismissing,
        gestureState = dismissGestureState,
        onDismiss = triggerDismiss,
    )

    val topInsetDp = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }
    val maxCardHeight =
        (configuration.screenHeightDp.dp - topInsetDp - imeInsets.bottomInsetDp - 24.dp)
            .coerceIn(240.dp, 500.dp)

    val dismissSearchCd = stringResource(R.string.overlay_dismiss_cd)
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                val t = motionProgress.value.coerceIn(0f, 1f)
                val attenuation = dismissGestureState.scrimAttenuation(maxDragRangePx)
                drawRect(Color.Black, alpha = (if (isBlurEnabled) 0.24f else 0.40f) * t * attenuation)
            }.testTag("overlay_scrim")
            .semantics { contentDescription = dismissSearchCd }
            .clickable(interactionSource = null, indication = null, onClick = triggerDismiss),
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag("overlay_card")
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(16.dp, if (isLandscape) 8.dp else 24.dp, 16.dp, (if (isLandscape) 8.dp else 12.dp) + imeInsets.bottomInsetDp)
                    .heightIn(max = maxCardHeight)
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .onGloballyPositioned { coordinates -> cardBounds = coordinates.boundsInWindow() }
                    .graphicsLayer {
                        val t = motionProgress.value.coerceIn(0f, 1f)
                        val baseScale = if (isClosingWithoutLaunch) 0.95f + 0.05f * t else 0.94f + 0.06f * t
                        val gestureScale = dismissGestureState.cardScale(maxDragRangePx)
                        alpha = t
                        scaleX = baseScale * gestureScale
                        scaleY = baseScale * gestureScale
                        translationX = dismissGestureState.cardTranslationX(8.dp.toPx())
                        translationY = (18.dp * (1f - t)).toPx() + dismissGestureState.cardTranslationY(20.dp.toPx())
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
                Column(
                    modifier = Modifier.overlaySwipeToDismiss(!effectiveDismissing, dismissGestureState, triggerDismiss),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 8.dp),
                ) {
                    OverlayDragHandle()
                    OverlaySearchBar(
                        query = localQuery,
                        onQueryChange = onQueryChange,
                        onClearQuery = onClearQuery,
                        onGo = onGo,
                        focusRequester = focusRequester,
                        minHeight = if (isLandscape) 48.dp else 56.dp,
                        enabled = !effectiveDismissing,
                    )
                }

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
                    currentPageOffsetFraction = { pagerState.currentPageOffsetFraction },
                    onCategorySelected = onCategorySelected,
                    modifier = Modifier.overlaySwipeToDismiss(!effectiveDismissing, dismissGestureState, triggerDismiss),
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
