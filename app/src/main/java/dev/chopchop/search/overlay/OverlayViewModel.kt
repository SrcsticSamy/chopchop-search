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
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SearchEngine
import dev.chopchop.search.search.SearchQueryRequest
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

private data class DeepFileSearchState(
    val query: String = "",
    val results: List<FileItem>? = null,
    val isSearching: Boolean = false,
)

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
        val resolution =
            OverlayAutoJumpReducer.resolveSelection(
                snapshot = snapshot,
                enabledSet = enabledSet,
                selection = selection,
            )

        val baseState =
            OverlayUiState(
                snapshot = snapshot,
                selectedCategory = resolution.immediateCategory,
                enabledCategoriesSet = enabledSet,
                isSearchingMoreFiles = trimmed.isNotEmpty() && isSearchingMoreFiles,
                hasSearchedMoreFiles = trimmed.isNotEmpty() && hasDeepMatch,
                deepFileMatchCount = if (trimmed.isNotEmpty()) deepFileMatchCount else 0,
            )

        if (resolution.delayedJumpCategory == null) {
            if (selection != resolution.immediateSelection) {
                categorySelectionFlow.compareAndSet(selection, resolution.immediateSelection)
            }
            emit(baseState)
            return
        }

        if (autoJumpDelayMs <= 0L) {
            val jumped = resolution.delayedSelection!!
            categorySelectionFlow.compareAndSet(selection, jumped)
            emit(baseState.copy(selectedCategory = resolution.delayedJumpCategory))
            return
        }

        emit(baseState)
        delay(autoJumpDelayMs)
        val jumped = resolution.delayedSelection!!
        if (categorySelectionFlow.compareAndSet(selection, jumped)) {
            emit(baseState.copy(selectedCategory = resolution.delayedJumpCategory))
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

    private fun handleImeGo(visibleCategory: SearchCategory?) {
        val currentState = uiState.value
        val target =
            OverlayAutoJumpReducer.resolveImeGoCategory(
                currentState = currentState,
                selection = categorySelectionFlow.value,
                visibleCategory = visibleCategory,
            )
        when (target) {
            SearchCategory.APPS -> {
                val app = if (currentState.query.isBlank()) currentState.zeroStateApps.firstOrNull() else currentState.topApp
                if (app != null) {
                    effectiveTelemetryScope.launch(searchDispatcher) { settingsRepository.recordAppLaunch(app.packageName) }
                    if (searchCatalog.launchApp(app)) _dismissEvent.tryEmit(Unit)
                }
            }
            SearchCategory.SETTINGS -> {
                val setting = currentState.topSetting ?: return
                effectiveTelemetryScope.launch(searchDispatcher) { settingsRepository.recordSettingLaunch(setting.id) }
                if (searchCatalog.launchSetting(setting)) _dismissEvent.tryEmit(Unit)
            }
            SearchCategory.CONTACTS -> {
                if (currentState.query.isBlank()) return
                val contact = currentState.topContact ?: return
                effectiveTelemetryScope.launch(searchDispatcher) { settingsRepository.recordContactUse(contact.id) }
                if (searchCatalog.dialContact(contact)) _dismissEvent.tryEmit(Unit)
            }
            SearchCategory.FILES -> {
                val file = currentState.topFile ?: return
                if (searchCatalog.openFile(file)) _dismissEvent.tryEmit(Unit)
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
