package dev.chopchop.search.overlay

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.pager.HorizontalPager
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.theme.ChopChopTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val rememberedImeBottomPx = intArrayOf(0, 0)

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
    onBeginDismiss: () -> Unit = {},
    onExitFadeComplete: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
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
        if (effectiveDismissing) {
            focusManager.clearFocus(force = true)
        } else {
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

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val currentImeBottomPx = WindowInsets.ime.getBottom(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)
    val orientationIndex = if (isLandscape) 1 else 0
    val initialRememberedImePx = remember(orientationIndex) { rememberedImeBottomPx[orientationIndex] }
    var useRememberedImeFloor by remember(orientationIndex) { mutableStateOf(initialRememberedImePx > 0) }
    LaunchedEffect(initialRememberedImePx) {
        if (initialRememberedImePx > 0) {
            delay(350)
            useRememberedImeFloor = false
        }
    }
    LaunchedEffect(currentImeBottomPx, effectiveDismissing) {
        if (!effectiveDismissing && currentImeBottomPx > 0) {
            if (currentImeBottomPx >= initialRememberedImePx) useRememberedImeFloor = false
            delay(80)
            rememberedImeBottomPx[orientationIndex] = currentImeBottomPx
            useRememberedImeFloor = false
        }
    }
    val activeImeBottomPx =
        if (!effectiveDismissing && useRememberedImeFloor) maxOf(currentImeBottomPx, initialRememberedImePx) else currentImeBottomPx
    val frozenImeBottomPx = remember { intArrayOf(activeImeBottomPx) }
    if (!effectiveDismissing) frozenImeBottomPx[0] = activeImeBottomPx
    val bottomInsetDp = with(density) { maxOf(if (effectiveDismissing) frozenImeBottomPx[0] else activeImeBottomPx, navBarBottomPx).toDp() }

    val motionProgress = remember { Animatable(if (isInspectionMode) 1f else 0f) }
    val latestImeBottomPx by rememberUpdatedState(currentImeBottomPx)
    LaunchedEffect(isVisible, isClosingWithoutLaunch) {
        if (isClosingWithoutLaunch) {
            coroutineScope {
                val fadeJob = launch { motionProgress.animateTo(0f, tween(160, easing = FastOutSlowInEasing)) }
                val imeJob = launch { withTimeoutOrNull(260) { snapshotFlow { latestImeBottomPx }.first { it <= 0 } } }
                fadeJob.join()
                currentOnExitFadeComplete()
                imeJob.join()
            }
            currentOnAction(OverlayAction.DismissRequested)
        } else if (isVisible) {
            motionProgress.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }

    fun clearFocusAndHideIme() {
        onBeginDismiss()
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    val triggerDismiss = {
        if (!currentIsDismissing) {
            isClosingWithoutLaunch = true
            clearFocusAndHideIme()
        }
    }
    val dispatchLaunchAction: (OverlayAction) -> Unit = { action ->
        if (!currentIsDismissing) {
            clearFocusAndHideIme()
            currentOnAction(action)
        }
    }
    BackHandler(enabled = !effectiveDismissing) { triggerDismiss() }

    Box(
        modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = (if (isBlurEnabled) 0.24f else 0.40f) * motionProgress.value) }
            .testTag("overlay_scrim")
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = triggerDismiss),
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag("overlay_card")
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(16.dp, if (isLandscape) 8.dp else 24.dp, 16.dp, (if (isLandscape) 8.dp else 12.dp) + bottomInsetDp)
                    .heightIn(max = 500.dp)
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .graphicsLayer {
                        val t = motionProgress.value
                        val minScale = if (isClosingWithoutLaunch) 0.97f else 0.96f
                        val scale = minScale + (1f - minScale) * t
                        alpha = t
                        scaleX = scale
                        scaleY = scale
                        translationY = ((if (isClosingWithoutLaunch) 10.dp else 16.dp) * (1f - t)).toPx()
                    }.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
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
                    onQueryChange = { newText ->
                        if (!effectiveDismissing) {
                            localQuery = newText
                            onAction(OverlayAction.QueryChanged(newText))
                        }
                    },
                    onClearQuery = {
                        if (!effectiveDismissing) {
                            localQuery = ""
                            onAction(OverlayAction.ClearQuery)
                            focusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    },
                    onGo = {
                        if (!effectiveDismissing) {
                            val defaultCat = categories.firstOrNull() ?: SearchCategory.APPS
                            val page = if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.settledPage
                            val active = categories.getOrNull(page)
                            onAction(OverlayAction.ImeGo(active?.takeIf { it != defaultCat || uiState.selectedCategory != defaultCat }))
                        }
                    },
                    focusRequester = focusRequester,
                    minHeight = if (isLandscape) 44.dp else 56.dp,
                    enabled = !effectiveDismissing,
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.Top,
                    beyondViewportPageCount = 0,
                    key = { categories.getOrNull(it) ?: it },
                ) { pageIndex ->
                    when (categories.getOrNull(pageIndex)) {
                        SearchCategory.APPS ->
                            AppsCategoryPage(
                                query = localQuery,
                                searchResults = uiState.searchResults,
                                topApp = uiState.topApp,
                                remainingApps = uiState.remainingApps,
                                zeroStateApps = uiState.zeroStateApps,
                                recentSwitcherApps = uiState.recentSwitcherApps,
                                isAppsCategoryEnabled = uiState.isAppsCategoryEnabled,
                                isNarrowScreen = LocalConfiguration.current.screenWidthDp < 380,
                                onAppClick = { dispatchLaunchAction(OverlayAction.AppClicked(it)) },
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.SETTINGS ->
                            SettingsCategoryPage(
                                query = localQuery,
                                settingResults = uiState.settingResults,
                                topSetting = uiState.topSetting,
                                remainingSettings = uiState.remainingSettings,
                                zeroStateSettings = uiState.zeroStateSettings,
                                isSettingsCategoryEnabled = uiState.isSettingsCategoryEnabled,
                                onSettingClick = { dispatchLaunchAction(OverlayAction.SettingClicked(it)) },
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.CONTACTS ->
                            ContactsCategoryPage(
                                query = localQuery,
                                contactResults = uiState.contactResults,
                                topContact = uiState.topContact,
                                remainingContacts = uiState.remainingContacts,
                                zeroStateContacts = uiState.zeroStateContacts,
                                isContactsCategoryEnabled = uiState.isContactsCategoryEnabled,
                                onContactCall = { dispatchLaunchAction(OverlayAction.ContactDialClicked(it)) },
                                onContactSms = { dispatchLaunchAction(OverlayAction.ContactMessageClicked(it)) },
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        SearchCategory.FILES ->
                            FilesCategoryPage(
                                query = localQuery,
                                fileResults = uiState.fileResults,
                                topFile = uiState.topFile,
                                remainingFiles = uiState.remainingFiles,
                                zeroStateFiles = uiState.zeroStateFiles,
                                isFilesCategoryEnabled = uiState.isFilesCategoryEnabled,
                                hasSearchedMoreFiles = uiState.hasSearchedMoreFiles,
                                isSearchingMoreFiles = uiState.isSearchingMoreFiles,
                                deepFileMatchCount = uiState.deepFileMatchCount,
                                onFileClick = { dispatchLaunchAction(OverlayAction.FileClicked(it)) },
                                onLoadMoreFilesClicked = { onAction(OverlayAction.LoadMoreFiles) },
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        null -> Unit
                    }
                }

                BentoCategoryTabBar(
                    categories = categories,
                    currentPage = { pagerState.currentPage },
                    matchCounts = uiState.categoryCounts,
                    query = uiState.query,
                    isScrollInProgress = { pagerState.isScrollInProgress },
                    onCategorySelected = { index ->
                        coroutineScope.launch { pagerState.animateScrollToPage(index) }
                        categories.getOrNull(index)?.let { onAction(OverlayAction.CategorySelected(it)) }
                    },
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
