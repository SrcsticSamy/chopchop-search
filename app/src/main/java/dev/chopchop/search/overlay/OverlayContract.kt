package dev.chopchop.search.overlay

import android.os.Bundle
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.search.SettingItem

sealed interface OverlayAction {
    data class QueryChanged(
        val query: String,
    ) : OverlayAction

    data object ClearQuery : OverlayAction

    data class CategorySelected(
        val category: SearchCategory,
    ) : OverlayAction

    data class ImeGo(
        val visibleCategory: SearchCategory? = null,
        val launchOptions: Bundle? = null,
    ) : OverlayAction

    data object LoadMoreFiles : OverlayAction

    data class AppClicked(
        val app: AppItem,
        val launchOptions: Bundle? = null,
    ) : OverlayAction

    data class ContactDialClicked(
        val contact: ContactItem,
    ) : OverlayAction

    data class ContactMessageClicked(
        val contact: ContactItem,
    ) : OverlayAction

    data class FileClicked(
        val file: FileItem,
    ) : OverlayAction

    data class SettingClicked(
        val setting: SettingItem,
    ) : OverlayAction

    data object DismissRequested : OverlayAction
}

private val DEFAULT_FALLBACK_CATEGORIES = listOf(SearchCategory.APPS)

private val CANONICAL_ENABLED_CATEGORIES: Array<List<SearchCategory>> =
    Array(16) { mask ->
        val list = ArrayList<SearchCategory>(4)
        if ((mask and 1) != 0) list.add(SearchCategory.APPS)
        if ((mask and 2) != 0) list.add(SearchCategory.SETTINGS)
        if ((mask and 4) != 0) list.add(SearchCategory.CONTACTS)
        if ((mask and 8) != 0) list.add(SearchCategory.FILES)
        if (list.isEmpty()) DEFAULT_FALLBACK_CATEGORIES else list.toList()
    }

/**
 * Immutable UI state for the ChopChop Spotlight search overlay.
 */
data class OverlayUiState(
    val snapshot: SearchSnapshot = SearchSnapshot(),
    val selectedCategory: SearchCategory = SearchCategory.APPS,
    val enabledCategoriesSet: Set<SearchCategory> = SearchCategory.entries.toSet(),
    val isSearchingMoreFiles: Boolean = false,
    val hasSearchedMoreFiles: Boolean = false,
    val deepFileMatchCount: Int = 0,
) {
    val query: String
        get() = snapshot.query
    val zeroStateApps: List<AppItem>
        get() = snapshot.zeroStateApps
    val recentSwitcherApps: List<AppItem>
        get() = snapshot.recentSwitcherApps
    val zeroStateSettings: List<SettingItem>
        get() = snapshot.zeroStateSettings
    val zeroStateContacts: List<ContactItem>
        get() = snapshot.zeroStateContacts
    val zeroStateFiles: List<FileItem>
        get() = snapshot.zeroStateFiles
    val searchResults: List<AppItem>
        get() = snapshot.appResults
    val contactResults: List<ContactItem>
        get() = snapshot.contactResults
    val fileResults: List<FileItem>
        get() = snapshot.fileResults
    val settingResults: List<SettingItem>
        get() = snapshot.settingResults
    val topHit: AppItem?
        get() = snapshot.topAppHit
    val topApp: AppItem?
        get() = snapshot.topApp
    val topSetting: SettingItem?
        get() = snapshot.topSetting
    val topContact: ContactItem?
        get() = snapshot.topContact
    val topFile: FileItem?
        get() = snapshot.topFile
    val remainingApps: List<AppItem>
        get() = snapshot.remainingApps
    val remainingSettings: List<SettingItem>
        get() = snapshot.remainingSettings
    val remainingContacts: List<ContactItem>
        get() = snapshot.remainingContacts
    val remainingFiles: List<FileItem>
        get() = snapshot.remainingFiles
    val isAppsCategoryEnabled: Boolean
        get() = enabledCategoriesSet.contains(SearchCategory.APPS)
    val isSettingsCategoryEnabled: Boolean
        get() = enabledCategoriesSet.contains(SearchCategory.SETTINGS)
    val isContactsCategoryEnabled: Boolean
        get() = enabledCategoriesSet.contains(SearchCategory.CONTACTS)
    val isFilesCategoryEnabled: Boolean
        get() = enabledCategoriesSet.contains(SearchCategory.FILES)

    val categoryCounts: Map<SearchCategory, Int> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        mapOf(
            SearchCategory.APPS to snapshot.appResults.size,
            SearchCategory.SETTINGS to snapshot.settingResults.size,
            SearchCategory.CONTACTS to snapshot.contactResults.size,
            SearchCategory.FILES to snapshot.fileResults.size,
        )
    }

    val enabledCategories: List<SearchCategory> =
        CANONICAL_ENABLED_CATEGORIES[
            (if (isAppsCategoryEnabled) 1 else 0) or
                (if (isSettingsCategoryEnabled) 2 else 0) or
                (if (isContactsCategoryEnabled) 4 else 0) or
                (if (isFilesCategoryEnabled) 8 else 0),
        ]

    val selectedPageIndex: Int =
        enabledCategories.indexOf(selectedCategory).coerceAtLeast(0)

    fun matchCountFor(category: SearchCategory): Int = snapshot.matchCountFor(category)
}
