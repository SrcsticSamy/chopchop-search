package dev.chopchop.search.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import dev.chopchop.search.R
import dev.chopchop.search.overlay.OverlayActivity

/**
 * Monochrome pill home-screen search widget that directly opens [OverlayActivity].
 */
class SearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            updateWidget(context, appWidgetManager, appWidgetId, options)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    companion object {
        private const val COMPACT_MIN_WIDTH_DP = 110
        private const val DEFAULT_MIN_WIDTH_DP = 180

        internal fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle,
        ) {
            val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, DEFAULT_MIN_WIDTH_DP)
            val isCompact = minWidthDp in 1 until COMPACT_MIN_WIDTH_DP
            val views = RemoteViews(context.packageName, R.layout.widget_search_bar)
            val detailVisibility = if (isCompact) View.GONE else View.VISIBLE
            views.setViewVisibility(R.id.widget_hint_text, detailVisibility)
            views.setViewVisibility(R.id.widget_accent_dot, detailVisibility)
            views.setOnClickPendingIntent(R.id.widget_root, createLaunchPendingIntent(context))
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        internal fun createLaunchPendingIntent(context: Context): PendingIntent {
            val intent =
                Intent(context, OverlayActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val activityOptions =
                    ActivityOptions
                        .makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        ).toBundle()
                PendingIntent.getActivity(context, 0, intent, flags, activityOptions)
            } else {
                PendingIntent.getActivity(context, 0, intent, flags)
            }
        }
    }
}
