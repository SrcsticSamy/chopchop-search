package dev.chopchop.search.service

import android.app.ActivityOptions
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dev.chopchop.search.appContainer
import dev.chopchop.search.diagnostics.DiagnosticsLogger

internal object MotionServiceActions {
    private const val OVERLAY_LAUNCH_TAG = "OverlayLaunch"
    private const val MILLIS_PER_SECOND = 1000L
    private val HAPTIC_TIMINGS_MS = longArrayOf(0L, 28L, 65L, 38L)
    private val HAPTIC_AMPLITUDES = intArrayOf(0, 220, 0, 255)

    fun triggerHapticFeedback(context: Context) {
        val vibrator =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

        val effect =
            if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(HAPTIC_TIMINGS_MS, HAPTIC_AMPLITUDES, -1)
            } else {
                VibrationEffect.createWaveform(HAPTIC_TIMINGS_MS, -1)
            }
        vibrator.vibrate(effect)
    }

    fun launchOverlay(context: Context) {
        context.appContainer().motionSession.recordManualOverlayLaunch()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options =
                    ActivityOptions.makeBasic().apply {
                        setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                        )
                    }
                MotionServiceNotification
                    .getOrCreateOverlayPendingIntent(context)
                    .send(context, 0, null, null, null, null, options.toBundle())
            } else {
                context.startActivity(MotionServiceNotification.createOverlayIntent(context))
            }
        }.onSuccess {
            DiagnosticsLogger.info(OVERLAY_LAUNCH_TAG, "Overlay activity launched successfully")
        }.onFailure { exception ->
            DiagnosticsLogger.error(OVERLAY_LAUNCH_TAG, "Failed to launch overlay", exception)
        }
    }

    fun scheduleBackgroundOverlayTest(
        context: Context,
        delaySeconds: Int,
    ) {
        DiagnosticsLogger.info(
            OVERLAY_LAUNCH_TAG,
            "Scheduled background overlay test in $delaySeconds seconds. Switch away from app now.",
        )
        Handler(Looper.getMainLooper()).postDelayed(
            {
                DiagnosticsLogger.info(OVERLAY_LAUNCH_TAG, "Executing scheduled background overlay test")
                launchOverlay(context.applicationContext)
            },
            delaySeconds * MILLIS_PER_SECOND,
        )
    }
}
