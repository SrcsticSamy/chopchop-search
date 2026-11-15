package dev.chopchop.search.service

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.chopchop.search.R
import dev.chopchop.search.appContainer
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.CallAudioState
import dev.chopchop.search.gesture.MotionHardwareAdapter
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.gesture.SensorSubscriptionState
import dev.chopchop.search.overlay.OverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class ChopChopMotionService :
    Service(),
    SensorEventListener {
    private val container by lazy { appContainer() }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val motionSession: MotionSession get() = container.motionSession

    private var sensorManager: SensorManager? = null
    private var accelerometerSensor: Sensor? = null
    private var gyroscopeSensor: Sensor? = null
    private var powerManager: PowerManager? = null
    private var keyguardManager: KeyguardManager? = null
    private var audioManager: AudioManager? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    @Volatile
    private var registeredAccel = false

    @Volatile
    private var registeredGyro = false

    private val hardwareAdapter =
        object : MotionHardwareAdapter {
            override fun updateSensorSubscriptions(
                needAccelerometer: Boolean,
                needGyroscope: Boolean,
            ): SensorSubscriptionState =
                synchronized(this@ChopChopMotionService) {
                    if (needAccelerometer && !registeredAccel) {
                        accelerometerSensor?.let { accel ->
                            val success =
                                sensorManager?.registerListener(
                                    this@ChopChopMotionService,
                                    accel,
                                    SensorManager.SENSOR_DELAY_GAME,
                                    sensorHandler,
                                ) == true
                            registeredAccel = success
                            DiagnosticsLogger.info(TAG, "Registered accelerometer: success=$success")
                        }
                    } else if (!needAccelerometer && registeredAccel) {
                        accelerometerSensor?.let { accel ->
                            sensorManager?.unregisterListener(this@ChopChopMotionService, accel)
                        }
                        registeredAccel = false
                        DiagnosticsLogger.info(TAG, "Unregistered accelerometer")
                    }

                    if (needGyroscope && !registeredGyro) {
                        gyroscopeSensor?.let { gyro ->
                            val success =
                                sensorManager?.registerListener(
                                    this@ChopChopMotionService,
                                    gyro,
                                    SensorManager.SENSOR_DELAY_GAME,
                                    sensorHandler,
                                ) == true
                            registeredGyro = success
                            DiagnosticsLogger.info(TAG, "Registered gyroscope: success=$success")
                        }
                    } else if (!needGyroscope && registeredGyro) {
                        gyroscopeSensor?.let { gyro ->
                            sensorManager?.unregisterListener(this@ChopChopMotionService, gyro)
                        }
                        registeredGyro = false
                        DiagnosticsLogger.info(TAG, "Unregistered gyroscope")
                    }

                    SensorSubscriptionState(
                        accelerometerActive = registeredAccel,
                        gyroscopeActive = registeredGyro,
                    )
                }

            override fun currentCallAudioState(): CallAudioState {
                val mode = audioManager?.mode
                return if (mode == AudioManager.MODE_IN_CALL ||
                    mode == AudioManager.MODE_IN_COMMUNICATION ||
                    mode == AudioManager.MODE_RINGTONE
                ) {
                    CallAudioState.IN_CALL_OR_RINGING
                } else {
                    CallAudioState.NORMAL
                }
            }

            override fun performTriggerHaptic() {
                triggerHapticFeedback()
            }

            override fun launchOverlay() {
                launchOverlay(this@ChopChopMotionService)
            }
        }

    private fun syncEnvironment() {
        val isInteractive = powerManager?.isInteractive == true
        val isKeyguardLocked = keyguardManager?.isKeyguardLocked != false
        motionSession.updateDeviceInteractiveState(
            isInteractive = isInteractive,
            isKeyguardLocked = isKeyguardLocked,
        )
    }

    private fun dispatchSyncEnvironment() {
        val handler = sensorHandler
        if (handler != null && Looper.myLooper() != handler.looper) {
            handler.post { syncEnvironment() }
        } else {
            syncEnvironment()
        }
    }

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                val action = intent?.action
                val isInteractive = powerManager?.isInteractive
                val isLocked = keyguardManager?.isKeyguardLocked
                DiagnosticsLogger.info(
                    TAG,
                    "Broadcast received: action=$action, isInteractive=$isInteractive, isKeyguardLocked=$isLocked",
                )
                when (action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        sensorHandler?.removeCallbacksAndMessages(null)
                        dispatchSyncEnvironment()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        dispatchSyncEnvironment()
                        sensorHandler?.postDelayed({ dispatchSyncEnvironment() }, 300L)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        dispatchSyncEnvironment()
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLogger.init(applicationContext)
        DiagnosticsLogger.info(
            TAG,
            "Service onCreate: pid=${android.os.Process.myPid()}, service instance created",
        )
        sensorManager = getSystemService(SensorManager::class.java)
        accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroscopeSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        powerManager = getSystemService(PowerManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        audioManager = getSystemService(AudioManager::class.java)

        val thread = HandlerThread("ChopChopSensorThread").apply { start() }
        sensorThread = thread
        sensorHandler = Handler(thread.looper)

        createNotificationChannel()

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        observeSettings()
        observePauseState()
        warmSearchRepositories()

        motionSession.attachHardware(
            adapter = hardwareAdapter,
            isInteractive = powerManager?.isInteractive == true,
            isKeyguardLocked = keyguardManager?.isKeyguardLocked != false,
        )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_PAUSE_1H -> {
                motionSession.pauseUntil(System.currentTimeMillis() + 3_600_000L)
            }
            ACTION_RESUME -> {
                motionSession.resume()
            }
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        DiagnosticsLogger.info(
            TAG,
            "Service onStartCommand: action=${intent?.action}, flags=$flags, startId=$startId, foreground service notification posted",
        )

        motionSession.onHostStartCommand(
            isInteractive = powerManager?.isInteractive == true,
            isKeyguardLocked = keyguardManager?.isKeyguardLocked != false,
        )
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        DiagnosticsLogger.info(TAG, "Service onDestroy: service destroyed")
        runCatching { unregisterReceiver(screenReceiver) }
        sensorHandler?.removeCallbacksAndMessages(null)
        motionSession.detachHardware(hardwareAdapter)
        sensorManager?.unregisterListener(this)
        registeredAccel = false
        registeredGyro = false
        sensorThread?.quitSafely()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeSettings() {
        val repository = container.settingsRepository
        serviceScope.launch {
            repository.userSettings
                .distinctUntilChangedBy { it.selectedGesture to it.sensitivity }
                .collectLatest { settings ->
                    motionSession.configure(settings.selectedGesture, settings.sensitivity)
                }
        }
    }

    private fun observePauseState() {
        serviceScope.launch {
            motionSession.pausedUntilEpochMs.collectLatest {
                refreshNotification()
            }
        }
    }

    private fun refreshNotification() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun warmSearchRepositories() {
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                container.settingsRepository
                container.searchCatalog.warmUp()
                getOrCreateOverlayPendingIntent(applicationContext)
            }.onFailure { exception ->
                DiagnosticsLogger.error(TAG, "Failed warming repositories", exception)
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                motionSession.onAccelerometerSample(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    event.timestamp,
                )
            }
            Sensor.TYPE_GYROSCOPE -> {
                motionSession.onGyroscopeSample(
                    event.values[0],
                    event.values[1],
                    event.values[2],
                    event.timestamp,
                )
            }
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private fun triggerHapticFeedback() {
        val vibrator =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

        val timings = longArrayOf(0L, 28L, 65L, 38L)
        val effect =
            if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, intArrayOf(0, 220, 0, 255), -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
        vibrator.vibrate(effect)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    "ChopChop Motion Detection",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Monitors motion gestures to launch search overlay"
                    setShowBadge(false)
                }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val overlayPendingIntent = getOrCreateOverlayPendingIntent(this)
        val isPaused = motionSession.isPaused()

        val builder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_search)
                .setOngoing(true)
                .setContentIntent(overlayPendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(
                    0,
                    getString(R.string.notification_action_search),
                    overlayPendingIntent,
                )

        if (isPaused) {
            val resumeIntent =
                Intent(this, ChopChopMotionService::class.java).apply {
                    action = ACTION_RESUME
                }
            val resumePendingIntent =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        this,
                        RESUME_REQUEST_CODE,
                        resumeIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                } else {
                    PendingIntent.getService(
                        this,
                        RESUME_REQUEST_CODE,
                        resumeIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }
            builder
                .setContentTitle(getString(R.string.notification_title_paused))
                .setContentText(getString(R.string.notification_text_paused))
                .addAction(
                    0,
                    getString(R.string.notification_action_resume),
                    resumePendingIntent,
                )
        } else {
            val pauseIntent =
                Intent(this, ChopChopMotionService::class.java).apply {
                    action = ACTION_PAUSE_1H
                }
            val pausePendingIntent =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        this,
                        PAUSE_REQUEST_CODE,
                        pauseIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                } else {
                    PendingIntent.getService(
                        this,
                        PAUSE_REQUEST_CODE,
                        pauseIntent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }
            builder
                .setContentTitle(getString(R.string.notification_title_active))
                .setContentText(getString(R.string.notification_text_active))
                .addAction(
                    0,
                    getString(R.string.notification_action_pause_1h),
                    pausePendingIntent,
                )
        }

        return builder.build()
    }

    companion object {
        const val TAG = "ChopChopMotionService"
        const val CHANNEL_ID = "chopchop_motion_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PAUSE_1H = "dev.chopchop.search.action.PAUSE_1H"
        const val ACTION_RESUME = "dev.chopchop.search.action.RESUME"
        private const val OVERLAY_REQUEST_CODE = 2001
        private const val PAUSE_REQUEST_CODE = 2002
        private const val RESUME_REQUEST_CODE = 2003

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ChopChopMotionService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChopChopMotionService::class.java))
        }

        @Volatile
        private var cachedOverlayPendingIntent: PendingIntent? = null

        fun getOrCreateOverlayPendingIntent(context: Context): PendingIntent =
            cachedOverlayPendingIntent ?: synchronized(this) {
                cachedOverlayPendingIntent ?: run {
                    val overlayIntent =
                        Intent(context.applicationContext, OverlayActivity::class.java).apply {
                            flags =
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        }
                    PendingIntent
                        .getActivity(
                            context.applicationContext,
                            OVERLAY_REQUEST_CODE,
                            overlayIntent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ).also { cachedOverlayPendingIntent = it }
                }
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
                    val pendingIntent = getOrCreateOverlayPendingIntent(context)
                    pendingIntent.send(context, 0, null, null, null, null, options.toBundle())
                } else {
                    val overlayIntent =
                        Intent(context, OverlayActivity::class.java).apply {
                            flags =
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        }
                    context.startActivity(overlayIntent)
                }
            }.onSuccess {
                DiagnosticsLogger.info("OverlayLaunch", "Overlay activity launched successfully")
            }.onFailure { exception ->
                DiagnosticsLogger.error("OverlayLaunch", "Failed to launch overlay", exception)
            }
        }

        fun scheduleBackgroundOverlayTest(
            context: Context,
            delaySeconds: Int = 3,
        ) {
            DiagnosticsLogger.info(
                "OverlayLaunch",
                "Scheduled background overlay test in $delaySeconds seconds. Switch away from app now.",
            )
            Handler(Looper.getMainLooper()).postDelayed(
                {
                    DiagnosticsLogger.info("OverlayLaunch", "Executing scheduled background overlay test")
                    launchOverlay(context.applicationContext)
                },
                delaySeconds * 1000L,
            )
        }
    }
}
