package dev.chopchop.search.overlay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.AppRepository
import dev.chopchop.search.search.AppSearchFilter
import dev.chopchop.search.search.SearchConstants
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Immutable UI state for the ChopChop Spotlight search overlay.
 *
 * FE Analogy: Single source of truth state record for the search overlay component.
 *
 * @param query The active keystroke search text.
 * @param zeroStateApps Quick-launch app candidates displayed before the user types.
 * @param searchResults Filtered applications matching the current query.
 * @param topHit Best prefix candidate highlighted as a featured card.
 * @param isAppsCategoryEnabled Whether the APPS category is toggled on in settings.
 */
data class OverlayUiState(
    val query: String = "",
    val zeroStateApps: List<AppItem> = emptyList(),
    val searchResults: List<AppItem> = emptyList(),
    val topHit: AppItem? = null,
    val isAppsCategoryEnabled: Boolean = true,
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
            settingsRepository.userSettings,
        ) { query, apps, settings ->
            val isAppsEnabled = settings.enabledCategories.contains(SearchCategory.APPS)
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
                    topHit = null,
                    isAppsCategoryEnabled = isAppsEnabled,
                )
            } else {
                if (!isAppsEnabled) {
                    OverlayUiState(
                        query = query,
                        zeroStateApps = emptyList(),
                        searchResults = emptyList(),
                        topHit = null,
                        isAppsCategoryEnabled = false,
                    )
                } else {
                    val searchResults = AppSearchFilter.filter(apps, trimmed)
                    val topHit = AppSearchFilter.findTopHit(apps, trimmed)
                    OverlayUiState(
                        query = query,
                        zeroStateApps = emptyList(),
                        searchResults = searchResults,
                        topHit = topHit,
                        isAppsCategoryEnabled = true,
                    )
                }
            }
        }.stateIn(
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
     * Handles keyboard IME action "Go" / Enter.
     * Launches top hit or first result and dismisses overlay.
     */
    fun onImeGoTriggered() {
        val currentState = uiState.value
        val target = currentState.topHit ?: currentState.searchResults.firstOrNull()
        if (target != null) {
            appRepository.launchApp(target)
            _dismissEvent.tryEmit(Unit)
        }
    }

    companion object {
        fun provideFactory(
            appRepository: AppRepository,
            settingsRepository: SettingsRepository,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = OverlayViewModel(appRepository, settingsRepository) as T
            }
    }
}
