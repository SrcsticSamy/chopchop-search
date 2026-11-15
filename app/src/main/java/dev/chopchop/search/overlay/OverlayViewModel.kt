package dev.chopchop.search.overlay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.UsageStats
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.CatalogSnapshot
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.MatchTier
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SearchEngine
import dev.chopchop.search.search.SearchQueryRequest
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.search.SettingItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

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
    ) : OverlayAction

    data object LoadMoreFiles : OverlayAction

    data class AppClicked(
        val app: AppItem,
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

private data class DeepFileSearchState(
    val query: String = "",
    val results: List<FileItem>? = null,
    val isSearching: Boolean = false,
)

private data class CategorySelectionState(
    val selectedCategory: SearchCategory = SearchCategory.APPS,
    val userLockedCategory: SearchCategory? = null,
    val lockedAtQuery: String? = null,
) {
    val isUserLocked: Boolean get() = userLockedCategory != null
}

private data class SearchInputs(
    val query: String,
    val catalog: CatalogSnapshot,
    val settings: UserSettings,
    val appUsage: Map<String, UsageStats>,
    val settingUsage: Map<String, UsageStats>,
    val contactUsage: Map<Long, UsageStats>,
    val deepState: DeepFileSearchState,
    val selectionState: CategorySelectionState,
)

/**
 * ViewModel managing search overlay UI state and user interactions (UDF pattern).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverlayViewModel(
    private val searchCatalog: SearchCatalog,
    private val settingsRepository: SettingsRepository,
    private val searchEngine: SearchEngine = SearchEngine(),
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val autoJumpDelayMs: Long = DEFAULT_AUTO_JUMP_DELAY_MS,
    private val telemetryScope: CoroutineScope? = null,
) : ViewModel() {
    private val effectiveTelemetryScope: CoroutineScope get() = telemetryScope ?: viewModelScope

    private val queryFlow = MutableStateFlow("")
    private val deepFileSearchFlow = MutableStateFlow(DeepFileSearchState())
    private val categorySelectionFlow = MutableStateFlow(CategorySelectionState())

    private val _dismissEvent =
        MutableSharedFlow<Unit>(
            replay = 0,
            extraBufferCapacity = 1,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )

    /**
     * One-shot reactive event notifying the host Activity to dismiss immediately.
     */
    val dismissEvent: SharedFlow<Unit> = _dismissEvent.asSharedFlow()

    /**
     * Combined observable state flow emitted to Compose collectors.
     */
    val uiState: StateFlow<OverlayUiState> =
        combine(
            combine(queryFlow, searchCatalog.snapshot, settingsRepository.userSettings, ::Triple),
            combine(
                settingsRepository.appUsage,
                settingsRepository.settingUsage,
                settingsRepository.contactUsage,
                ::Triple,
            ),
            combine(deepFileSearchFlow, categorySelectionFlow, ::Pair),
        ) { (query, catalog, settings), (appUsage, settingUsage, contactUsage), (deepState, selectionState) ->
            SearchInputs(
                query = query,
                catalog = catalog,
                settings = settings,
                appUsage = appUsage,
                settingUsage = settingUsage,
                contactUsage = contactUsage,
                deepState = deepState,
                selectionState = selectionState,
            )
        }.transformLatest { inputs ->
            emitUiStates(inputs)
        }.flowOn(searchDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = OverlayUiState(),
            )

    private suspend fun FlowCollector<OverlayUiState>.emitUiStates(inputs: SearchInputs) {
        val trimmed = inputs.query.trim()
        val isFilesEnabled = inputs.settings.enabledCategories.contains(SearchCategory.FILES)
        val hasDeepMatch =
            trimmed.isNotEmpty() &&
                isFilesEnabled &&
                inputs.deepState.query == trimmed &&
                inputs.deepState.results != null
        val isSearchingMoreFiles =
            trimmed.isNotEmpty() &&
                isFilesEnabled &&
                inputs.deepState.query == trimmed &&
                inputs.deepState.isSearching

        val activeDeepFiles = if (hasDeepMatch) inputs.deepState.results else null
        val deepFileMatchCount = activeDeepFiles?.size ?: 0

        val snapshot =
            searchEngine.search(
                SearchQueryRequest(
                    query = inputs.query,
                    apps = inputs.catalog.apps.filterNot { it.packageName in inputs.settings.hiddenApps },
                    recentPackages = inputs.catalog.recentPackages,
                    contacts = inputs.catalog.contacts,
                    files = inputs.catalog.files,
                    settings = inputs.catalog.settings,
                    deepFiles = activeDeepFiles,
                    enabledCategories = inputs.settings.enabledCategories,
                    appUsage = inputs.appUsage,
                    settingUsage = inputs.settingUsage,
                    contactUsage = inputs.contactUsage,
                ),
            )

        val enabledSet = inputs.settings.enabledCategories
        val selection = inputs.selectionState

        if (trimmed.isEmpty()) {
            val effectiveCategory =
                selection.selectedCategory.takeIf { enabledSet.contains(it) }
                    ?: snapshot.defaultCategory
            val normalizedSelection =
                CategorySelectionState(
                    selectedCategory = effectiveCategory,
                    userLockedCategory = selection.userLockedCategory?.takeIf { enabledSet.contains(it) },
                    lockedAtQuery = selection.lockedAtQuery,
                )
            if (selection != normalizedSelection) {
                categorySelectionFlow.compareAndSet(selection, normalizedSelection)
            }
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = effectiveCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = false,
                    hasSearchedMoreFiles = false,
                    deepFileMatchCount = 0,
                ),
            )
            return
        }

        val lockedCategory = selection.userLockedCategory?.takeIf { enabledSet.contains(it) }
        if (lockedCategory != null) {
            val isCurrentQueryLocked = selection.lockedAtQuery == inputs.query
            val lockedMatchCount = snapshot.matchCountFor(lockedCategory)
            val targetCategory = snapshot.autoJumpCategory
            val targetMatchCount = snapshot.matchCountFor(targetCategory)

            val targetSelected =
                when {
                    isCurrentQueryLocked -> lockedCategory
                    lockedMatchCount > 0 -> lockedCategory
                    targetMatchCount > 0 -> targetCategory
                    else -> selection.selectedCategory.takeIf { enabledSet.contains(it) } ?: lockedCategory
                }

            val updatedSelection =
                CategorySelectionState(
                    selectedCategory = targetSelected,
                    userLockedCategory = lockedCategory,
                    lockedAtQuery = selection.lockedAtQuery,
                )
            if (selection != updatedSelection) {
                categorySelectionFlow.compareAndSet(selection, updatedSelection)
            }
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetSelected,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        val validActive = selection.selectedCategory.takeIf { enabledSet.contains(it) }
        if (validActive == null) {
            val fallback = snapshot.autoJumpCategory
            categorySelectionFlow.compareAndSet(
                selection,
                CategorySelectionState(selectedCategory = fallback, userLockedCategory = null),
            )
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = fallback,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        val currentCount = snapshot.matchCountFor(validActive)
        val targetCategory = snapshot.autoJumpCategory
        val targetCount = snapshot.matchCountFor(targetCategory)

        if (validActive == targetCategory || targetCount == 0) {
            val normalized =
                CategorySelectionState(
                    selectedCategory = validActive,
                    userLockedCategory = null,
                )
            if (selection != normalized) {
                categorySelectionFlow.compareAndSet(selection, normalized)
            }
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = validActive,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        if (currentCount == 0 && targetCount > 0) {
            categorySelectionFlow.compareAndSet(
                selection,
                CategorySelectionState(selectedCategory = targetCategory, userLockedCategory = null),
            )
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        val targetBestTier = snapshot.bestTierFor(targetCategory)
        val currentBestTier = snapshot.bestTierFor(validActive)
        val targetHasSuperiorExactOrPrefix =
            targetBestTier == MatchTier.EXACT_OR_PREFIX &&
                (currentBestTier == null || targetBestTier.baseScore > currentBestTier.baseScore)

        val shouldAutoJump =
            validActive == snapshot.defaultCategory ||
                targetCategory == SearchCategory.APPS ||
                targetHasSuperiorExactOrPrefix

        if (!shouldAutoJump) {
            val normalized =
                CategorySelectionState(
                    selectedCategory = validActive,
                    userLockedCategory = null,
                )
            if (selection != normalized) {
                categorySelectionFlow.compareAndSet(selection, normalized)
            }
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = validActive,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        if (autoJumpDelayMs <= 0L) {
            categorySelectionFlow.compareAndSet(
                selection,
                CategorySelectionState(selectedCategory = targetCategory, userLockedCategory = null),
            )
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
            return
        }

        emit(
            OverlayUiState(
                snapshot = snapshot,
                selectedCategory = validActive,
                enabledCategoriesSet = enabledSet,
                isSearchingMoreFiles = isSearchingMoreFiles,
                hasSearchedMoreFiles = hasDeepMatch,
                deepFileMatchCount = deepFileMatchCount,
            ),
        )
        delay(autoJumpDelayMs)
        val jumped =
            CategorySelectionState(
                selectedCategory = targetCategory,
                userLockedCategory = null,
            )
        if (categorySelectionFlow.compareAndSet(selection, jumped)) {
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                    deepFileMatchCount = deepFileMatchCount,
                ),
            )
        }
    }

    /**
     * Dispatches user intent actions to update state or trigger side effects.
     */
    fun onAction(action: OverlayAction) {
        when (action) {
            is OverlayAction.QueryChanged -> handleQueryChanged(action.query)
            OverlayAction.ClearQuery -> handleClearQuery()
            is OverlayAction.CategorySelected -> handleCategorySelected(action.category)
            is OverlayAction.ImeGo -> handleImeGo(action.visibleCategory)
            OverlayAction.LoadMoreFiles -> handleLoadMoreFiles()
            is OverlayAction.AppClicked -> handleAppClicked(action.app)
            is OverlayAction.ContactDialClicked -> handleContactDialClicked(action.contact)
            is OverlayAction.ContactMessageClicked -> handleContactMessageClicked(action.contact)
            is OverlayAction.FileClicked -> handleFileClicked(action.file)
            is OverlayAction.SettingClicked -> handleSettingClicked(action.setting)
            OverlayAction.DismissRequested -> _dismissEvent.tryEmit(Unit)
        }
    }

    private fun handleCategorySelected(category: SearchCategory) {
        categorySelectionFlow.value =
            CategorySelectionState(
                selectedCategory = category,
                userLockedCategory = category,
                lockedAtQuery = queryFlow.value,
            )
    }

    private fun handleQueryChanged(newQuery: String) {
        queryFlow.value = newQuery
        if (newQuery.isBlank()) {
            categorySelectionFlow.value = CategorySelectionState()
        }
    }

    private fun handleClearQuery() {
        queryFlow.value = ""
        categorySelectionFlow.value = CategorySelectionState()
        deepFileSearchFlow.value = DeepFileSearchState()
    }

    private fun handleLoadMoreFiles() {
        val trimmed = queryFlow.value.trim()
        if (trimmed.isEmpty() || deepFileSearchFlow.value.isSearching) return
        deepFileSearchFlow.value = DeepFileSearchState(query = trimmed, results = null, isSearching = true)
        viewModelScope.launch(searchDispatcher) {
            try {
                val deepResults = searchCatalog.searchMoreFiles(trimmed, SearchEngine.MAX_DEEP_SEARCH_FILES)
                if (queryFlow.value.trim() == trimmed) {
                    deepFileSearchFlow.value =
                        DeepFileSearchState(
                            query = trimmed,
                            results = deepResults,
                            isSearching = false,
                        )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (queryFlow.value.trim() == trimmed) {
                    deepFileSearchFlow.value =
                        DeepFileSearchState(
                            query = trimmed,
                            results = emptyList(),
                            isSearching = false,
                        )
                }
            }
        }
    }

    private fun handleAppClicked(appItem: AppItem) {
        effectiveTelemetryScope.launch(searchDispatcher) {
            settingsRepository.recordAppLaunch(appItem.packageName)
        }
        searchCatalog.launchApp(appItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleContactDialClicked(contact: ContactItem) {
        effectiveTelemetryScope.launch(searchDispatcher) {
            settingsRepository.recordContactUse(contact.id)
        }
        searchCatalog.dialContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleContactMessageClicked(contact: ContactItem) {
        effectiveTelemetryScope.launch(searchDispatcher) {
            settingsRepository.recordContactUse(contact.id)
        }
        searchCatalog.messageContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleFileClicked(fileItem: FileItem) {
        searchCatalog.openFile(fileItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleSettingClicked(settingItem: SettingItem) {
        effectiveTelemetryScope.launch(searchDispatcher) {
            settingsRepository.recordSettingLaunch(settingItem.id)
        }
        searchCatalog.launchSetting(settingItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun resolveImeGoCategory(
        currentState: OverlayUiState,
        visibleCategory: SearchCategory?,
    ): SearchCategory {
        if (visibleCategory != null) return visibleCategory
        val active = currentState.selectedCategory
        val selection = categorySelectionFlow.value
        val snapshot = currentState.snapshot
        val locked = selection.userLockedCategory?.takeIf { currentState.enabledCategoriesSet.contains(it) }
        if (locked != null) {
            val isCurrentQueryLocked = selection.lockedAtQuery == currentState.query
            val lockedCount = snapshot.matchCountFor(locked)
            val jump = snapshot.autoJumpCategory
            return if (!isCurrentQueryLocked && lockedCount == 0 && snapshot.matchCountFor(jump) > 0) jump else locked
        }
        val currentCount = snapshot.matchCountFor(active)
        val targetCategory = snapshot.autoJumpCategory
        val targetCount = snapshot.matchCountFor(targetCategory)
        if (active == targetCategory || targetCount == 0) return active
        if (currentCount == 0 && targetCount > 0) return targetCategory
        val targetBestTier = snapshot.bestTierFor(targetCategory)
        val currentBestTier = snapshot.bestTierFor(active)
        val targetHasSuperiorExactOrPrefix =
            targetBestTier == MatchTier.EXACT_OR_PREFIX &&
                (currentBestTier == null || targetBestTier.baseScore > currentBestTier.baseScore)
        val shouldAutoJump =
            active == snapshot.defaultCategory ||
                targetHasSuperiorExactOrPrefix
        return if (shouldAutoJump) targetCategory else active
    }

    private fun handleImeGo(visibleCategory: SearchCategory?) {
        val currentState = uiState.value
        val target = resolveImeGoCategory(currentState, visibleCategory)
        when (target) {
            SearchCategory.APPS -> {
                val app =
                    if (currentState.query.isBlank()) {
                        currentState.zeroStateApps.firstOrNull()
                    } else {
                        currentState.topApp
                    }
                if (app != null) {
                    effectiveTelemetryScope.launch(searchDispatcher) {
                        settingsRepository.recordAppLaunch(app.packageName)
                    }
                    if (searchCatalog.launchApp(app)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.SETTINGS -> {
                val setting = currentState.topSetting
                if (setting != null) {
                    effectiveTelemetryScope.launch(searchDispatcher) {
                        settingsRepository.recordSettingLaunch(setting.id)
                    }
                    if (searchCatalog.launchSetting(setting)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.CONTACTS -> {
                if (currentState.query.isBlank()) return
                val contact = currentState.topContact
                if (contact != null) {
                    effectiveTelemetryScope.launch(searchDispatcher) {
                        settingsRepository.recordContactUse(contact.id)
                    }
                    if (searchCatalog.dialContact(contact)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.FILES -> {
                val file = currentState.topFile
                if (file != null) {
                    if (searchCatalog.openFile(file)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
        }
    }

    /**
     * Forces an asynchronous refresh across all data sources.
     */
    fun refreshSources() {
        searchCatalog.forceRefresh()
    }

    companion object {
        const val DEFAULT_AUTO_JUMP_DELAY_MS = 250L

        fun provideFactory(
            searchCatalog: SearchCatalog,
            settingsRepository: SettingsRepository,
            searchEngine: SearchEngine = SearchEngine(),
            searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
            autoJumpDelayMs: Long = DEFAULT_AUTO_JUMP_DELAY_MS,
            telemetryScope: CoroutineScope? = null,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    OverlayViewModel(
                        searchCatalog = searchCatalog,
                        settingsRepository = settingsRepository,
                        searchEngine = searchEngine,
                        searchDispatcher = searchDispatcher,
                        autoJumpDelayMs = autoJumpDelayMs,
                        telemetryScope = telemetryScope,
                    ) as T
            }
    }
}
