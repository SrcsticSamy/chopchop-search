package dev.chopchop.search.settings

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Fake implementation of [SettingsRepository] for JVM testing.
 *
 * FE Analogy: In-memory mock store / mock API service for Jest/Vitest unit tests.
 */
class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings.asStateFlow()

    override suspend fun updateGesture(gesture: GestureType) {
        _userSettings.update { it.copy(selectedGesture = gesture) }
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        _userSettings.update { it.copy(sensitivity = sensitivity) }
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        _userSettings.update { current ->
            val set = current.enabledCategories.toMutableSet()
            if (enabled) set.add(category) else set.remove(category)
            current.copy(enabledCategories = set)
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        _userSettings.update { it.copy(themeMode = themeMode) }
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        _userSettings.update { it.copy(dynamicColor = enabled) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeSettingsRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeSettingsRepository()
        viewModel = SettingsViewModel(repository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.subscribeUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
    }

    @Test
    fun initialState_emitsDefaultSettings() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()
            val state = viewModel.uiState.value

            assertFalse(state.isLoading)
            assertEquals(GestureType.DOUBLE_CHOP, state.userSettings.selectedGesture)
            assertEquals(GestureSensitivity.MEDIUM, state.userSettings.sensitivity)
            assertTrue(state.userSettings.enabledCategories.contains(SearchCategory.APPS))
            assertTrue(state.userSettings.enabledCategories.contains(SearchCategory.CONTACTS))
            assertTrue(state.userSettings.enabledCategories.contains(SearchCategory.FILES))
            assertEquals(ThemeMode.SYSTEM, state.userSettings.themeMode)
            assertTrue(state.userSettings.dynamicColor)
        }

    @Test
    fun onGestureSelected_updatesSelectedGesture() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onGestureSelected(GestureType.DOUBLE_WRIST_TWIST)
            advanceUntilIdle()

            assertEquals(GestureType.DOUBLE_WRIST_TWIST, viewModel.uiState.value.userSettings.selectedGesture)
        }

    @Test
    fun onSensitivityChanged_updatesSensitivity() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onSensitivityChanged(GestureSensitivity.HIGH)
            advanceUntilIdle()

            assertEquals(GestureSensitivity.HIGH, viewModel.uiState.value.userSettings.sensitivity)
        }

    @Test
    fun onCategoryToggled_disablesAndEnablesCategory() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onCategoryToggled(SearchCategory.FILES, false)
            advanceUntilIdle()

            assertFalse(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.FILES),
            )

            viewModel.onCategoryToggled(SearchCategory.FILES, true)
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.FILES),
            )
        }

    @Test
    fun onThemeModeSelected_updatesThemeMode() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onThemeModeSelected(ThemeMode.DARK)
            advanceUntilIdle()

            assertEquals(ThemeMode.DARK, viewModel.uiState.value.userSettings.themeMode)
        }

    @Test
    fun onDynamicColorToggled_updatesDynamicColor() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onDynamicColorToggled(false)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.userSettings.dynamicColor)
        }
}
