package dev.chopchop.search.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.R
import dev.chopchop.search.overlay.OverlayActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SearchWidgetProviderTest {
    @Test
    fun onUpdate_defaultWidthShowsHintAndPendingIntentTargetsOverlayActivity() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val shadowWidgetManager = Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowWidgetManager.createWidget(SearchWidgetProvider::class.java, R.layout.widget_search_bar)

        val provider = SearchWidgetProvider()
        provider.onUpdate(app, appWidgetManager, intArrayOf(widgetId))

        val remoteViews = shadowWidgetManager.getViewFor(widgetId)
        assertNotNull(remoteViews)
        assertEquals(View.VISIBLE, remoteViews.findViewById<TextView>(R.id.widget_hint_text).visibility)
        assertEquals(View.VISIBLE, remoteViews.findViewById<View>(R.id.widget_accent_dot).visibility)

        val pendingIntent = SearchWidgetProvider.createLaunchPendingIntent(app)
        val shadowPendingIntent = Shadows.shadowOf(pendingIntent)
        val targetIntent = shadowPendingIntent.savedIntent
        assertEquals(OverlayActivity::class.java.name, targetIntent.component?.className)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)

        assertTrue(remoteViews.findViewById<View>(R.id.widget_root).performClick())
        val launchedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(launchedIntent)
        assertEquals(
            ComponentName(app, OverlayActivity::class.java),
            launchedIntent.component,
        )
    }

    @Test
    fun onAppWidgetOptionsChanged_narrowWidthHidesHintAndAccentDot() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val shadowWidgetManager = Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowWidgetManager.createWidget(SearchWidgetProvider::class.java, R.layout.widget_search_bar)

        val provider = SearchWidgetProvider()
        val narrowOptions =
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 60)
            }
        provider.onAppWidgetOptionsChanged(app, appWidgetManager, widgetId, narrowOptions)

        val widgetView = shadowWidgetManager.getViewFor(widgetId)
        assertNotNull(widgetView)
        assertEquals(View.GONE, widgetView.findViewById<TextView>(R.id.widget_hint_text).visibility)
        assertEquals(View.GONE, widgetView.findViewById<View>(R.id.widget_accent_dot).visibility)
        assertEquals(View.VISIBLE, widgetView.findViewById<View>(R.id.widget_icon).visibility)
    }
}
