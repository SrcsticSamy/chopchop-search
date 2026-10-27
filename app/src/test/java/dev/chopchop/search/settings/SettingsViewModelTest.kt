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
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings

    override suspend fun updateGesture(gesture: GestureType) {
        _userSettings.value = _userSettings.value.copy(selectedGesture = gesture)
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        _userSettings.value = _userSettings.value.copy(sensitivity = sensitivity)
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        val current = _userSettings.value.enabledCategories
        val updated = if (enabled) current + category else current - category
        _userSettings.value = _userSettings.value.copy(enabledCategories = updated)
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        _userSettings.value = _userSettings.value.copy(themeMode = themeMode)
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        _userSettings.value = _userSettings.value.copy(dynamicColor = enabled)
    }

    override suspend fun updateOnboardingCompleted(completed: Boolean) {
        _userSettings.value = _userSettings.value.copy(hasCompletedOnboarding = completed)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeRepository: FakeSettingsRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeSettingsRepository()
        viewModel = SettingsViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_hasLoadingTrueBeforeEmission() {
        val coldRepository =
            object : SettingsRepository by fakeRepository {
                override val userSettings: Flow<UserSettings> = kotlinx.coroutines.flow.emptyFlow()
            }
        val vm = SettingsViewModel(coldRepository)
        assertTrue(vm.uiState.value.isLoading)
    }

    @Test
    fun initialState_emitsDefaultSettings() =
        runTest {
            val state = viewModel.uiState.value
            assertEquals(UserSettings(), state.userSettings)
            assertFalse(state.isLoading)
        }

    @Test
    fun onGestureSelected_updatesSelectedGesture() =
        runTest {
            viewModel.onGestureSelected(GestureType.DOUBLE_WRIST_TWIST)
            assertEquals(GestureType.DOUBLE_WRIST_TWIST, viewModel.uiState.value.userSettings.selectedGesture)
        }

    @Test
    fun onSensitivityChanged_updatesSensitivity() =
        runTest {
            viewModel.onSensitivityChanged(GestureSensitivity.HIGH)
            assertEquals(GestureSensitivity.HIGH, viewModel.uiState.value.userSettings.sensitivity)
        }

    @Test
    fun onCategoryToggled_disablesAndEnablesCategory() =
        runTest {
            viewModel.onCategoryToggled(SearchCategory.APPS, false)
            assertFalse(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.APPS),
            )

            viewModel.onCategoryToggled(SearchCategory.APPS, true)
            assertTrue(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.APPS),
            )
        }

    @Test
    fun onThemeModeSelected_updatesThemeMode() =
        runTest {
            viewModel.onThemeModeSelected(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, viewModel.uiState.value.userSettings.themeMode)
        }

    @Test
    fun onDynamicColorToggled_updatesDynamicColor() =
        runTest {
            viewModel.onDynamicColorToggled(false)
            assertFalse(viewModel.uiState.value.userSettings.dynamicColor)

            viewModel.onDynamicColorToggled(true)
            assertTrue(viewModel.uiState.value.userSettings.dynamicColor)
        }

    @Test
    fun onCompleteOnboarding_updatesFlag() =
        runTest {
            assertFalse(viewModel.uiState.value.userSettings.hasCompletedOnboarding)
            viewModel.onCompleteOnboarding()
            assertTrue(viewModel.uiState.value.userSettings.hasCompletedOnboarding)
        }
}
