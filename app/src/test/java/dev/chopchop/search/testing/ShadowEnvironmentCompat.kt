package dev.chopchop.search.testing

import android.os.Environment
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Resetter
import org.robolectric.shadows.ShadowEnvironment

/**
 * Extends Robolectric's [ShadowEnvironment] to shadow [Environment.isExternalStorageManager],
 * which otherwise throws ArrayIndexOutOfBoundsException in Robolectric API 34 when no external
 * storage volume is mounted.
 */
@Implements(Environment::class)
open class ShadowEnvironmentCompat : ShadowEnvironment() {
    companion object {
        @JvmStatic
        var isExternalStorageManagerEnabled: Boolean = false

        @Implementation
        @JvmStatic
        fun isExternalStorageManager(): Boolean = isExternalStorageManagerEnabled

        @Resetter
        @JvmStatic
        fun resetCompat() {
            ShadowEnvironment.reset()
            isExternalStorageManagerEnabled = false
        }
    }
}
