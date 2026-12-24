package dev.chopchop.search.overlay

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import dev.chopchop.search.data.SearchCategory

@Composable
internal fun OverlayCategoryPager(
    pagerState: PagerState,
    categories: List<SearchCategory>,
    localQuery: String,
    uiState: OverlayUiState,
    onDispatchLaunchAction: (OverlayAction) -> Unit,
    onLoadMoreFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNarrowScreen = LocalConfiguration.current.screenWidthDp < 380
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxWidth(),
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
                    onAppClick = { onDispatchLaunchAction(OverlayAction.AppClicked(it)) },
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
                    onSettingClick = { onDispatchLaunchAction(OverlayAction.SettingClicked(it)) },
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
                    onContactCall = { onDispatchLaunchAction(OverlayAction.ContactDialClicked(it)) },
                    onContactSms = { onDispatchLaunchAction(OverlayAction.ContactMessageClicked(it)) },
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
                    onFileClick = { onDispatchLaunchAction(OverlayAction.FileClicked(it)) },
                    onLoadMoreFilesClicked = onLoadMoreFiles,
                    isCurrentPage = { pagerState.currentPage == pageIndex },
                )
            null -> Unit
        }
    }
}
