package dev.chopchop.search.search

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
        File(app.cacheDir, "discovered_settings_v2.cache").delete()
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

        fun makeActivity(
            className: String,
            label: String,
            exported: Boolean = true,
            enabled: Boolean = true,
            permission: String? = null,
        ) = ActivityInfo().apply {
            packageName = settingsPkg
            name = className
            this.exported = exported
            this.enabled = enabled
            this.permission = permission
            nonLocalizedLabel = label
            applicationInfo = appInfo
        }

        val validShortcutActivity = makeActivity("$settingsPkg.PrivateDnsActivity", "Private DNS")
        val validPreferenceActivity = makeActivity("$settingsPkg.AdaptiveSleepActivity", "Screen Attention")
        val unexportedActivity = makeActivity("$settingsPkg.InternalActivity", "Internal Secret", exported = false)
        val disabledActivity = makeActivity("$settingsPkg.DisabledActivity", "Disabled Screen", enabled = false)
        val permissionGatedActivity =
            makeActivity(
                "$settingsPkg.ProtectedActivity",
                "Protected Screen",
                permission = "android.permission.PRIVATE_SETTINGS",
            )
        val appLabelDuplicateActivity = makeActivity("$settingsPkg.MainSettingsActivity", "Settings")
        val pickerActivity = makeActivity("$settingsPkg.KeyboardLayoutPickerActivity", "Keyboard layout")
        val dialogActivity = makeActivity("$settingsPkg.ConfirmSomethingDialogActivity", "Confirm")
        val appNotifActivity = makeActivity("$settingsPkg.AppNotificationSettingsActivity", "App notifications")
        val subSettingsActivity = makeActivity("$settingsPkg.SubSettings", "SubSettings Screen")
        val uriSchemeActivity = makeActivity("$settingsPkg.DeepLinkUriActivity", "Deep Link Uri")
        val noMainFilterActivity = makeActivity("$settingsPkg.NoMainFilterActivity", "Unfiltered Activity")

        val allActivities =
            if (includeValidSubSetting) {
                arrayOf(
                    validShortcutActivity,
                    validPreferenceActivity,
                    unexportedActivity,
                    disabledActivity,
                    permissionGatedActivity,
                    appLabelDuplicateActivity,
                    pickerActivity,
                    dialogActivity,
                    appNotifActivity,
                    subSettingsActivity,
                    uriSchemeActivity,
                    noMainFilterActivity,
                )
            } else {
                arrayOf(unexportedActivity, disabledActivity)
            }

        val packageInfo =
            PackageInfo().apply {
                packageName = settingsPkg
                longVersionCode = versionCode
                applicationInfo = appInfo
                this.activities = allActivities
            }
        shadowPm.installPackage(packageInfo)

        fun mainFilter(
            category: String,
            withScheme: Boolean = false,
        ) = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(category)
            if (withScheme) {
                addDataScheme("content")
            }
        }

        // Clear any prior intent filters / resolveInfos for ACTION_MAIN categories on re-registration
        val categories =
            listOf(
                "com.android.settings.SHORTCUT",
                Intent.CATEGORY_PREFERENCE,
                Intent.CATEGORY_DEFAULT,
            )
        for (cat in categories) {
            shadowPm.removeResolveInfosForIntent(
                Intent(Intent.ACTION_MAIN).apply {
                    `package` = settingsPkg
                    addCategory(cat)
                },
                settingsPkg,
            )
        }

        if (includeValidSubSetting) {
            val shortcutCandidates =
                listOf(
                    validShortcutActivity to mainFilter("com.android.settings.SHORTCUT"),
                    unexportedActivity to mainFilter("com.android.settings.SHORTCUT"),
                    disabledActivity to mainFilter("com.android.settings.SHORTCUT"),
                    permissionGatedActivity to mainFilter("com.android.settings.SHORTCUT"),
                    appLabelDuplicateActivity to mainFilter("com.android.settings.SHORTCUT"),
                    pickerActivity to mainFilter("com.android.settings.SHORTCUT"),
                    dialogActivity to mainFilter("com.android.settings.SHORTCUT"),
                    appNotifActivity to mainFilter("com.android.settings.SHORTCUT"),
                    subSettingsActivity to mainFilter("com.android.settings.SHORTCUT"),
                    uriSchemeActivity to mainFilter("com.android.settings.SHORTCUT", withScheme = true),
                )
            for ((act, filter) in shortcutCandidates) {
                shadowPm.addResolveInfoForIntent(
                    Intent(Intent.ACTION_MAIN).apply {
                        `package` = settingsPkg
                        addCategory("com.android.settings.SHORTCUT")
                    },
                    ResolveInfo().apply {
                        activityInfo = act
                        this.filter = filter
                    },
                )
            }
            shadowPm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).apply {
                    `package` = settingsPkg
                    addCategory(Intent.CATEGORY_PREFERENCE)
                },
                ResolveInfo().apply {
                    activityInfo = validPreferenceActivity
                    this.filter = mainFilter(Intent.CATEGORY_PREFERENCE)
                },
            )
            // Exported activity with only a custom VIEW filter (no ACTION_MAIN)
            shadowPm.addResolveInfoForIntent(
                Intent(Intent.ACTION_VIEW).apply { `package` = settingsPkg },
                ResolveInfo().apply {
                    activityInfo = noMainFilterActivity
                    filter = IntentFilter(Intent.ACTION_VIEW)
                },
            )
        }

        shadowPm.addResolveInfoForIntent(
            Intent(Settings.ACTION_SETTINGS),
            ResolveInfo().apply { activityInfo = validShortcutActivity },
        )
    }

    @Test
    fun discoverSubSettingsActivities_includesValidMainShortcutAndPreferenceAndFiltersNoise() {
        val discovered =
            DeviceSystemSettingsRepository.discoverSubSettingsActivities(
                packageManager = app.packageManager,
                settingsPackage = settingsPkg,
            )

        assertEquals(2, discovered.size)
        val dns = discovered.first { it.title == "Private DNS" }
        val attention = discovered.first { it.title == "Screen Attention" }
        assertEquals(Intent.ACTION_MAIN, dns.intentAction)
        assertEquals(Intent.ACTION_MAIN, attention.intentAction)
        assertEquals("$settingsPkg.PrivateDnsActivity", dns.className)
        assertEquals("$settingsPkg.AdaptiveSleepActivity", attention.className)

        val titles = discovered.map { it.title }
        assertFalse(titles.contains("Internal Secret"))
        assertFalse(titles.contains("Disabled Screen"))
        assertFalse(titles.contains("Protected Screen"))
        assertFalse(titles.contains("Settings"))
        assertFalse(titles.contains("Keyboard layout"))
        assertFalse(titles.contains("Confirm"))
        assertFalse(titles.contains("App notifications"))
        assertFalse(titles.contains("SubSettings Screen"))
        assertFalse(titles.contains("Deep Link Uri"))
        assertFalse(titles.contains("Unfiltered Activity"))
    }

    @Test
    fun discoverSubSettingsActivities_excludesRuntimeDisabledComponent() {
        app.packageManager.setComponentEnabledSetting(
            ComponentName(settingsPkg, "$settingsPkg.PrivateDnsActivity"),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.DONT_KILL_APP,
        )

        val discovered =
            DeviceSystemSettingsRepository.discoverSubSettingsActivities(
                packageManager = app.packageManager,
                settingsPackage = settingsPkg,
            )

        assertEquals(listOf("Screen Attention"), discovered.map { it.title })
    }

    @Test
    fun binaryCacheV2_deletesLegacyV1_roundTripsIntentAction_andInvalidatesOnVersionChange() =
        runTest {
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val legacyCacheFile = File(app.cacheDir, "discovered_settings_v1.cache")
            legacyCacheFile.writeBytes(byteArrayOf(0x01, 0x02))
            val cacheFile = File(app.cacheDir, "discovered_settings_v2.cache")

            // 1. First refresh deletes v1, discovers valid settings, and writes v2 binary cache
            val repo1 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { false },
                )
            repo1.refreshSettings()
            assertFalse(legacyCacheFile.exists())
            assertTrue(cacheFile.exists())
            assertEquals(listOf("Private DNS", "Screen Attention"), repo1.settings.value.map { it.title })
            assertTrue(repo1.settings.value.all { it.intentAction == Intent.ACTION_MAIN })

            // 2. Remove valid activities from PackageManager while keeping same versionCode -> v2 cache hit preserves intentAction
            registerSettingsPackage(versionCode = 100L, includeValidSubSetting = false)
            val repo2 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { false },
                )
            repo2.refreshSettings()
            assertEquals(listOf("Private DNS", "Screen Attention"), repo2.settings.value.map { it.title })
            assertTrue(repo2.settings.value.all { it.intentAction == Intent.ACTION_MAIN })

            // 3. Bump versionCode -> cache key invalidates and re-discovers (now empty)
            registerSettingsPackage(versionCode = 200L, includeValidSubSetting = false)
            val repo3 =
                DeviceSystemSettingsRepository(
                    context = app,
                    coroutineScope = this,
                    dispatcher = dispatcher,
                    intentValidator = { false },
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
                    intentValidator = { false },
                )
            repo4.refreshSettings()
            assertEquals(listOf("Private DNS", "Screen Attention"), repo4.settings.value.map { it.title })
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
                        intentValidator = { false },
                    )
                repo1.refreshSettings()
                assertEquals(2, repo1.settings.value.size)

                // Switch locale and remove sub-settings: cache key mismatch forces re-discovery
                Locale.setDefault(Locale.FRANCE)
                registerSettingsPackage(versionCode = 100L, includeValidSubSetting = false)
                val repo2 =
                    DeviceSystemSettingsRepository(
                        context = app,
                        coroutineScope = this,
                        dispatcher = dispatcher,
                        intentValidator = { false },
                    )
                repo2.refreshSettings()
                assertTrue(repo2.settings.value.isEmpty())
            } finally {
                Locale.setDefault(originalLocale)
            }
        }
}
