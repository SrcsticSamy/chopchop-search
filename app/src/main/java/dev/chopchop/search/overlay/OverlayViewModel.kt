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
import dev.chopchop.search.search.SearchConstants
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
 * Immutable UI state for the ChopChop Spotlight search overlay.
 *
 * FE Analogy: Single source of truth state record for the search overlay component.
 *
 * @param query The active keystroke search text.
 * @param zeroStateApps Quick-launch app candidates displayed before the user types.
 * @param searchResults Filtered applications matching the current query.
 * @param contactResults Filtered device contacts matching the current query.
 * @param fileResults Filtered storage files matching the current query.
 * @param topHit Best prefix candidate highlighted as a featured card.
 * @param isAppsCategoryEnabled Whether the APPS category is toggled on in settings.
 * @param isContactsCategoryEnabled Whether the CONTACTS category is toggled on in settings.
 * @param isFilesCategoryEnabled Whether the FILES category is toggled on in settings.
 */
data class OverlayUiState(
    val query: String = "",
    val zeroStateApps: List<AppItem> = emptyList(),
    val searchResults: List<AppItem> = emptyList(),
    val contactResults: List<ContactItem> = emptyList(),
    val fileResults: List<FileItem> = emptyList(),
    val topHit: AppItem? = null,
    val isAppsCategoryEnabled: Boolean = true,
    val isContactsCategoryEnabled: Boolean = true,
    val isFilesCategoryEnabled: Boolean = true,
)

/**
 * ViewModel managing search overlay UI state and user interactions (UDF pattern).
 *
 * FE Analogy: React custom hook or Redux controller managing controlled input state,
 * useMemo filtering, and action dispatchers.
 */
class OverlayViewModel(
    private val appRepository: AppRepository,
    settingsRepository: SettingsRepository,
    private val contactRepository: ContactRepository = EmptyContactRepository,
    private val fileRepository: FileRepository = EmptyFileRepository,
    searchDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val queryFlow = MutableStateFlow("")

    private val _dismissEvent =
        MutableSharedFlow<Unit>(
            replay = 1,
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
            queryFlow,
            appRepository.installedApps,
            contactRepository.contacts,
            fileRepository.files,
            settingsRepository.userSettings,
        ) { query, apps, contacts, files, settings ->
            val isAppsEnabled = settings.enabledCategories.contains(SearchCategory.APPS)
            val isContactsEnabled = settings.enabledCategories.contains(SearchCategory.CONTACTS)
            val isFilesEnabled = settings.enabledCategories.contains(SearchCategory.FILES)
            val trimmed = query.trim()

            if (trimmed.isEmpty()) {
                val zeroApps =
                    if (isAppsEnabled) {
                        apps.take(SearchConstants.MAX_ZERO_STATE_APPS)
                    } else {
                        emptyList()
                    }
                OverlayUiState(
                    query = query,
                    zeroStateApps = zeroApps,
                    searchResults = emptyList(),
                    contactResults = emptyList(),
                    fileResults = emptyList(),
                    topHit = null,
                    isAppsCategoryEnabled = isAppsEnabled,
                    isContactsCategoryEnabled = isContactsEnabled,
                    isFilesCategoryEnabled = isFilesEnabled,
                )
            } else {
                val searchResults = if (isAppsEnabled) AppSearchFilter.filter(apps, trimmed) else emptyList()
                val topHit = if (isAppsEnabled) AppSearchFilter.findTopHit(apps, trimmed) else null
                val contactResults =
                    if (isContactsEnabled) ContactSearchFilter.filter(contacts, trimmed) else emptyList()
                val fileResults =
                    if (isFilesEnabled) FileSearchFilter.filter(files, trimmed) else emptyList()

                OverlayUiState(
                    query = query,
                    zeroStateApps = emptyList(),
                    searchResults = searchResults,
                    contactResults = contactResults,
                    fileResults = fileResults,
                    topHit = topHit,
                    isAppsCategoryEnabled = isAppsEnabled,
                    isContactsCategoryEnabled = isContactsEnabled,
                    isFilesCategoryEnabled = isFilesEnabled,
                )
            }
        }.flowOn(searchDispatcher)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = OverlayUiState(),
            )

    /**
     * Updates the active keystroke query text.
     */
    fun onQueryChanged(newQuery: String) {
        queryFlow.value = newQuery
    }

    /**
     * Clears the active query text.
     */
    fun onClearQuery() {
        queryFlow.value = ""
    }

    /**
     * Dispatches launch intent for the requested application and requests dismissal.
     */
    fun onAppClicked(appItem: AppItem) {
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
     * Forces an asynchronous refresh across all data sources.
     */
    fun refreshSources() {
        appRepository.refreshApps()
        contactRepository.refreshContacts()
        fileRepository.refreshFiles()
    }

    /**
     * Handles keyboard IME action "Go" / Enter.
     * Launches top hit or first result and dismisses overlay.
     */
    fun onImeGoTriggered() {
        val currentState = uiState.value
        when {
            currentState.topHit != null -> {
                appRepository.launchApp(currentState.topHit)
                _dismissEvent.tryEmit(Unit)
            }
            currentState.searchResults.isNotEmpty() -> {
                appRepository.launchApp(currentState.searchResults.first())
                _dismissEvent.tryEmit(Unit)
            }
            currentState.contactResults.isNotEmpty() -> {
                contactRepository.dialContact(currentState.contactResults.first())
                _dismissEvent.tryEmit(Unit)
            }
            currentState.fileResults.isNotEmpty() -> {
                fileRepository.openFile(currentState.fileResults.first())
                _dismissEvent.tryEmit(Unit)
            }
        }
    }

    companion object {
        fun provideFactory(
            appRepository: AppRepository,
            settingsRepository: SettingsRepository,
            contactRepository: ContactRepository = EmptyContactRepository,
            fileRepository: FileRepository = EmptyFileRepository,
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
                        searchDispatcher = searchDispatcher,
                    ) as T
            }
    }
}
