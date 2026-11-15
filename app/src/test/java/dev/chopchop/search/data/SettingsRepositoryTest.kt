package dev.chopchop.search.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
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
    fun recordSettingLaunch_persistsLaunchCountAndTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordSettingLaunch("wifi_settings", timestamp = 123456789L)
            val settingUsage = repository.settingUsage.first()

            val stats = settingUsage["wifi_settings"]
            assertNotNull(stats)
            assertEquals(1, stats?.launchCount)
            assertEquals(123456789L, stats?.lastLaunchedAtMillis)
        }

    @Test
    fun recordSettingLaunch_multipleLaunches_incrementsCountAndUpdatesTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordSettingLaunch("wifi_settings", timestamp = 1000L)
            repository.recordSettingLaunch("bluetooth_settings", timestamp = 2000L)
            repository.recordSettingLaunch("wifi_settings", timestamp = 3000L)

            val settingUsage = repository.settingUsage.first()
            assertEquals(2, settingUsage["wifi_settings"]?.launchCount)
            assertEquals(3000L, settingUsage["wifi_settings"]?.lastLaunchedAtMillis)
            assertEquals(1, settingUsage["bluetooth_settings"]?.launchCount)
            assertEquals(2000L, settingUsage["bluetooth_settings"]?.lastLaunchedAtMillis)
        }

    @Test
    fun recordSettingLaunch_handlesIdsWithColonsCleanly() =
        runTest(testDispatcher) {
            val repository = createRepository()
            val colonId = "android.settings:WIRELESS_SETTINGS:DETAIL"

            repository.recordSettingLaunch(colonId, timestamp = 5000L)
            repository.recordSettingLaunch(colonId, timestamp = 9000L)

            val settingUsage = repository.settingUsage.first()
            val stats = settingUsage[colonId]
            assertNotNull(stats)
            assertEquals(2, stats?.launchCount)
            assertEquals(9000L, stats?.lastLaunchedAtMillis)
        }

    @Test
    fun recordContactUse_persistsLaunchCountAndTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordContactUse(contactId = 42L, timestamp = 123456789L)
            val contactUsage = repository.contactUsage.first()

            val stats = contactUsage[42L]
            assertNotNull(stats)
            assertEquals(1, stats?.launchCount)
            assertEquals(123456789L, stats?.lastLaunchedAtMillis)
        }

    @Test
    fun recordContactUse_multipleLaunches_incrementsCountAndUpdatesTimestamp() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordContactUse(contactId = 42L, timestamp = 1000L)
            repository.recordContactUse(contactId = 99L, timestamp = 2000L)
            repository.recordContactUse(contactId = 42L, timestamp = 3000L)

            val contactUsage = repository.contactUsage.first()
            assertEquals(2, contactUsage[42L]?.launchCount)
            assertEquals(3000L, contactUsage[42L]?.lastLaunchedAtMillis)
            assertEquals(1, contactUsage[99L]?.launchCount)
            assertEquals(2000L, contactUsage[99L]?.lastLaunchedAtMillis)
        }

    @Test
    fun recordSettingLaunch_capsEntriesAt100MostRecent() =
        runTest(testDispatcher) {
            val repository = createRepository()

            for (i in 1..105) {
                repository.recordSettingLaunch("setting_$i", timestamp = i * 1000L)
            }

            val settingUsage = repository.settingUsage.first()
            assertEquals(100, settingUsage.size)

            for (i in 1..5) {
                assertNull(settingUsage["setting_$i"])
            }
            for (i in 6..105) {
                assertNotNull(settingUsage["setting_$i"])
            }
        }

    @Test
    fun recordContactUse_capsEntriesAt100MostRecent() =
        runTest(testDispatcher) {
            val repository = createRepository()

            for (i in 1..105) {
                repository.recordContactUse(contactId = i.toLong(), timestamp = i * 1000L)
            }

            val contactUsage = repository.contactUsage.first()
            assertEquals(100, contactUsage.size)

            for (i in 1..5) {
                assertNull(contactUsage[i.toLong()])
            }
            for (i in 6..105) {
                assertNotNull(contactUsage[i.toLong()])
            }
        }

    @Test
    fun clearUsageHistory_clearsSettingsAndContactsUsage() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.recordSettingLaunch("wifi_settings", timestamp = 1000L)
            repository.recordContactUse(contactId = 42L, timestamp = 2000L)

            assertEquals(1, repository.settingUsage.first().size)
            assertEquals(1, repository.contactUsage.first().size)

            repository.clearUsageHistory()

            assertTrue(repository.settingUsage.first().isEmpty())
            assertTrue(repository.contactUsage.first().isEmpty())
        }

    @Test
    fun setAppHidden_persistsInRepository() =
        runTest(testDispatcher) {
            val repository = createRepository()

            repository.setAppHidden("com.hidden.test", true)
            assertEquals(setOf("com.hidden.test"), repository.userSettings.first().hiddenApps)

            repository.setAppHidden("com.hidden.test", false)
            assertTrue(
                repository.userSettings
                    .first()
                    .hiddenApps
                    .isEmpty(),
            )
        }
}
