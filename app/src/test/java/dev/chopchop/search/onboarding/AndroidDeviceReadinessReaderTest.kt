package dev.chopchop.search.onboarding

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.os.PowerManager
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.testing.ShadowEnvironmentCompat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [ShadowEnvironmentCompat::class])
class AndroidDeviceReadinessReaderTest {
    private lateinit var app: Application
    private lateinit var reader: AndroidDeviceReadinessReader

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        reader = AndroidDeviceReadinessReader(app)
    }

    @Test
    fun readPermissionStatus_reflectsDeniedAndGrantedStatesAtApi34() {
        ShadowSettings.setCanDrawOverlays(false)
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_CONTACTS,
        )
        val appOps = app.getSystemService(AppOpsManager::class.java)
        Shadows.shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            app.packageName,
            AppOpsManager.MODE_IGNORED,
        )

        val denied = reader.readPermissionStatus()
        assertFalse(denied.hasOverlayPermission)
        assertFalse(denied.hasNotificationPermission)
        assertFalse(denied.isIgnoringBatteryOptimizations)
        assertFalse(denied.hasContactsPermission)
        assertFalse(denied.hasAllFilesPermission)
        assertFalse(denied.hasUsageAccessPermission)

        ShadowSettings.setCanDrawOverlays(true)
        ShadowEnvironmentCompat.isExternalStorageManagerEnabled = true
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.READ_CONTACTS,
        )
        val powerManager = app.getSystemService(PowerManager::class.java)
        Shadows.shadowOf(powerManager).setIgnoringBatteryOptimizations(app.packageName, true)

        Shadows.shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            app.packageName,
            AppOpsManager.MODE_ALLOWED,
        )

        val granted = reader.readPermissionStatus()
        assertTrue(granted.hasOverlayPermission)
        assertTrue(granted.hasNotificationPermission)
        assertTrue(granted.isIgnoringBatteryOptimizations)
        assertTrue(granted.hasContactsPermission)
        assertTrue(granted.hasAllFilesPermission)
        assertTrue(granted.hasUsageAccessPermission)
    }
}
