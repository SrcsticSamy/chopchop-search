package dev.chopchop.search.overlay

import android.app.Activity
import android.app.Application
import android.content.Context
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OverlayWindowEffectsTest {
    @Test
    fun quantizeBlurRadius_returnsEvenValuesBetweenZeroAndMax() {
        assertEquals(0, OverlayWindowEffects.quantizeBlurRadius(-0.5f))
        assertEquals(0, OverlayWindowEffects.quantizeBlurRadius(0f))
        assertEquals(0, OverlayWindowEffects.quantizeBlurRadius(0.03f))
        assertEquals(2, OverlayWindowEffects.quantizeBlurRadius(0.07f))
        assertEquals(16, OverlayWindowEffects.quantizeBlurRadius(0.5f))
        assertEquals(32, OverlayWindowEffects.quantizeBlurRadius(1.0f))
        assertEquals(32, OverlayWindowEffects.quantizeBlurRadius(1.5f))
    }

    @Test
    fun persistImeHeightPxIfValid_savesPortraitAndLandscapeSeparately() {
        val context: Context = ApplicationProvider.getApplicationContext()
        context
            .getSharedPreferences(OverlayWindowEffects.IME_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        OverlayWindowEffects.persistImeHeightPxIfValid(context, isLandscape = false, imeBottomPx = 120, navBarBottomPx = 120)
        assertEquals(0, OverlayWindowEffects.readPersistedImeHeightPx(context, isLandscape = false))

        OverlayWindowEffects.persistImeHeightPxIfValid(context, isLandscape = false, imeBottomPx = 880, navBarBottomPx = 120)
        OverlayWindowEffects.persistImeHeightPxIfValid(context, isLandscape = true, imeBottomPx = 540, navBarBottomPx = 96)

        assertEquals(880, OverlayWindowEffects.readPersistedImeHeightPx(context, isLandscape = false))
        assertEquals(540, OverlayWindowEffects.readPersistedImeHeightPx(context, isLandscape = true))
    }

    @Test
    fun setWindowTouchable_togglesFlagNotTouchable() {
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        val activity = controller.get()
        val effects = OverlayWindowEffects(activity) { false }

        effects.setWindowTouchable(false)
        assertTrue((activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0)

        effects.setWindowTouchable(true)
        assertFalse((activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) != 0)
    }
}
