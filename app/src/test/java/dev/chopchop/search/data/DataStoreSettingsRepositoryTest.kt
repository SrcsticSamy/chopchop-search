package dev.chopchop.search.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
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
import java.io.IOException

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
            val usage = repository.appUsage.first()

            val stats = usage["com.example.app1"]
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

            val usage = repository.appUsage.first()
            assertEquals(2, usage["com.example.app1"]?.launchCount)
            assertEquals(3000L, usage["com.example.app1"]?.lastLaunchedAtMillis)
            assertEquals(1, usage["com.example.app2"]?.launchCount)
            assertEquals(2000L, usage["com.example.app2"]?.lastLaunchedAtMillis)
        }

    @Test
    fun recordAppLaunch_capsTo100MostRecentlyLaunchedEntries() =
        runTest(testDispatcher) {
            val repository = createRepository()

            for (i in 1..105) {
                repository.recordAppLaunch("com.example.app$i", timestamp = i.toLong() * 1000L)
            }

            val usage = repository.appUsage.first()
            assertEquals(100, usage.size)
            // Oldest entries 1..5 must be dropped
            for (i in 1..5) {
                assertNull(usage["com.example.app$i"])
            }
            // Entries 6..105 must be present
            for (i in 6..105) {
                assertNotNull(usage["com.example.app$i"])
            }
        }

    @Test
    fun recordAppLaunch_doesNotTriggerNewUserSettingsEmission() =
        runTest(testDispatcher) {
            val repository = createRepository()
            val emissions = mutableListOf<UserSettings>()
            val job =
                backgroundScope.launch {
                    repository.userSettings.collect { emissions.add(it) }
                }

            assertEquals(1, emissions.size)

            repository.recordAppLaunch("com.example.app1", timestamp = 123456789L)

            val usage = repository.appUsage.first()
            assertNotNull(usage["com.example.app1"])
            assertEquals(1, emissions.size)

            job.cancel()
        }

    @Test
    fun gestureSensitivity_plainLabelsMatchRequirements() {
        assertEquals("Firm", GestureSensitivity.LOW.label)
        assertEquals("Standard", GestureSensitivity.MEDIUM.label)
        assertEquals("Gentle", GestureSensitivity.HIGH.label)
    }

    @Test
    fun setAppHidden_addsAndRemovesAppFromUserSettings() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.setAppHidden("com.example.app1", true)
            var settings = repository.userSettings.first()
            assertEquals(setOf("com.example.app1"), settings.hiddenApps)

            repository.setAppHidden("com.example.app2", true)
            settings = repository.userSettings.first()
            assertEquals(setOf("com.example.app1", "com.example.app2"), settings.hiddenApps)

            repository.setAppHidden("com.example.app1", false)
            settings = repository.userSettings.first()
            assertEquals(setOf("com.example.app2"), settings.hiddenApps)
        }

    @Test
    fun updateHiddenApps_replacesEntireSetInUserSettings() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.updateHiddenApps(setOf("com.example.alpha", "com.example.beta"))
            var settings = repository.userSettings.first()
            assertEquals(setOf("com.example.alpha", "com.example.beta"), settings.hiddenApps)

            repository.updateHiddenApps(emptySet())
            settings = repository.userSettings.first()
            assertTrue(settings.hiddenApps.isEmpty())
        }

    @Test
    fun clearUsageHistory_emptiesAppSettingAndContactUsage() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordAppLaunch("com.example.app", timestamp = 1000L)
            repository.recordSettingLaunch("setting_1", timestamp = 2000L)
            repository.recordContactUse(42L, timestamp = 3000L)

            assertTrue(repository.appUsage.first().isNotEmpty())
            assertTrue(repository.settingUsage.first().isNotEmpty())
            assertTrue(repository.contactUsage.first().isNotEmpty())

            repository.clearUsageHistory()

            assertTrue(repository.appUsage.first().isEmpty())
            assertTrue(repository.settingUsage.first().isEmpty())
            assertTrue(repository.contactUsage.first().isEmpty())
        }

    @Test
    fun updateOnboardingCompleted_persistsTrueAndFalse() =
        runTest(testDispatcher) {
            val repository = createRepository()
            assertFalse(repository.userSettings.first().hasCompletedOnboarding)

            repository.updateOnboardingCompleted(true)
            assertTrue(repository.userSettings.first().hasCompletedOnboarding)

            repository.updateOnboardingCompleted(false)
            assertFalse(repository.userSettings.first().hasCompletedOnboarding)
        }

    @Test
    fun corruptPreferencesValues_fallBackToDefaultsGracefully() =
        runTest(testDispatcher) {
            val testFile = File(tempFolder.root, "corrupt_values.preferences_pb")
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = testScope,
                    produceFile = { testFile },
                )
            dataStore.edit { prefs ->
                prefs[SettingsRepository.Keys.GESTURE_TYPE] = "UNKNOWN_GESTURE"
                prefs[SettingsRepository.Keys.GESTURE_SENSITIVITY] = "EXTREME"
                prefs[SettingsRepository.Keys.THEME_MODE] = "NEON"
                prefs[SettingsRepository.Keys.ENABLED_CATEGORIES] = setOf("BOGUS_CAT", SearchCategory.APPS.name)
                prefs[SettingsRepository.Keys.APP_USAGE] =
                    setOf("malformed", "pkg:badcount:123", "pkg:2:badts", "com.ok.app:3:9000")
                prefs[SettingsRepository.Keys.CONTACT_USAGE] = setOf("not_a_long:1:100", "42:2:200")
            }

            val repository = DataStoreSettingsRepository(dataStore)
            val settings = repository.userSettings.first()
            assertEquals(GestureType.DOUBLE_CHOP, settings.selectedGesture)
            assertEquals(GestureSensitivity.MEDIUM, settings.sensitivity)
            assertEquals(ThemeMode.SYSTEM, settings.themeMode)
            assertEquals(setOf(SearchCategory.APPS), settings.enabledCategories)

            val appUsage = repository.appUsage.first()
            assertEquals(1, appUsage.size)
            assertEquals(UsageStats(launchCount = 3, lastLaunchedAtMillis = 9000L), appUsage["com.ok.app"])

            val contactUsage = repository.contactUsage.first()
            assertEquals(1, contactUsage.size)
            assertEquals(UsageStats(launchCount = 2, lastLaunchedAtMillis = 200L), contactUsage[42L])
        }

    @Test
    fun dataStoreIoException_recoversToDefaultUserSettings() =
        runTest(testDispatcher) {
            val failingDataStore =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> =
                        flow {
                            throw IOException("Simulated disk corruption")
                        }

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = emptyPreferences()
                }
            val repository = DataStoreSettingsRepository(failingDataStore)
            assertEquals(UserSettings(), repository.userSettings.first())
        }
}
