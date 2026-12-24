package dev.chopchop.search.search

import android.app.Application
import android.content.Intent
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingItemIntentTest {
    @Test
    fun createIntent_withExplicitComponent_setsComponentActionAndSafeFlags() {
        val item =
            SettingItem(
                id = "com.android.settings/PrivateDnsSettings",
                title = "Private DNS",
                intentAction = "android.settings.PRIVATE_DNS",
                packageName = "com.android.settings",
                className = "com.android.settings.Settings\$PrivateDnsSettingsActivity",
            )

        val intent = item.createIntent()

        assertEquals("android.settings.PRIVATE_DNS", intent.action)
        assertNotNull(intent.component)
        assertEquals("com.android.settings", intent.component?.packageName)
        assertEquals("com.android.settings.Settings\$PrivateDnsSettingsActivity", intent.component?.className)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertFalse(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    @Test
    fun createIntent_withActionOnly_setsActionWithoutComponentAndSafeFlags() {
        val item =
            SettingItem(
                id = "settings.wifi",
                title = "Wi-Fi",
                intentAction = Settings.ACTION_WIFI_SETTINGS,
            )

        val intent = item.createIntent()

        assertEquals(Settings.ACTION_WIFI_SETTINGS, intent.action)
        assertNull(intent.component)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertFalse(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }

    @Test
    fun createIntent_withBlankActionAndComponent_fallsBackToMainSettings() {
        val item =
            SettingItem(
                id = "settings.fallback",
                title = "Settings",
                intentAction = "   ",
                packageName = null,
                className = null,
            )

        val intent = item.createIntent()

        assertEquals(Settings.ACTION_SETTINGS, intent.action)
        assertNull(intent.component)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertFalse(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0)
    }
}
