package dev.chopchop.search.search

import android.provider.Settings
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemSettingsCatalogTest {
    @Test
    fun catalog_containsRequiredStandardAospSettings() {
        val entries = SystemSettingsCatalog.entries
        assertTrue(entries.isNotEmpty())

        val titles = entries.map { it.title }
        assertTrue("Wi-Fi must be in catalog", titles.any { it.contains("Wi-Fi", ignoreCase = true) })
        assertTrue("Settings must be in catalog", titles.any { it.equals("Settings", ignoreCase = true) })
        assertTrue("Bluetooth must be in catalog", titles.any { it.contains("Bluetooth", ignoreCase = true) })
        assertTrue("Hotspot must be in catalog", titles.any { it.contains("Hotspot", ignoreCase = true) })
        assertTrue("Display must be in catalog", titles.any { it.contains("Display", ignoreCase = true) })
        assertTrue("Dark Theme must be in catalog", titles.any { it.contains("Dark", ignoreCase = true) })
        assertTrue("Sound must be in catalog", titles.any { it.contains("Sound", ignoreCase = true) })
        assertTrue("Battery must be in catalog", titles.any { it.contains("Battery", ignoreCase = true) })
        assertTrue("Battery Saver must be in catalog", titles.any { it.contains("Battery Saver", ignoreCase = true) })
        assertTrue("Storage must be in catalog", titles.any { it.contains("Storage", ignoreCase = true) })
        assertTrue("NFC must be in catalog", titles.any { it.contains("NFC", ignoreCase = true) })
        assertTrue("VPN must be in catalog", titles.any { it.contains("VPN", ignoreCase = true) })
        assertTrue("Developer Options must be in catalog", titles.any { it.contains("Developer", ignoreCase = true) })
        assertTrue("Accessibility must be in catalog", titles.any { it.contains("Accessibility", ignoreCase = true) })
        assertTrue("Languages must be in catalog", titles.any { it == "Languages" })
        assertTrue("On-screen Keyboard must be in catalog", titles.any { it == "On-screen Keyboard" })
        assertTrue("Physical Keyboard must be in catalog", titles.any { it == "Physical Keyboard" })
        assertTrue("Default Apps must be in catalog", titles.any { it == "Default Apps" })
        assertTrue("Data Usage must be in catalog", titles.any { it == "Data Usage" })
    }

    @Test
    fun catalog_allEntriesHaveValidIdsTitlesAndKeywords() {
        for (entry in SystemSettingsCatalog.entries) {
            assertTrue("ID must not be blank for ${entry.title}", entry.id.isNotBlank())
            assertTrue("Title must not be blank for ${entry.id}", entry.title.isNotBlank())
            assertTrue("Keywords must not be empty for ${entry.title}", entry.keywords.isNotEmpty())
            assertTrue(
                "Must specify action or component for ${entry.title}",
                !entry.intentAction.isNullOrBlank() || (!entry.packageName.isNullOrBlank() && !entry.className.isNullOrBlank()),
            )
        }
    }

    @Test
    fun catalog_containsRequiredSynonymsAndKeywords() {
        val allKeywords =
            SystemSettingsCatalog.entries
                .flatMap { it.keywords }
                .map { it.lowercase() }
                .toSet()

        assertTrue("Synonym 'hotspot' must exist", allKeywords.contains("hotspot"))
        assertTrue("Synonym 'tethering' must exist", allKeywords.contains("tethering"))
        assertTrue("Synonym 'dns' must exist", allKeywords.contains("dns"))
        assertTrue("Synonym 'glyph' must exist", allKeywords.contains("glyph"))
        assertTrue("Synonym 'refresh rate' must exist", allKeywords.contains("refresh rate"))
    }

    @Test
    fun settingItem_createsValidIntent() {
        val wifiItem =
            SettingItem(
                id = "settings.wifi",
                title = "Wi-Fi",
                intentAction = Settings.ACTION_WIFI_SETTINGS,
            )
        val intent = wifiItem.createIntent()
        assertNotNull(intent)

        val componentItem =
            SettingItem(
                id = "settings.custom",
                title = "Custom",
                packageName = "com.android.settings",
                className = "com.android.settings.SubSettings",
            )
        val compIntent = componentItem.createIntent()
        assertNotNull(compIntent)

        val hybridItem =
            SettingItem(
                id = "settings.hybrid",
                title = "Hybrid",
                intentAction = Settings.ACTION_WIRELESS_SETTINGS,
                packageName = "com.android.settings",
                className = "com.android.settings.SubSettings",
            )
        val hybridIntent = hybridItem.createIntent()
        assertNotNull(hybridIntent)
    }
}
