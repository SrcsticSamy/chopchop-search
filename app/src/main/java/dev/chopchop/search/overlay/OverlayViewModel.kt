package dev.chopchop.search.overlay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.AppRepository
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.ContactRepository
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.FileRepository
import dev.chopchop.search.search.SearchEngine
import dev.chopchop.search.search.SearchQueryRequest
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.SystemSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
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

/**
 * Empty/no-op default implementation of [ContactRepository].
 */
internal object EmptyContactRepository : ContactRepository {
    override val contacts: StateFlow<List<ContactItem>> = MutableStateFlow(emptyList())

    override fun dialContact(contact: ContactItem): Boolean = false

    override fun messageContact(contact: ContactItem): Boolean = false

    override fun refreshContacts() {}

    override fun hasContactsPermission(): Boolean = false
}

/**
 * Empty/no-op default implementation of [FileRepository].
 */
internal object EmptyFileRepository : FileRepository {
    override val files: StateFlow<List<FileItem>> = MutableStateFlow(emptyList())

    override fun openFile(fileItem: FileItem): Boolean = false

    override fun refreshFiles() {}

    override fun hasFileAccess(): Boolean = false
}

/**
 * Empty/no-op default implementation of [SystemSettingsRepository].
 */
internal object EmptySystemSettingsRepository : SystemSettingsRepository {
    override val settings: StateFlow<List<SettingItem>> = MutableStateFlow(emptyList())

    override fun launchSetting(item: SettingItem): Boolean = false

    override fun refreshSettings() {}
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
) {
    val query: String
        get() = snapshot.query
    val zeroStateApps: List<AppItem>
        get() = snapshot.zeroStateApps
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
    val activeCategory: SearchCategory = SearchCategory.APPS,
    val isUserLocked: Boolean = false,
)

private data class SearchInputs(
    val query: String,
    val apps: List<AppItem>,
    val contacts: List<ContactItem>,
    val files: List<FileItem>,
    val settingsList: List<SettingItem>,
    val settings: UserSettings,
    val deepState: DeepFileSearchState,
    val selectionState: CategorySelectionState,
)

/**
 * ViewModel managing search overlay UI state and user interactions (UDF pattern).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverlayViewModel(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    private val contactRepository: ContactRepository = EmptyContactRepository,
    private val fileRepository: FileRepository = EmptyFileRepository,
    private val systemSettingsRepository: SystemSettingsRepository = EmptySystemSettingsRepository,
    private val searchEngine: SearchEngine = SearchEngine(),
    private val searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val autoJumpDelayMs: Long = DEFAULT_AUTO_JUMP_DELAY_MS,
) : ViewModel() {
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
            combine(
                queryFlow,
                appRepository.installedApps,
                contactRepository.contacts,
            ) { q, a, c -> Triple(q, a, c) },
            combine(
                fileRepository.files,
                systemSettingsRepository.settings,
                settingsRepository.userSettings,
            ) { f, st, s -> Triple(f, st, s) },
            deepFileSearchFlow,
            categorySelectionFlow,
        ) { (query, apps, contacts), (files, settingsList, settings), deepState, selectionState ->
            SearchInputs(
                query = query,
                apps = apps,
                contacts = contacts,
                files = files,
                settingsList = settingsList,
                settings = settings,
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

        val snapshot =
            searchEngine.search(
                SearchQueryRequest(
                    query = inputs.query,
                    apps = inputs.apps,
                    contacts = inputs.contacts,
                    files = inputs.files,
                    settings = inputs.settingsList,
                    deepFiles = if (hasDeepMatch) inputs.deepState.results else null,
                    enabledCategories = inputs.settings.enabledCategories,
                    appUsage = inputs.settings.appUsage,
                ),
            )

        val enabledSet = inputs.settings.enabledCategories
        val selection = inputs.selectionState
        val validActive = selection.activeCategory.takeIf { enabledSet.contains(it) }

        if (trimmed.isEmpty()) {
            val effectiveCategory =
                if (selection.isUserLocked && validActive != null) {
                    validActive
                } else {
                    snapshot.defaultCategory
                }
            val normalizedSelection =
                CategorySelectionState(
                    activeCategory = effectiveCategory,
                    isUserLocked = selection.isUserLocked && validActive != null,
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
                ),
            )
            return
        }

        if (selection.isUserLocked && validActive != null) {
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = validActive,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                ),
            )
            return
        }

        if (validActive == null) {
            val fallback = snapshot.autoJumpCategory
            categorySelectionFlow.compareAndSet(
                selection,
                CategorySelectionState(activeCategory = fallback, isUserLocked = false),
            )
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = fallback,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                ),
            )
            return
        }

        val currentCount = snapshot.matchCountFor(validActive)
        val targetCategory = snapshot.autoJumpCategory
        val shouldAutoJump =
            validActive != targetCategory &&
                (
                    currentCount == 0 ||
                        validActive == snapshot.defaultCategory ||
                        targetCategory == SearchCategory.APPS
                )

        if (!shouldAutoJump) {
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = validActive,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
                ),
            )
            return
        }

        if (autoJumpDelayMs <= 0L) {
            categorySelectionFlow.compareAndSet(
                selection,
                CategorySelectionState(activeCategory = targetCategory, isUserLocked = false),
            )
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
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
            ),
        )
        delay(autoJumpDelayMs)
        val jumped =
            CategorySelectionState(
                activeCategory = targetCategory,
                isUserLocked = false,
            )
        if (categorySelectionFlow.compareAndSet(selection, jumped)) {
            emit(
                OverlayUiState(
                    snapshot = snapshot,
                    selectedCategory = targetCategory,
                    enabledCategoriesSet = enabledSet,
                    isSearchingMoreFiles = isSearchingMoreFiles,
                    hasSearchedMoreFiles = hasDeepMatch,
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
        categorySelectionFlow.value = CategorySelectionState(activeCategory = category, isUserLocked = true)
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
        if (trimmed.isEmpty()) return
        deepFileSearchFlow.value = DeepFileSearchState(query = trimmed, results = null, isSearching = true)
        viewModelScope.launch(searchDispatcher) {
            val deepResults = fileRepository.searchMoreFiles(trimmed, SearchEngine.MAX_DEEP_SEARCH_FILES)
            if (queryFlow.value.trim() == trimmed) {
                deepFileSearchFlow.value =
                    DeepFileSearchState(
                        query = trimmed,
                        results = deepResults,
                        isSearching = false,
                    )
            }
        }
    }

    private fun handleAppClicked(appItem: AppItem) {
        viewModelScope.launch(searchDispatcher) {
            settingsRepository.recordAppLaunch(appItem.packageName)
        }
        appRepository.launchApp(appItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleContactDialClicked(contact: ContactItem) {
        contactRepository.dialContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleContactMessageClicked(contact: ContactItem) {
        contactRepository.messageContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleFileClicked(fileItem: FileItem) {
        fileRepository.openFile(fileItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleSettingClicked(settingItem: SettingItem) {
        systemSettingsRepository.launchSetting(settingItem)
        _dismissEvent.tryEmit(Unit)
    }

    private fun handleImeGo(visibleCategory: SearchCategory?) {
        val currentState = uiState.value
        val target = visibleCategory ?: currentState.selectedCategory
        when (target) {
            SearchCategory.APPS -> {
                val app = currentState.topApp
                if (app != null) {
                    viewModelScope.launch(searchDispatcher) {
                        settingsRepository.recordAppLaunch(app.packageName)
                    }
                    if (appRepository.launchApp(app)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.SETTINGS -> {
                val setting = currentState.topSetting
                if (setting != null) {
                    if (systemSettingsRepository.launchSetting(setting)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.CONTACTS -> {
                val contact = currentState.topContact
                if (contact != null) {
                    if (contactRepository.dialContact(contact)) {
                        _dismissEvent.tryEmit(Unit)
                    }
                }
            }
            SearchCategory.FILES -> {
                val file = currentState.topFile
                if (file != null) {
                    if (fileRepository.openFile(file)) {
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
        appRepository.refreshApps()
        contactRepository.refreshContacts()
        fileRepository.refreshFiles()
        systemSettingsRepository.refreshSettings()
    }

    companion object {
        const val DEFAULT_AUTO_JUMP_DELAY_MS = 150L

        fun provideFactory(
            appRepository: AppRepository,
            settingsRepository: SettingsRepository,
            contactRepository: ContactRepository = EmptyContactRepository,
            fileRepository: FileRepository = EmptyFileRepository,
            systemSettingsRepository: SystemSettingsRepository = EmptySystemSettingsRepository,
            searchEngine: SearchEngine = SearchEngine(),
            searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
            autoJumpDelayMs: Long = DEFAULT_AUTO_JUMP_DELAY_MS,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    OverlayViewModel(
                        appRepository = appRepository,
                        settingsRepository = settingsRepository,
                        contactRepository = contactRepository,
                        fileRepository = fileRepository,
                        systemSettingsRepository = systemSettingsRepository,
                        searchEngine = searchEngine,
                        searchDispatcher = searchDispatcher,
                        autoJumpDelayMs = autoJumpDelayMs,
                    ) as T
            }
    }
}
