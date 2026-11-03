package dev.chopchop.search.overlay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.AppRepository
import dev.chopchop.search.search.AppSearchFilter
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.ContactRepository
import dev.chopchop.search.search.ContactSearchFilter
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.FileRepository
import dev.chopchop.search.search.FileSearchFilter
import dev.chopchop.search.search.MatchTier
import dev.chopchop.search.search.SearchConstants
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.search.SettingSearchFilter
import dev.chopchop.search.search.SystemSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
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
        if (topApp != null) searchResults.filter { it != topApp } else searchResults
    val remainingSettings: List<SettingItem> =
        if (settingResults.isNotEmpty()) settingResults.drop(1) else emptyList()
    val remainingContacts: List<ContactItem> =
        if (contactResults.isNotEmpty()) contactResults.drop(1) else emptyList()
    val remainingFiles: List<FileItem> =
        if (fileResults.isNotEmpty()) fileResults.drop(1) else emptyList()

    val categoryCounts: Map<SearchCategory, Int> =
        mapOf(
            SearchCategory.APPS to searchResults.size,
            SearchCategory.SETTINGS to settingResults.size,
            SearchCategory.CONTACTS to contactResults.size,
            SearchCategory.FILES to fileResults.size,
        )

    val enabledCategories: List<SearchCategory> =
        buildList {
            if (isAppsCategoryEnabled) add(SearchCategory.APPS)
            if (isSettingsCategoryEnabled) add(SearchCategory.SETTINGS)
            if (isContactsCategoryEnabled) add(SearchCategory.CONTACTS)
            if (isFilesCategoryEnabled) add(SearchCategory.FILES)
        }.ifEmpty { listOf(SearchCategory.APPS) }

    val selectedPageIndex: Int =
        enabledCategories.indexOf(selectedCategory).coerceAtLeast(0)

    fun matchCountFor(category: SearchCategory): Int = categoryCounts[category] ?: 0
}

private data class DeepFileSearchState(
    val query: String = "",
    val results: List<FileItem>? = null,
    val isSearching: Boolean = false,
)

/**
 * ViewModel managing search overlay UI state and user interactions (UDF pattern).
 */
class OverlayViewModel(
    private val appRepository: AppRepository,
    private val settingsRepository: SettingsRepository,
    private val contactRepository: ContactRepository = EmptyContactRepository,
    private val fileRepository: FileRepository = EmptyFileRepository,
    private val systemSettingsRepository: SystemSettingsRepository = EmptySystemSettingsRepository,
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
            val isAppsEnabled = settings.enabledCategories.contains(SearchCategory.APPS)
            val isContactsEnabled = settings.enabledCategories.contains(SearchCategory.CONTACTS)
            val isFilesEnabled = settings.enabledCategories.contains(SearchCategory.FILES)
            val isSettingsEnabled = settings.enabledCategories.contains(SearchCategory.SETTINGS)
            val trimmed = query.trim()

            val defaultFallback =
                SearchCategory.entries.firstOrNull { settings.enabledCategories.contains(it) }
                    ?: SearchCategory.APPS
            val activeUserSelectedCategory =
                userSelectedCategory?.takeIf { settings.enabledCategories.contains(it) }

            if (trimmed.isEmpty()) {
                val zeroApps =
                    if (isAppsEnabled) {
                        apps
                            .sortedWith(
                                compareByDescending<AppItem> { settings.appUsage[it.packageName]?.launchCount ?: 0 }
                                    .thenByDescending { settings.appUsage[it.packageName]?.lastLaunchedAtMillis ?: 0L }
                                    .thenBy { it.label.lowercase() },
                            ).take(SearchConstants.MAX_ZERO_STATE_APPS)
                    } else {
                        emptyList()
                    }
                val zeroSettings =
                    if (isSettingsEnabled) {
                        settingsList.take(SearchConstants.MAX_ZERO_STATE_APPS)
                    } else {
                        emptyList()
                    }
                val zeroContacts =
                    if (isContactsEnabled) {
                        contacts.take(SearchConstants.MAX_ZERO_STATE_APPS)
                    } else {
                        emptyList()
                    }
                val zeroFiles =
                    if (isFilesEnabled) {
                        files.take(SearchConstants.MAX_ZERO_STATE_APPS)
                    } else {
                        emptyList()
                    }
                OverlayUiState(
                    query = query,
                    zeroStateApps = zeroApps,
                    zeroStateSettings = zeroSettings,
                    zeroStateContacts = zeroContacts,
                    zeroStateFiles = zeroFiles,
                    searchResults = emptyList(),
                    contactResults = emptyList(),
                    fileResults = emptyList(),
                    settingResults = emptyList(),
                    topHit = null,
                    selectedCategory = activeUserSelectedCategory ?: defaultFallback,
                    isAppsCategoryEnabled = isAppsEnabled,
                    isContactsCategoryEnabled = isContactsEnabled,
                    isFilesCategoryEnabled = isFilesEnabled,
                    isSettingsCategoryEnabled = isSettingsEnabled,
                    isSearchingMoreFiles = false,
                    hasSearchedMoreFiles = false,
                )
            } else {
                val rankedApps =
                    if (isAppsEnabled) {
                        AppSearchFilter.rank(apps, trimmed, settings.appUsage)
                    } else {
                        emptyList()
                    }
                val searchResults = rankedApps.map { it.item }
                val topHit = if (isAppsEnabled) AppSearchFilter.findTopHitFromRanked(rankedApps) else null

                val rankedContacts =
                    if (isContactsEnabled) ContactSearchFilter.rank(contacts, trimmed) else emptyList()
                val contactResults = rankedContacts.map { it.item }

                val hasDeepMatch = isFilesEnabled && deepState.query == trimmed && deepState.results != null
                val combinedFiles =
                    if (hasDeepMatch) {
                        (files + deepState.results.orEmpty()).distinctBy { it.path }
                    } else {
                        files
                    }
                val rankedFiles =
                    if (isFilesEnabled) {
                        FileSearchFilter.rank(combinedFiles, trimmed)
                    } else {
                        emptyList()
                    }
                val fileResults = rankedFiles.map { it.item }

                val rankedSettings =
                    if (isSettingsEnabled) SettingSearchFilter.rank(settingsList, trimmed) else emptyList()
                val settingResults = rankedSettings.map { it.item }

                val autoJumpCategory =
                    if (searchResults.isNotEmpty() &&
                        (rankedApps.firstOrNull()?.tier?.baseScore ?: 0) >= MatchTier.SUBSEQUENCE.baseScore
                    ) {
                        SearchCategory.APPS
                    } else {
                        val candidates =
                            listOfNotNull(
                                if (searchResults.isNotEmpty()) {
                                    SearchCategory.APPS to (rankedApps.firstOrNull()?.score ?: 0)
                                } else {
                                    null
                                },
                                if (settingResults.isNotEmpty()) {
                                    SearchCategory.SETTINGS to (rankedSettings.firstOrNull()?.score ?: 0)
                                } else {
                                    null
                                },
                                if (contactResults.isNotEmpty()) {
                                    SearchCategory.CONTACTS to (rankedContacts.firstOrNull()?.score ?: 0)
                                } else {
                                    null
                                },
                                if (fileResults.isNotEmpty()) {
                                    SearchCategory.FILES to (rankedFiles.firstOrNull()?.score ?: 0)
                                } else {
                                    null
                                },
                            )
                        val best = candidates.filter { it.second > 0 }.maxByOrNull { it.second }
                        best?.first ?: defaultFallback
                    }

                val effectiveCategory = activeUserSelectedCategory ?: autoJumpCategory

                OverlayUiState(
                    query = query,
                    zeroStateApps = emptyList(),
                    zeroStateSettings = emptyList(),
                    zeroStateContacts = emptyList(),
                    zeroStateFiles = emptyList(),
                    searchResults = searchResults,
                    contactResults = contactResults,
                    fileResults = fileResults,
                    settingResults = settingResults,
                    topHit = topHit,
                    selectedCategory = effectiveCategory,
                    isAppsCategoryEnabled = isAppsEnabled,
                    isContactsCategoryEnabled = isContactsEnabled,
                    isFilesCategoryEnabled = isFilesEnabled,
                    isSettingsCategoryEnabled = isSettingsEnabled,
                    isSearchingMoreFiles = isFilesEnabled && deepState.query == trimmed && deepState.isSearching,
                    hasSearchedMoreFiles = hasDeepMatch,
                )
            }
        }.flowOn(searchDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = OverlayUiState(),
            )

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
            val deepResults = fileRepository.searchMoreFiles(trimmed, SearchConstants.MAX_DEEP_SEARCH_FILES)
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
                        searchDispatcher = searchDispatcher,
                    ) as T
            }
    }
}
