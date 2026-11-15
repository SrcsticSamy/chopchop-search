package dev.chopchop.search.overlay

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import kotlinx.coroutines.delay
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
) {
    val coroutineScope = rememberCoroutineScope()
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val cardInteractionSource = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val categories = uiState.enabledCategories
    val initialPage = uiState.selectedPageIndex.coerceIn(0, (categories.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialPage) { categories.size }

    var isDismissing by remember { mutableStateOf(false) }
    var localQuery by rememberSaveable { mutableStateOf(uiState.query) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val currentQuery by rememberUpdatedState(uiState.query)

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isDismissing = false
                    if (currentQuery.isEmpty()) {
                        localQuery = ""
                        if (pagerState.currentPage != 0) {
                            coroutineScope.launch { pagerState.scrollToPage(0) }
                        }
                    }
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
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

    LaunchedEffect(uiState.query) {
        if (uiState.query.isEmpty() && localQuery.isNotEmpty()) localQuery = ""
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    // Sync settled swipe to ViewModel only when user scrolls to a different page
    LaunchedEffect(categories, pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.settledPage != uiState.selectedPageIndex) {
            categories.getOrNull(pagerState.settledPage)?.let { onAction(OverlayAction.CategorySelected(it)) }
        }
    }

    val isNarrowScreen = LocalConfiguration.current.screenWidthDp < 380
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val outerTopPadding = if (isLandscape) 8.dp else 24.dp
    val outerBottomPadding = if (isLandscape) 8.dp else 16.dp
    val cardPadding = if (isLandscape) 10.dp else 12.dp
    val cardSpacing = if (isLandscape) 6.dp else 12.dp
    val searchBarMinHeight = if (isLandscape) 44.dp else 56.dp

    val dismissAlpha by animateFloatAsState(
        targetValue = if (isDismissing) 0f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "dismissAlpha",
    )
    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            delay(100)
            onAction(OverlayAction.DismissRequested)
        }
    }
    val triggerDismiss: () -> Unit =
        remember(keyboardController) {
            {
                if (!isDismissing) {
                    isDismissing = true
                    keyboardController?.hide()
                }
            }
        }
    BackHandler(enabled = !isDismissing) { triggerDismiss() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dismissAlpha }
                .background(Color.Black.copy(alpha = 0.28f))
                .testTag("overlay_scrim")
                .clickable(interactionSource = scrimInteractionSource, indication = null, onClick = triggerDismiss),
    ) {
        Surface(
            modifier =
                Modifier
                    .testTag("overlay_card")
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = outerTopPadding, bottom = outerBottomPadding, start = 16.dp, end = 16.dp)
                    .imePadding()
                    .heightIn(min = 120.dp, max = 500.dp)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.TopCenter)
                    .clickable(interactionSource = cardInteractionSource, indication = null, onClick = {}),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(cardPadding),
                verticalArrangement = Arrangement.spacedBy(cardSpacing),
            ) {
                // Integrated Pill Search Bar
                OverlaySearchBar(
                    query = localQuery,
                    onQueryChange = { newText ->
                        localQuery = newText
                        onAction(OverlayAction.QueryChanged(newText))
                    },
                    onClearQuery = {
                        localQuery = ""
                        onAction(OverlayAction.ClearQuery)
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    },
                    onGo = {
                        val defaultCategory = categories.firstOrNull() ?: SearchCategory.APPS
                        val activeCategory =
                            categories.getOrNull(
                                if (pagerState.isScrollInProgress) pagerState.targetPage else pagerState.settledPage,
                            )
                        val visibleCategory =
                            if (activeCategory != null &&
                                (activeCategory != defaultCategory || uiState.selectedCategory != defaultCategory)
                            ) {
                                activeCategory
                            } else {
                                null
                            }
                        onAction(OverlayAction.ImeGo(visibleCategory))
                    },
                    focusRequester = focusRequester,
                    minHeight = searchBarMinHeight,
                )

                // Center: Paged Category Content via HorizontalPager
                HorizontalPager(
                    state = pagerState,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 360.dp)
                            .animateContentSize(animationSpec = tween(durationMillis = 140)),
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
                                isNarrowScreen = isNarrowScreen,
                                onAppClick = { onAction(OverlayAction.AppClicked(it)) },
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
                                onSettingClick = { onAction(OverlayAction.SettingClicked(it)) },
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
                                onContactCall = { onAction(OverlayAction.ContactDialClicked(it)) },
                                onContactSms = { onAction(OverlayAction.ContactMessageClicked(it)) },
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
                                onFileClick = { onAction(OverlayAction.FileClicked(it)) },
                                onLoadMoreFilesClicked = { onAction(OverlayAction.LoadMoreFiles) },
                                isCurrentPage = { pagerState.currentPage == pageIndex },
                            )
                        null -> Unit
                    }
                }

                // Bottom: Bento Category Pill Tab Bar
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
    val sampleApps =
        listOf(
            AppItem("Camera", "com.android.camera", "CameraActivity"),
            AppItem("Chrome", "com.android.chrome", "Main"),
            AppItem("Maps", "com.google.android.apps.maps", "MapsActivity"),
            AppItem("Spotify", "com.spotify.music", "MainActivity"),
        )
    ChopChopTheme {
        OverlayScreen(uiState = OverlayUiState(snapshot = SearchSnapshot(query = "", isZeroState = true, zeroStateApps = sampleApps)))
    }
}

@Preview(name = "Expanded State Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OverlayScreenExpandedPreviewDark() {
    val sampleTopHit = AppItem("Chrome", "com.android.chrome", "Main")
    val sampleApps = listOf(sampleTopHit, AppItem("Chromium", "org.chromium.chrome", "Main"))
    val snapshot = SearchSnapshot(query = "chr", isZeroState = false, appResults = sampleApps, topAppHit = sampleTopHit)
    ChopChopTheme {
        OverlayScreen(uiState = OverlayUiState(snapshot = snapshot))
    }
}
