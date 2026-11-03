package dev.chopchop.search.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSettingsRepositoryTest {
    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    private fun createRepository(): DataStoreSettingsRepository {
        val testFile = File(tempFolder.root, "test_settings.preferences_pb")
        val dataStore =
            PreferenceDataStoreFactory.create(
                scope = testScope,
                produceFile = { testFile },
            )
        return DataStoreSettingsRepository(dataStore)
    }

    @Test
    fun defaultSettings_returnsDefaultValues() =
        runTest(testDispatcher) {
            val repository = createRepository()
            val settings = repository.userSettings.first()

            assertEquals(GestureType.DOUBLE_CHOP, settings.selectedGesture)
            assertEquals(GestureSensitivity.MEDIUM, settings.sensitivity)
            assertEquals(
                setOf(
                    SearchCategory.APPS,
                    SearchCategory.SETTINGS,
                    SearchCategory.CONTACTS,
                    SearchCategory.FILES,
                ),
                settings.enabledCategories,
            )
            assertEquals(ThemeMode.SYSTEM, settings.themeMode)
            assertTrue(settings.dynamicColor)
        }

    @Test
    fun updateGesture_persistsAndEmitsNewGesture() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.updateGesture(GestureType.DOUBLE_WRIST_TWIST)
            val settings = repository.userSettings.first()

            assertEquals(GestureType.DOUBLE_WRIST_TWIST, settings.selectedGesture)
        }

    @Test
    fun updateSensitivity_persistsAndEmitsNewSensitivity() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.updateSensitivity(GestureSensitivity.LOW)
            val settings = repository.userSettings.first()

            assertEquals(GestureSensitivity.LOW, settings.sensitivity)
        }

    @Test
    fun toggleCategory_removesAndRestoresCategory() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.toggleCategory(SearchCategory.CONTACTS, false)
            val settingsWithoutContacts = repository.userSettings.first()

            assertFalse(settingsWithoutContacts.enabledCategories.contains(SearchCategory.CONTACTS))
            assertTrue(settingsWithoutContacts.enabledCategories.contains(SearchCategory.APPS))
            assertTrue(settingsWithoutContacts.enabledCategories.contains(SearchCategory.SETTINGS))
            assertTrue(settingsWithoutContacts.enabledCategories.contains(SearchCategory.FILES))

            repository.toggleCategory(SearchCategory.CONTACTS, true)
            val settingsWithContacts = repository.userSettings.first()

            assertTrue(settingsWithContacts.enabledCategories.contains(SearchCategory.CONTACTS))
        }

    @Test
    fun updateThemeMode_persistsAndEmitsNewThemeMode() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.updateThemeMode(ThemeMode.LIGHT)
            val settings = repository.userSettings.first()

            assertEquals(ThemeMode.LIGHT, settings.themeMode)
        }

    @Test
    fun updateDynamicColor_persistsAndEmitsNewValue() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.updateDynamicColor(false)
            val settings = repository.userSettings.first()

            assertFalse(settings.dynamicColor)
        }

    @Test
    fun recordAppLaunch_persistsLaunchCountAndTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordAppLaunch("com.example.app1", timestamp = 123456789L)
            val settings = repository.userSettings.first()

            val stats = settings.appUsage["com.example.app1"]
            assertNotNull(stats)
            assertEquals(1, stats?.launchCount)
            assertEquals(123456789L, stats?.lastLaunchedAtMillis)
        }

    @Test
    fun recordAppLaunch_multipleLaunches_incrementsCountAndUpdatesTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordAppLaunch("com.example.app1", timestamp = 1000L)
            repository.recordAppLaunch("com.example.app2", timestamp = 2000L)
            repository.recordAppLaunch("com.example.app1", timestamp = 3000L)

            val settings = repository.userSettings.first()
            assertEquals(2, settings.appUsage["com.example.app1"]?.launchCount)
            assertEquals(3000L, settings.appUsage["com.example.app1"]?.lastLaunchedAtMillis)
            assertEquals(1, settings.appUsage["com.example.app2"]?.launchCount)
            assertEquals(2000L, settings.appUsage["com.example.app2"]?.lastLaunchedAtMillis)
        }

    @Test
    fun recordAppLaunch_capsTo100MostRecentlyLaunchedEntries() =
        runTest(testDispatcher) {
            val repository = createRepository()

            for (i in 1..105) {
                repository.recordAppLaunch("com.example.app$i", timestamp = i.toLong() * 1000L)
            }

            val settings = repository.userSettings.first()
            assertEquals(100, settings.appUsage.size)
            // Oldest entries 1..5 must be dropped
            for (i in 1..5) {
                assertNull(settings.appUsage["com.example.app$i"])
            }
            // Entries 6..105 must be present
            for (i in 6..105) {
                assertNotNull(settings.appUsage["com.example.app$i"])
            }
        }
}
