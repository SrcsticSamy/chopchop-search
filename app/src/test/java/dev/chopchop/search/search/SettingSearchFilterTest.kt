package dev.chopchop.search.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingSearchFilterTest {
    private val sampleSettings = SystemSettingsCatalog.entries

    @Test
    fun filter_matchesByTitle() {
        val results = SettingSearchFilter.filter(sampleSettings, "Wi-Fi")
        assertTrue(results.isNotEmpty())
        assertEquals("Wi-Fi", results[0].title)

        val bluetooth = SettingSearchFilter.filter(sampleSettings, "Bluetooth")
        assertTrue(bluetooth.isNotEmpty())
        assertEquals("Bluetooth", bluetooth[0].title)

        val settings = SettingSearchFilter.filter(sampleSettings, "Settings")
        assertTrue(settings.isNotEmpty())
        assertEquals("Settings", settings[0].title)
    }

    @Test
    fun filter_matchesBySynonymsAndKeywords() {
        // "hotspot" synonym
        val hotspot = SettingSearchFilter.filter(sampleSettings, "hotspot")
        assertTrue(hotspot.isNotEmpty())
        assertTrue(hotspot.any { it.title.contains("Hotspot", ignoreCase = true) })

        // "tethering" synonym
        val tethering = SettingSearchFilter.filter(sampleSettings, "tethering")
        assertTrue(tethering.isNotEmpty())
        assertTrue(tethering.any { it.title.contains("Hotspot", ignoreCase = true) })

        // "dns" synonym
        val dns = SettingSearchFilter.filter(sampleSettings, "dns")
        assertTrue(dns.isNotEmpty())
        assertTrue(dns.any { it.title == "VPN" || it.title == "Network & Internet" })

        // "glyph" synonym
        val glyph = SettingSearchFilter.filter(sampleSettings, "glyph")
        assertTrue(glyph.isNotEmpty())
        assertTrue(glyph.any { it.title.contains("Wallpaper", ignoreCase = true) })

        // "refresh rate" synonym
        val refresh = SettingSearchFilter.filter(sampleSettings, "refresh rate")
        assertTrue(refresh.isNotEmpty())
        assertEquals("Display", refresh[0].title)
    }

    @Test
    fun filter_toleratesTypos() {
        val typoResult = SettingSearchFilter.filter(sampleSettings, "blutooth")
        assertTrue(typoResult.isNotEmpty())
        assertEquals("Bluetooth", typoResult[0].title)
    }

    @Test
    fun filter_handlesEmptyOrWhitespaceQuery() {
        assertTrue(SettingSearchFilter.filter(sampleSettings, "").isEmpty())
        assertTrue(SettingSearchFilter.filter(sampleSettings, "   ").isEmpty())
    }

    @Test
    fun filter_capsAtMaxResults() {
        val results = SettingSearchFilter.filter(sampleSettings, "settings", maxResults = 3)
        assertTrue(results.size <= 3)
    }
}
