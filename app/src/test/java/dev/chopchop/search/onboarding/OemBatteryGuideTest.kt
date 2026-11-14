package dev.chopchop.search.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OemBatteryGuideTest {
    @Test
    fun forManufacturer_resolvesNothingSamsungXiaomiOnePlusGoogleAndGeneric() {
        val nothingGuide = OemBatteryGuideResolver.forManufacturer("Nothing")
        assertEquals(OemBrand.NOTHING, nothingGuide.brand)
        assertTrue(nothingGuide.steps.any { it.contains("Unrestricted") })
        assertEquals("https://dontkillmyapp.com/nothing", nothingGuide.dontKillMyAppUrl)

        val samsungGuide = OemBatteryGuideResolver.forManufacturer("  SAMSUNG  ")
        assertEquals(OemBrand.SAMSUNG, samsungGuide.brand)
        assertTrue(samsungGuide.steps.any { it.contains("Never auto sleeping apps") })
        assertEquals("https://dontkillmyapp.com/samsung", samsungGuide.dontKillMyAppUrl)

        listOf("Xiaomi", "Redmi", "poco").forEach { oem ->
            val xiaomiGuide = OemBatteryGuideResolver.forManufacturer(oem)
            assertEquals(OemBrand.XIAOMI, xiaomiGuide.brand)
            assertTrue(xiaomiGuide.steps.any { it.contains("Autostart") })
            assertEquals("https://dontkillmyapp.com/xiaomi", xiaomiGuide.dontKillMyAppUrl)
        }

        listOf("OnePlus", "oppo", "Realme").forEach { oem ->
            val onePlusGuide = OemBatteryGuideResolver.forManufacturer(oem)
            assertEquals(OemBrand.ONEPLUS_OPPO, onePlusGuide.brand)
            assertTrue(onePlusGuide.steps.any { it.contains("Allow background activity") })
            assertEquals("https://dontkillmyapp.com/oneplus", onePlusGuide.dontKillMyAppUrl)
        }

        val googleGuide = OemBatteryGuideResolver.forManufacturer("Google")
        assertEquals(OemBrand.GOOGLE, googleGuide.brand)
        assertTrue(googleGuide.steps.any { it.contains("App battery usage") })
        assertEquals("https://dontkillmyapp.com/google", googleGuide.dontKillMyAppUrl)

        val genericGuide = OemBatteryGuideResolver.forManufacturer("Motorola")
        assertEquals(OemBrand.GENERIC, genericGuide.brand)
        assertTrue(genericGuide.steps.any { it.contains("Allow Unrestricted Battery") })
        assertEquals("https://dontkillmyapp.com", genericGuide.dontKillMyAppUrl)
    }

    @Test
    fun permissionStatus_requiredGrantedOnlyNeedsOverlay() {
        val noneGranted = PermissionStatus()
        assertFalse(noneGranted.requiredGranted)
        assertFalse(noneGranted.allGranted)
        assertEquals(0, noneGranted.grantedCount)
        assertEquals(5, noneGranted.totalCount)

        val onlyOverlay =
            PermissionStatus(
                hasOverlayPermission = true,
                hasNotificationPermission = false,
            )
        assertTrue(onlyOverlay.requiredGranted)
        assertFalse(onlyOverlay.allGranted)
        assertEquals(1, onlyOverlay.grantedCount)

        val onlyNotification =
            PermissionStatus(
                hasOverlayPermission = false,
                hasNotificationPermission = true,
            )
        assertFalse(onlyNotification.requiredGranted)
        assertFalse(onlyNotification.allGranted)
        assertEquals(1, onlyNotification.grantedCount)

        val bothOverlayAndNotification =
            PermissionStatus(
                hasOverlayPermission = true,
                hasNotificationPermission = true,
            )
        assertTrue(bothOverlayAndNotification.requiredGranted)
        assertFalse(bothOverlayAndNotification.allGranted)
        assertEquals(2, bothOverlayAndNotification.grantedCount)

        val fullyGranted =
            PermissionStatus(
                hasOverlayPermission = true,
                hasNotificationPermission = true,
                isIgnoringBatteryOptimizations = true,
                hasContactsPermission = true,
                hasAllFilesPermission = true,
            )
        assertTrue(fullyGranted.requiredGranted)
        assertTrue(fullyGranted.allGranted)
        assertEquals(5, fullyGranted.grantedCount)
    }

    @Test
    fun permissionStatus_degradationWarningsReflectMissingPermissions() {
        val allMissing = PermissionStatus()
        val allWarnings = allMissing.degradationWarnings()
        assertEquals(4, allWarnings.size)
        assertTrue(allWarnings.contains("Overlay permission required to summon search over other apps."))
        assertTrue(allWarnings.contains("Battery optimization active: OEM task killer may pause motion detection."))
        assertTrue(allWarnings.contains("Contacts access skipped: Contacts category hidden from search."))
        assertTrue(allWarnings.contains("All Files access skipped: File search limited to MediaStore media."))

        val partial =
            PermissionStatus(
                hasOverlayPermission = true,
                hasNotificationPermission = true,
                isIgnoringBatteryOptimizations = true,
                hasContactsPermission = false,
                hasAllFilesPermission = true,
            )
        val partialWarnings = partial.degradationWarnings()
        assertEquals(1, partialWarnings.size)
        assertEquals("Contacts access skipped: Contacts category hidden from search.", partialWarnings.first())

        val complete =
            PermissionStatus(
                hasOverlayPermission = true,
                hasNotificationPermission = true,
                isIgnoringBatteryOptimizations = true,
                hasContactsPermission = true,
                hasAllFilesPermission = true,
            )
        assertTrue(complete.degradationWarnings().isEmpty())
    }
}
