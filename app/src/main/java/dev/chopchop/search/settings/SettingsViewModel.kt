package dev.chopchop.search.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * UI State for the Settings screen.
 *
 * FE Analogy: Root state interface for a Redux/Zustand slice.
 */
data class SettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = false,
)

/**
 * ViewModel managing settings screen state via Unidirectional Data Flow (UDF).
 *
 * FE Analogy: Custom React Hook combining useReducer/Zustand store with async dispatch actions.
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> =
        repository.userSettings
            .map { settings ->
                SettingsUiState(userSettings = settings, isLoading = false)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = SettingsUiState(isLoading = true),
            )

    fun onGestureSelected(gesture: GestureType) {
        viewModelScope.launch {
            repository.updateGesture(gesture)
        }
    }

    fun onSensitivityChanged(sensitivity: GestureSensitivity) {
        viewModelScope.launch {
            repository.updateSensitivity(sensitivity)
        }
    }

    fun onCategoryToggled(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        viewModelScope.launch {
            repository.toggleCategory(category, enabled)
        }
    }

    fun onThemeModeSelected(themeMode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(themeMode)
        }
    }

    fun onDynamicColorToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateDynamicColor(enabled)
        }
    }

    companion object {
        fun provideFactory(repository: SettingsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(repository) as T
            }
    }
}
