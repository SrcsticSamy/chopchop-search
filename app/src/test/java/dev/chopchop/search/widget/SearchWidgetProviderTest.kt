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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun createLaunchPendingIntent_targetsTrampolineActivityWithUniqueRequestCode() {
        val app: Application = ApplicationProvider.getApplicationContext()

        val firstPending = SearchWidgetProvider.createLaunchPendingIntent(app, appWidgetId = 12)
        val secondPending = SearchWidgetProvider.createLaunchPendingIntent(app, appWidgetId = 45)

        val firstShadow = Shadows.shadowOf(firstPending)
        val secondShadow = Shadows.shadowOf(secondPending)
        val targetIntent = firstShadow.savedIntent

        assertEquals(WidgetSearchTrampolineActivity::class.java.name, targetIntent.component?.className)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP != 0)
        assertTrue(targetIntent.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION != 0)
        assertEquals(4012, firstShadow.requestCode)
        assertEquals(4045, secondShadow.requestCode)
        assertNotEquals(firstShadow.requestCode, secondShadow.requestCode)
    }

    @Test
    fun selectLayoutForWidth_matchesCompactMediumAndWideBreakpoints() {
        assertEquals(R.layout.widget_search_compact, SearchWidgetProvider.selectLayoutForWidth(48))
        assertEquals(R.layout.widget_search_compact, SearchWidgetProvider.selectLayoutForWidth(109))
        assertEquals(R.layout.widget_search_medium, SearchWidgetProvider.selectLayoutForWidth(110))
        assertEquals(R.layout.widget_search_medium, SearchWidgetProvider.selectLayoutForWidth(199))
        assertEquals(R.layout.widget_search_bar, SearchWidgetProvider.selectLayoutForWidth(200))
        assertEquals(R.layout.widget_search_bar, SearchWidgetProvider.selectLayoutForWidth(320))
    }

    @Test
    fun onUpdate_api34_createsResponsiveRemoteViewsAndLaunchesOverlay() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val shadowWidgetManager = Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowWidgetManager.createWidget(SearchWidgetProvider::class.java, R.layout.widget_search_bar)

        val provider = SearchWidgetProvider()
        provider.onUpdate(app, appWidgetManager, intArrayOf(widgetId))

        val remoteViews = shadowWidgetManager.getViewFor(widgetId)
        assertNotNull(remoteViews)
        assertTrue(remoteViews.findViewById<View>(R.id.widget_root).performClick())

        val launchedIntent = Shadows.shadowOf(app).nextStartedActivity
        assertNotNull(launchedIntent)
        assertEquals(
            ComponentName(app, WidgetSearchTrampolineActivity::class.java),
            launchedIntent.component,
        )
    }

    @Test
    @Config(sdk = [30])
    fun onAppWidgetOptionsChanged_api30_selectsCompactMediumAndWideLayouts() {
        val app: Application = ApplicationProvider.getApplicationContext()
        val appWidgetManager = AppWidgetManager.getInstance(app)
        val shadowWidgetManager = Shadows.shadowOf(appWidgetManager)
        val widgetId = shadowWidgetManager.createWidget(SearchWidgetProvider::class.java, R.layout.widget_search_bar)
        val provider = SearchWidgetProvider()

        val compactOptions =
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 80)
            }
        provider.onAppWidgetOptionsChanged(app, appWidgetManager, widgetId, compactOptions)
        val compactView = shadowWidgetManager.getViewFor(widgetId)
        assertNull(compactView.findViewById<TextView>(R.id.widget_hint_text))
        assertNull(compactView.findViewById<View>(R.id.widget_accent_dot))
        assertEquals(View.VISIBLE, compactView.findViewById<View>(R.id.widget_icon).visibility)

        val mediumOptions =
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 150)
            }
        provider.onAppWidgetOptionsChanged(app, appWidgetManager, widgetId, mediumOptions)
        val mediumView = shadowWidgetManager.getViewFor(widgetId)
        assertEquals(
            app.getString(R.string.shortcut_search_short),
            mediumView.findViewById<TextView>(R.id.widget_hint_text).text.toString(),
        )
        assertEquals(View.VISIBLE, mediumView.findViewById<View>(R.id.widget_accent_dot).visibility)

        val wideOptions =
            Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 240)
            }
        provider.onAppWidgetOptionsChanged(app, appWidgetManager, widgetId, wideOptions)
        val wideView = shadowWidgetManager.getViewFor(widgetId)
        assertEquals(
            app.getString(R.string.widget_search_placeholder),
            wideView.findViewById<TextView>(R.id.widget_hint_text).text.toString(),
        )
        assertEquals(View.VISIBLE, wideView.findViewById<View>(R.id.widget_accent_dot).visibility)
    }
}
