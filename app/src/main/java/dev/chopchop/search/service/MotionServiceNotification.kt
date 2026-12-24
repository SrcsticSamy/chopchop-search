package dev.chopchop.search.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dev.chopchop.search.R
import dev.chopchop.search.overlay.OverlayActivity

internal object MotionServiceNotification {
    const val CHANNEL_ID = "chopchop_motion_channel"
    const val NOTIFICATION_ID = 1001
    const val ACTION_PAUSE_1H = "dev.chopchop.search.action.PAUSE_1H"
    const val ACTION_RESUME = "dev.chopchop.search.action.RESUME"

    private const val CHANNEL_NAME = "ChopChop Motion Detection"
    private const val CHANNEL_DESCRIPTION = "Monitors motion gestures to launch search overlay"
    private const val OVERLAY_REQUEST_CODE = 2001
    private const val PAUSE_REQUEST_CODE = 2002
    private const val RESUME_REQUEST_CODE = 2003

    @Volatile
    private var cachedOverlayPendingIntent: PendingIntent? = null

    fun createChannel(context: Context) {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = CHANNEL_DESCRIPTION
                setShowBadge(false)
            }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        isPaused: Boolean,
    ): Notification {
        val overlayPendingIntent = getOrCreateOverlayPendingIntent(context)
        val (actionIntentAction, actionRequestCode, titleRes, textRes, actionLabelRes) =
            if (isPaused) {
                NotificationSpec(
                    action = ACTION_RESUME,
                    requestCode = RESUME_REQUEST_CODE,
                    titleRes = R.string.notification_title_paused,
                    textRes = R.string.notification_text_paused,
                    actionLabelRes = R.string.notification_action_resume,
                )
            } else {
                NotificationSpec(
                    action = ACTION_PAUSE_1H,
                    requestCode = PAUSE_REQUEST_CODE,
                    titleRes = R.string.notification_title_active,
                    textRes = R.string.notification_text_active,
                    actionLabelRes = R.string.notification_action_pause_1h,
                )
            }

        val togglePendingIntent =
            PendingIntent.getForegroundService(
                context,
                actionRequestCode,
                Intent(context, ChopChopMotionService::class.java).apply {
                    action = actionIntentAction
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        return NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_search)
            .setOngoing(true)
            .setContentIntent(overlayPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(textRes))
            .addAction(0, context.getString(R.string.notification_action_search), overlayPendingIntent)
            .addAction(0, context.getString(actionLabelRes), togglePendingIntent)
            .build()
    }

    fun refresh(
        context: Context,
        isPaused: Boolean,
    ) {
        context
            .getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, build(context, isPaused))
    }

    fun getOrCreateOverlayPendingIntent(context: Context): PendingIntent =
        cachedOverlayPendingIntent ?: synchronized(this) {
            cachedOverlayPendingIntent ?: run {
                val appContext = context.applicationContext
                val overlayIntent = createOverlayIntent(appContext)
                PendingIntent
                    .getActivity(
                        appContext,
                        OVERLAY_REQUEST_CODE,
                        overlayIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ).also { cachedOverlayPendingIntent = it }
            }
        }

    fun createOverlayIntent(context: Context): Intent =
        Intent(context, OverlayActivity::class.java).apply {
            flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_ANIMATION
        }

    private data class NotificationSpec(
        val action: String,
        val requestCode: Int,
        val titleRes: Int,
        val textRes: Int,
        val actionLabelRes: Int,
    )
}
