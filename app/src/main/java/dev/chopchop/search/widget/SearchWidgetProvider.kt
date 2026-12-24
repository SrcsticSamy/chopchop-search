package dev.chopchop.search.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import dev.chopchop.search.R

/**
 * Monochrome pill home-screen search widget that opens [OverlayActivity] via [WidgetSearchTrampolineActivity].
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
        private const val REQUEST_CODE_BASE = 4000
        internal const val COMPACT_MIN_WIDTH_DP = 110
        internal const val WIDE_MIN_WIDTH_DP = 200
        private const val DEFAULT_MIN_WIDTH_DP = 250

        internal fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle,
        ) {
            val appContext = context.applicationContext
            val pendingIntent = createLaunchPendingIntent(appContext, appWidgetId)
            val compactViews = createRemoteViews(appContext, R.layout.widget_search_compact, pendingIntent)
            val mediumViews = createRemoteViews(appContext, R.layout.widget_search_medium, pendingIntent)
            val wideViews = createRemoteViews(appContext, R.layout.widget_search_bar, pendingIntent)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val responsiveViews =
                    RemoteViews(
                        mapOf(
                            SizeF(48f, 48f) to compactViews,
                            SizeF(110f, 48f) to mediumViews,
                            SizeF(200f, 48f) to wideViews,
                        ),
                    )
                appWidgetManager.updateAppWidget(appWidgetId, responsiveViews)
            } else {
                val minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, DEFAULT_MIN_WIDTH_DP)
                val selectedViews = selectLegacyViews(minWidthDp, compactViews, mediumViews, wideViews)
                appWidgetManager.updateAppWidget(appWidgetId, selectedViews)
            }
        }

        internal fun selectLegacyViews(
            minWidthDp: Int,
            compactViews: RemoteViews,
            mediumViews: RemoteViews,
            wideViews: RemoteViews,
        ): RemoteViews =
            when {
                minWidthDp < COMPACT_MIN_WIDTH_DP -> compactViews
                minWidthDp < WIDE_MIN_WIDTH_DP -> mediumViews
                else -> wideViews
            }

        @LayoutRes
        internal fun selectLayoutForWidth(minWidthDp: Int): Int =
            when {
                minWidthDp < COMPACT_MIN_WIDTH_DP -> R.layout.widget_search_compact
                minWidthDp < WIDE_MIN_WIDTH_DP -> R.layout.widget_search_medium
                else -> R.layout.widget_search_bar
            }

        private fun createRemoteViews(
            context: Context,
            @LayoutRes layoutRes: Int,
            pendingIntent: PendingIntent,
        ): RemoteViews =
            RemoteViews(context.packageName, layoutRes).apply {
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }

        internal fun requestCodeForWidget(appWidgetId: Int): Int = REQUEST_CODE_BASE + appWidgetId

        internal fun createLaunchPendingIntent(
            context: Context,
            appWidgetId: Int,
        ): PendingIntent {
            val appContext = context.applicationContext
            val intent =
                Intent(appContext, WidgetSearchTrampolineActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    )
                }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val requestCode = requestCodeForWidget(appWidgetId)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val activityOptions =
                    ActivityOptions
                        .makeBasic()
                        .setPendingIntentCreatorBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        ).toBundle()
                PendingIntent.getActivity(appContext, requestCode, intent, flags, activityOptions)
            } else {
                PendingIntent.getActivity(appContext, requestCode, intent, flags)
            }
        }
    }
}
