package dev.chopchop.search.service

import android.app.ActivityOptions
import android.app.KeyguardManager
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
import androidx.core.content.ContextCompat
import dev.chopchop.search.appContainer
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.CallAudioState
import dev.chopchop.search.gesture.MotionHardwareAdapter
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.gesture.SensorSubscriptionState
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
                    registeredAccel =
                        syncSensorListener(
                            sensor = accelerometerSensor,
                            needed = needAccelerometer,
                            currentlyRegistered = registeredAccel,
                            label = "accelerometer",
                        )
                    registeredGyro =
                        syncSensorListener(
                            sensor = gyroscopeSensor,
                            needed = needGyroscope,
                            currentlyRegistered = registeredGyro,
                            label = "gyroscope",
                        )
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

    private fun syncSensorListener(
        sensor: Sensor?,
        needed: Boolean,
        currentlyRegistered: Boolean,
        label: String,
    ): Boolean {
        if (needed && !currentlyRegistered) {
            sensor ?: return false
            val success =
                sensorManager?.registerListener(
                    this,
                    sensor,
                    SensorManager.SENSOR_DELAY_GAME,
                    sensorHandler,
                ) == true
            DiagnosticsLogger.info(TAG, "Registered $label: success=$success")
            return success
        }
        if (!needed && currentlyRegistered) {
            sensor?.let { sensorManager?.unregisterListener(this, it) }
            DiagnosticsLogger.info(TAG, "Unregistered $label")
            return false
        }
        return currentlyRegistered
    }

    private fun syncEnvironment() {
        motionSession.updateDeviceInteractiveState(
            isInteractive = powerManager?.isInteractive == true,
            isKeyguardLocked = keyguardManager?.isKeyguardLocked != false,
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
                DiagnosticsLogger.info(
                    TAG,
                    "Broadcast received: action=$action, isInteractive=${powerManager?.isInteractive}, " +
                        "isKeyguardLocked=${keyguardManager?.isKeyguardLocked}",
                )
                when (action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        sensorHandler?.removeCallbacksAndMessages(null)
                        dispatchSyncEnvironment()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        dispatchSyncEnvironment()
                        sensorHandler?.postDelayed({ dispatchSyncEnvironment() }, SCREEN_ON_RESYNC_DELAY_MS)
                    }
                    Intent.ACTION_USER_PRESENT -> dispatchSyncEnvironment()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        DiagnosticsLogger.init(applicationContext)
        DiagnosticsLogger.info(TAG, "Service onCreate: pid=${android.os.Process.myPid()}, service instance created")
        sensorManager = getSystemService(SensorManager::class.java)
        accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        gyroscopeSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        powerManager = getSystemService(PowerManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        audioManager = getSystemService(AudioManager::class.java)

        val thread = HandlerThread(SENSOR_THREAD_NAME).apply { start() }
        sensorThread = thread
        sensorHandler = Handler(thread.looper)

        MotionServiceNotification.createChannel(this)

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_EXPORTED)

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
            ACTION_PAUSE_1H -> motionSession.pauseUntil(System.currentTimeMillis() + PAUSE_DURATION_MS)
            ACTION_RESUME -> motionSession.resume()
        }

        val notification = MotionServiceNotification.build(this, motionSession.isPaused())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        DiagnosticsLogger.info(
            TAG,
            "Service onStartCommand: action=${intent?.action}, flags=$flags, startId=$startId, " +
                "foreground service notification posted",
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
        serviceScope.launch {
            container.settingsRepository.userSettings
                .distinctUntilChangedBy { it.selectedGesture to it.sensitivity }
                .collectLatest { settings ->
                    motionSession.configure(settings.selectedGesture, settings.sensitivity)
                }
        }
    }

    private fun observePauseState() {
        serviceScope.launch {
            motionSession.pausedUntilEpochMs.collectLatest {
                MotionServiceNotification.refresh(this@ChopChopMotionService, motionSession.isPaused())
            }
        }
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
        event ?: return
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                motionSession.onAccelerometerSample(event.values[0], event.values[1], event.values[2], event.timestamp)
            }
            Sensor.TYPE_GYROSCOPE -> {
                motionSession.onGyroscopeSample(event.values[0], event.values[1], event.values[2], event.timestamp)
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
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

        val effect =
            if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(HAPTIC_TIMINGS_MS, HAPTIC_AMPLITUDES, -1)
            } else {
                VibrationEffect.createWaveform(HAPTIC_TIMINGS_MS, -1)
            }
        vibrator.vibrate(effect)
    }

    companion object {
        const val TAG = "ChopChopMotionService"
        const val CHANNEL_ID = MotionServiceNotification.CHANNEL_ID
        const val NOTIFICATION_ID = MotionServiceNotification.NOTIFICATION_ID
        const val ACTION_PAUSE_1H = MotionServiceNotification.ACTION_PAUSE_1H
        const val ACTION_RESUME = MotionServiceNotification.ACTION_RESUME

        private const val SENSOR_THREAD_NAME = "ChopChopSensorThread"
        private const val PAUSE_DURATION_MS = 3_600_000L
        private const val SCREEN_ON_RESYNC_DELAY_MS = 300L
        private const val OVERLAY_LAUNCH_TAG = "OverlayLaunch"
        private const val MILLIS_PER_SECOND = 1000L
        private val HAPTIC_TIMINGS_MS = longArrayOf(0L, 28L, 65L, 38L)
        private val HAPTIC_AMPLITUDES = intArrayOf(0, 220, 0, 255)

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ChopChopMotionService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChopChopMotionService::class.java))
        }

        fun getOrCreateOverlayPendingIntent(context: Context): PendingIntent =
            MotionServiceNotification.getOrCreateOverlayPendingIntent(context)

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
                    getOrCreateOverlayPendingIntent(context)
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
            delaySeconds: Int = 3,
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
}
