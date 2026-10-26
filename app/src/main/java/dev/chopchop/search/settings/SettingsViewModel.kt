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

data class SettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = false,
)

class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> =
        repository.userSettings
            .map { settings ->
                SettingsUiState(
                    userSettings = settings,
                    isLoading = false,
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = SettingsUiState(isLoading = false),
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

    fun onCompleteOnboarding() {
        viewModelScope.launch {
            repository.updateOnboardingCompleted(true)
        }
    }

    fun onReopenOnboarding() {
        viewModelScope.launch {
            repository.updateOnboardingCompleted(false)
        }
    }

    companion object {
        fun provideFactory(repository: SettingsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                        return SettingsViewModel(repository) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
