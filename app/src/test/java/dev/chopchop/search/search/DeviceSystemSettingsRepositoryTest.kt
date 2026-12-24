package dev.chopchop.search.search

import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSystemSettingsRepositoryTest {
    @Test
    fun mergeAndValidateSettings_omitsUnresolvableIntents() {
        val staticCatalog =
            listOf(
                SettingItem(
                    id = "settings.wifi",
                    title = "Wi-Fi",
                    intentAction = Settings.ACTION_WIFI_SETTINGS,
                    keywords = listOf("wifi"),
                ),
                SettingItem(
                    id = "settings.nfc",
                    title = "NFC",
                    intentAction = Settings.ACTION_NFC_SETTINGS,
                    keywords = listOf("nfc"),
                ),
                SettingItem(
                    id = "settings.bluetooth",
                    title = "Bluetooth",
                    intentAction = Settings.ACTION_BLUETOOTH_SETTINGS,
                    keywords = listOf("bluetooth"),
                ),
            )

        // Simulate host device that resolves Wi-Fi and Bluetooth, but NOT NFC (e.g. no NFC hardware)
        val resolvableActions = setOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS)
        val validator: (SettingItem) -> Boolean = { item ->
            item.intentAction in resolvableActions
        }

        val result =
            DeviceSystemSettingsRepository.mergeAndValidateSettings(
                staticCatalog = staticCatalog,
                discoveredItems = emptyList(),
                intentValidator = validator,
            )

        assertEquals(2, result.size)
        assertTrue(result.any { it.title == "Wi-Fi" })
        assertTrue(result.any { it.title == "Bluetooth" })
        assertFalse("Unresolvable NFC setting must be omitted", result.any { it.title == "NFC" })
    }

    @Test
    fun mergeAndValidateSettings_integratesDiscoveredSubSettingsAndDeduplicates() {
        val staticCatalog =
            listOf(
                SettingItem(
                    id = "settings.wifi",
                    title = "Wi-Fi",
                    intentAction = Settings.ACTION_WIFI_SETTINGS,
                    keywords = listOf("wifi"),
                ),
            )

        val discoveredItems =
            listOf(
                // Sub-setting with unique screen
                SettingItem(
                    id = "com.android.settings/com.android.settings.DisplaySettings",
                    title = "Display",
                    packageName = "com.android.settings",
                    className = "com.android.settings.DisplaySettings",
                    keywords = listOf("display"),
                ),
                // Duplicate of existing static item (same title)
                SettingItem(
                    id = "com.android.settings/com.android.settings.wifi.WifiSettings",
                    title = "Wi-Fi",
                    packageName = "com.android.settings",
                    className = "com.android.settings.wifi.WifiSettings",
                    keywords = listOf("wifi"),
                ),
                // Another unique standalone sub-setting
                SettingItem(
                    id = "com.android.settings/com.android.settings.ZenModeSettingsActivity",
                    title = "Do Not Disturb",
                    packageName = "com.android.settings",
                    className = "com.android.settings.ZenModeSettingsActivity",
                    keywords = listOf("dnd"),
                ),
                // Non-standalone SubSettings container must be filtered out
                SettingItem(
                    id = "com.android.settings/com.android.settings.SubSettings",
                    title = "Advanced Options",
                    packageName = "com.android.settings",
                    className = "com.android.settings.SubSettings",
                    keywords = listOf("advanced"),
                ),
            )

        // All intents are valid in this test
        val validator: (SettingItem) -> Boolean = { true }

        val result =
            DeviceSystemSettingsRepository.mergeAndValidateSettings(
                staticCatalog = staticCatalog,
                discoveredItems = discoveredItems,
                intentValidator = validator,
            )

        assertEquals(3, result.size)
        val titles = result.map { it.title }
        assertTrue(titles.contains("Wi-Fi"))
        assertTrue(titles.contains("Display"))
        assertTrue(titles.contains("Do Not Disturb"))
        assertFalse(titles.contains("Advanced Options"))
        assertEquals(1, titles.count { it == "Wi-Fi" })
    }

    @Test
    fun isStandaloneSettingsClassName_excludesNonStandaloneScreensAndAcceptsValidOnes() {
        assertFalse(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.Settings"))
        assertFalse(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.SubSettings"))
        assertFalse(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.SettingsHomepageActivity"))
        assertFalse(
            DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.inputmethod.KeyboardLayoutPickerActivity"),
        )
        assertFalse(
            DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.bluetooth.RequestPermissionDialogActivity"),
        )
        assertFalse(
            DeviceSystemSettingsRepository.isStandaloneSettingsClassName(
                "com.android.settings.notification.AppNotificationSettingsActivity",
            ),
        )
        assertFalse(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.password.ChooseLockGeneric"))

        assertTrue(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.PrivateDnsActivity"))
        assertTrue(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.ZenModeSettingsActivity"))
        assertTrue(DeviceSystemSettingsRepository.isStandaloneSettingsClassName("com.android.settings.Settings\$WifiSettingsActivity"))
    }

    @Test
    fun generateKeywords_extractsLabelAndCamelCaseTokens() {
        val keywords =
            DeviceSystemSettingsRepository.generateKeywords(
                label = "Network & internet",
                simpleName = "NetworkDashboardActivity",
            )

        assertTrue(keywords.contains("network & internet"))
        assertTrue(keywords.contains("network"))
        assertTrue(keywords.contains("internet"))
        assertTrue(keywords.contains("dashboard"))
    }

    @Test
    fun mergeAndValidateSettings_filtersUnresolvableExplicitItems() {
        val staticCatalog =
            listOf(
                SettingItem(
                    id = "com.android.settings/com.android.settings.ValidActivity",
                    title = "Valid Setting",
                    packageName = "com.android.settings",
                    className = "com.android.settings.ValidActivity",
                ),
                SettingItem(
                    id = "com.android.settings/com.android.settings.InvalidActivity",
                    title = "Broken Setting",
                    packageName = "com.android.settings",
                    className = "com.android.settings.InvalidActivity",
                ),
            )

        val validator: (SettingItem) -> Boolean = { item ->
            item.className == "com.android.settings.ValidActivity"
        }

        val result =
            DeviceSystemSettingsRepository.mergeAndValidateSettings(
                staticCatalog = staticCatalog,
                discoveredItems = emptyList(),
                intentValidator = validator,
            )

        assertEquals(1, result.size)
        assertEquals("Valid Setting", result[0].title)
    }

    @Test
    fun mergeAndValidateSettings_discoveredItemsBypassIntentValidator() {
        val discoveredItems =
            listOf(
                SettingItem(
                    id = "com.android.settings/com.android.settings.DiscoveredActivity",
                    title = "Discovered Setting",
                    packageName = "com.android.settings",
                    className = "com.android.settings.DiscoveredActivity",
                ),
            )

        // Validator rejects everything; discovered items should still be included
        val validator: (SettingItem) -> Boolean = { false }

        val result =
            DeviceSystemSettingsRepository.mergeAndValidateSettings(
                staticCatalog = emptyList(),
                discoveredItems = discoveredItems,
                intentValidator = validator,
            )

        assertEquals(1, result.size)
        assertEquals("Discovered Setting", result[0].title)
    }
}
