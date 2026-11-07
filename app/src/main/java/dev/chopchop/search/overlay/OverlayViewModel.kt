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
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.SystemSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val query: String = "",
    val zeroStateApps: List<AppItem> = emptyList(),
    val zeroStateSettings: List<SettingItem> = emptyList(),
    val zeroStateContacts: List<ContactItem> = emptyList(),
    val zeroStateFiles: List<FileItem> = emptyList(),
    val searchResults: List<AppItem> = emptyList(),
    val contactResults: List<ContactItem> = emptyList(),
    val fileResults: List<FileItem> = emptyList(),
    val settingResults: List<SettingItem> = emptyList(),
    val topHit: AppItem? = null,
    val selectedCategory: SearchCategory = SearchCategory.APPS,
    val isAppsCategoryEnabled: Boolean = true,
    val isContactsCategoryEnabled: Boolean = true,
    val isFilesCategoryEnabled: Boolean = true,
    val isSettingsCategoryEnabled: Boolean = true,
    val isSearchingMoreFiles: Boolean = false,
    val hasSearchedMoreFiles: Boolean = false,
) {
    val topApp: AppItem? = topHit ?: searchResults.firstOrNull()
    val topSetting: SettingItem? = settingResults.firstOrNull()
    val topContact: ContactItem? = contactResults.firstOrNull()
    val topFile: FileItem? = fileResults.firstOrNull()

    val remainingApps: List<AppItem> =
        when {
            topApp == null || searchResults.isEmpty() -> searchResults
            searchResults[0] == topApp -> searchResults.drop(1)
            else -> searchResults.filter { it != topApp }
        }
    val remainingSettings: List<SettingItem> =
        if (settingResults.isNotEmpty()) settingResults.drop(1) else emptyList()
    val remainingContacts: List<ContactItem> =
        if (contactResults.isNotEmpty()) contactResults.drop(1) else emptyList()
    val remainingFiles: List<FileItem> =
        if (fileResults.isNotEmpty()) fileResults.drop(1) else emptyList()

    val categoryCounts: Map<SearchCategory, Int> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        mapOf(
            SearchCategory.APPS to searchResults.size,
            SearchCategory.SETTINGS to settingResults.size,
            SearchCategory.CONTACTS to contactResults.size,
            SearchCategory.FILES to fileResults.size,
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

    fun matchCountFor(category: SearchCategory): Int =
        when (category) {
            SearchCategory.APPS -> searchResults.size
            SearchCategory.SETTINGS -> settingResults.size
            SearchCategory.CONTACTS -> contactResults.size
            SearchCategory.FILES -> fileResults.size
        }
}

private data class DeepFileSearchState(
    val query: String = "",
    val results: List<FileItem>? = null,
    val isSearching: Boolean = false,
)

private data class SearchInputs(
    val query: String,
    val apps: List<AppItem>,
    val contacts: List<ContactItem>,
    val files: List<FileItem>,
    val settingsList: List<SettingItem>,
    val settings: UserSettings,
    val deepState: DeepFileSearchState,
    val userSelectedCategory: SearchCategory?,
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
) : ViewModel() {
    private val queryFlow = MutableStateFlow("")
    private val deepFileSearchFlow = MutableStateFlow(DeepFileSearchState())
    private val userSelectedCategoryFlow = MutableStateFlow<SearchCategory?>(null)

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
            userSelectedCategoryFlow,
        ) { (query, apps, contacts), (files, settingsList, settings), deepState, userSelectedCategory ->
            SearchInputs(
                query = query,
                apps = apps,
                contacts = contacts,
                files = files,
                settingsList = settingsList,
                settings = settings,
                deepState = deepState,
                userSelectedCategory = userSelectedCategory,
            )
        }.mapLatest { inputs ->
            computeUiState(inputs)
        }.flowOn(searchDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = OverlayUiState(),
            )

    private suspend fun computeUiState(inputs: SearchInputs): OverlayUiState {
        val (query, apps, contacts, files, settingsList, settings, deepState, userSelectedCategory) = inputs

        val isAppsEnabled = settings.enabledCategories.contains(SearchCategory.APPS)
        val isContactsEnabled = settings.enabledCategories.contains(SearchCategory.CONTACTS)
        val isFilesEnabled = settings.enabledCategories.contains(SearchCategory.FILES)
        val isSettingsEnabled = settings.enabledCategories.contains(SearchCategory.SETTINGS)
        val trimmed = query.trim()

        val hasDeepMatch =
            trimmed.isNotEmpty() &&
                isFilesEnabled &&
                deepState.query == trimmed &&
                deepState.results != null

        val snapshot =
            searchEngine.search(
                SearchQueryRequest(
                    query = query,
                    apps = apps,
                    contacts = contacts,
                    files = files,
                    settings = settingsList,
                    deepFiles = if (hasDeepMatch) deepState.results else null,
                    enabledCategories = settings.enabledCategories,
                    appUsage = settings.appUsage,
                ),
            )

        val activeUserSelectedCategory =
            userSelectedCategory?.takeIf { settings.enabledCategories.contains(it) }
        val selectedCategory = activeUserSelectedCategory ?: snapshot.autoJumpCategory

        return OverlayUiState(
            query = query,
            zeroStateApps = snapshot.zeroStateApps,
            zeroStateSettings = snapshot.zeroStateSettings,
            zeroStateContacts = snapshot.zeroStateContacts,
            zeroStateFiles = snapshot.zeroStateFiles,
            searchResults = snapshot.appResults,
            contactResults = snapshot.contactResults,
            fileResults = snapshot.fileResults,
            settingResults = snapshot.settingResults,
            topHit = snapshot.topAppHit,
            selectedCategory = selectedCategory,
            isAppsCategoryEnabled = isAppsEnabled,
            isContactsCategoryEnabled = isContactsEnabled,
            isFilesCategoryEnabled = isFilesEnabled,
            isSettingsCategoryEnabled = isSettingsEnabled,
            isSearchingMoreFiles =
                trimmed.isNotEmpty() &&
                    isFilesEnabled &&
                    deepState.query == trimmed &&
                    deepState.isSearching,
            hasSearchedMoreFiles = hasDeepMatch,
        )
    }

    /**
     * Updates the user-selected category tab.
     */
    fun onCategorySelected(category: SearchCategory) {
        userSelectedCategoryFlow.value = category
    }

    /**
     * Updates the active keystroke query text.
     */
    fun onQueryChanged(newQuery: String) {
        queryFlow.value = newQuery
        if (newQuery.isBlank()) {
            userSelectedCategoryFlow.value = null
        }
    }

    /**
     * Clears the active query text.
     */
    fun onClearQuery() {
        queryFlow.value = ""
        userSelectedCategoryFlow.value = null
        deepFileSearchFlow.value = DeepFileSearchState()
    }

    /**
     * Triggers an on-demand deep file search across MediaStore SQLite and user folders.
     */
    fun onLoadMoreFilesClicked() {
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

    /**
     * Dispatches launch intent for the requested application and requests dismissal.
     */
    fun onAppClicked(appItem: AppItem) {
        viewModelScope.launch(searchDispatcher) {
            settingsRepository.recordAppLaunch(appItem.packageName)
        }
        appRepository.launchApp(appItem)
        _dismissEvent.tryEmit(Unit)
    }

    /**
     * Dispatches dial intent for the requested contact and requests dismissal.
     */
    fun onContactDialClicked(contact: ContactItem) {
        contactRepository.dialContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    /**
     * Dispatches message intent for the requested contact and requests dismissal.
     */
    fun onContactMessageClicked(contact: ContactItem) {
        contactRepository.messageContact(contact)
        _dismissEvent.tryEmit(Unit)
    }

    /**
     * Dispatches open file intent for the requested file item and requests dismissal.
     */
    fun onFileClicked(fileItem: FileItem) {
        fileRepository.openFile(fileItem)
        _dismissEvent.tryEmit(Unit)
    }

    /**
     * Dispatches launch intent for the requested setting item and requests dismissal.
     */
    fun onSettingClicked(settingItem: SettingItem) {
        systemSettingsRepository.launchSetting(settingItem)
        _dismissEvent.tryEmit(Unit)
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

    /**
     * Handles keyboard IME action "Go" / Enter on requested (or active) category page.
     * Launches top hit or first result and dismisses overlay.
     */
    fun onImeGoTriggered(category: SearchCategory = uiState.value.selectedCategory) {
        val currentState = uiState.value
        when (category) {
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

    companion object {
        fun provideFactory(
            appRepository: AppRepository,
            settingsRepository: SettingsRepository,
            contactRepository: ContactRepository = EmptyContactRepository,
            fileRepository: FileRepository = EmptyFileRepository,
            systemSettingsRepository: SystemSettingsRepository = EmptySystemSettingsRepository,
            searchEngine: SearchEngine = SearchEngine(),
            searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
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
                    ) as T
            }
    }
}
