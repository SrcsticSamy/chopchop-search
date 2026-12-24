package dev.chopchop.search.search

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeviceSystemSettingsRepositoryRobolectricTest {
    private lateinit var app: Application
    private val settingsPkg = "com.android.settings"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        File(app.cacheDir, "discovered_settings_v1.cache").delete()
        registerSettingsPackage(versionCode = 100L, includeValidSubSetting = true)
    }

    private fun registerSettingsPackage(
        versionCode: Long,
        includeValidSubSetting: Boolean,
    ) {
        val shadowPm = Shadows.shadowOf(app.packageManager)

        val appInfo =
            ApplicationInfo().apply {
                packageName = settingsPkg
                nonLocalizedLabel = "Settings"
                enabled = true
            }

        val validActivity =
            ActivityInfo().apply {
                packageName = settingsPkg
                name = "$settingsPkg.PrivateDnsActivity"
                exported = true
                enabled = true
                permission = null
                nonLocalizedLabel = "Private DNS"
                applicationInfo = appInfo
            }
        val unexportedActivity =
            ActivityInfo().apply {
                packageName = settingsPkg
                name = "$settingsPkg.InternalActivity"
                exported = false
                enabled = true
                permission = null
                nonLocalizedLabel = "Internal Secret"
                applicationInfo = appInfo
            }
        val disabledActivity =
            ActivityInfo().apply {
                packageName = settingsPkg
                name = "$settingsPkg.DisabledActivity"
                exported = true
                enabled = false
                permission = null
                nonLocalizedLabel = "Disabled Screen"
                applicationInfo = appInfo
            }
        val permissionGatedActivity =
            ActivityInfo().apply {
                packageName = settingsPkg
                name = "$settingsPkg.ProtectedActivity"
                exported = true
                enabled = true
                permission = "android.permission.PRIVATE_SETTINGS"
                nonLocalizedLabel = "Protected Screen"
                applicationInfo = appInfo
            }
        val appLabelDuplicateActivity =
            ActivityInfo().apply {
                packageName = settingsPkg
                name = "$settingsPkg.MainSettingsActivity"
                exported = true
                enabled = true
                permission = null
                nonLocalizedLabel = "Settings"
                applicationInfo = appInfo
            }

        val activities =
            if (includeValidSubSetting) {
                arrayOf(
                    validActivity,
                    unexportedActivity,
                    disabledActivity,
                    permissionGatedActivity,
                    appLabelDuplicateActivity,
                )
            } else {
                arrayOf(unexportedActivity, disabledActivity)
            }

        val packageInfo =
            PackageInfo().apply {
                packageName = settingsPkg
                longVersionCode = versionCode
                applicationInfo = appInfo
                this.activities = activities
            }
        shadowPm.installPackage(packageInfo)

        val resolveInfo =
            ResolveInfo().apply {
                activityInfo = validActivity
            }
        shadowPm.addResolveInfoForIntent(Intent(Settings.ACTION_SETTINGS), resolveInfo)
    }

    @Test
    fun discoverSubSettingsActivities_filtersUnexportedDisabledPermissionGatedAndDuplicateLabels() {
        val discovered =
            DeviceSystemSettingsRepository.discoverSubSettingsActivities(
                packageManager = app.packageManager,
                settingsPackage = settingsPkg,
            )

        assertEquals(1, discovered.size)
        val item = discovered.first()
        assertEquals("Private DNS", item.title)
        assertEquals(settingsPkg, item.packageName)
        assertEquals("$settingsPkg.PrivateDnsActivity", item.className)
        assertFalse(discovered.any { it.title == "Internal Secret" })
        assertFalse(discovered.any { it.title == "Disabled Screen" })
        assertFalse(discovered.any { it.title == "Protected Screen" })
    }

    @Test
    fun binaryCache_persistsAndInvalidatesOnVersionChange_andRecoversFromCorruptFile() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val cacheFile = File(app.cacheDir, "discovered_settings_v1.cache")

            // 1. First refresh discovers Private DNS and writes binary cache
            val repo1 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { it.title == "Private DNS" },
                )
            repo1.refreshSettings()
            assertTrue(cacheFile.exists())
            assertEquals(listOf("Private DNS"), repo1.settings.value.map { it.title })

            // 2. Remove valid activity from PackageManager while keeping same versionCode -> cache hit returns Private DNS
            registerSettingsPackage(versionCode = 100L, includeValidSubSetting = false)
            val repo2 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { it.title == "Private DNS" },
                )
            repo2.refreshSettings()
            assertEquals(listOf("Private DNS"), repo2.settings.value.map { it.title })

            // 3. Bump versionCode -> cache key invalidates and re-discovers (now empty)
            registerSettingsPackage(versionCode = 200L, includeValidSubSetting = false)
            val repo3 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { it.title == "Private DNS" },
                )
            repo3.refreshSettings()
            assertTrue(repo3.settings.value.isEmpty())

            // 4. Corrupt cache file + restore valid activity -> recovers gracefully and rewrites cache
            cacheFile.writeBytes(byteArrayOf(0x7F, 0x00, 0x11, 0x22, 0x33))
            registerSettingsPackage(versionCode = 200L, includeValidSubSetting = true)
            val repo4 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { it.title == "Private DNS" },
                )
            repo4.refreshSettings()
            assertEquals(listOf("Private DNS"), repo4.settings.value.map { it.title })
        }

    @Test
    fun localeChange_invalidatesBinaryCache() =
        runTest {
            val originalLocale = Locale.getDefault()
            try {
                Locale.setDefault(Locale.US)
                val dispatcher = UnconfinedTestDispatcher(testScheduler)

                val repo1 =
                    DeviceSystemSettingsRepository(
                        context = app,
                        coroutineScope = this,
                        dispatcher = dispatcher,
                        intentValidator = { it.title == "Private DNS" },
                    )
                repo1.refreshSettings()
                assertEquals(1, repo1.settings.value.size)

                // Switch locale and remove sub-setting: cache key mismatch forces re-discovery
                Locale.setDefault(Locale.FRANCE)
                registerSettingsPackage(versionCode = 100L, includeValidSubSetting = false)
                val repo2 =
                    DeviceSystemSettingsRepository(
                        context = app,
                        coroutineScope = this,
                        dispatcher = dispatcher,
                        intentValidator = { it.title == "Private DNS" },
                    )
                repo2.refreshSettings()
                assertTrue(repo2.settings.value.isEmpty())
            } finally {
                Locale.setDefault(originalLocale)
            }
        }
}
