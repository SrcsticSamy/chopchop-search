package dev.chopchop.search.service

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
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.chopchop.search.R
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.settingsDataStore
import dev.chopchop.search.gesture.DoubleChopDetector
import dev.chopchop.search.gesture.QuickFlipDetector
import dev.chopchop.search.gesture.WristTwistDetector
import dev.chopchop.search.overlay.OverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service that captures accelerometer and gyroscope events to detect trigger gestures.
 *
 * Supports [GestureType.DOUBLE_CHOP] (accelerometer + gyro guard),
 * [GestureType.DOUBLE_WRIST_TWIST] (gyroscope axial roll detector), and
 * [GestureType.QUICK_FLIP] (accelerometer gravitational inversion classifier).
 */
class ChopChopMotionService :
    Service(),
    SensorEventListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val doubleChopDetector = DoubleChopDetector()
    private val wristTwistDetector = WristTwistDetector()
    private val quickFlipDetector = QuickFlipDetector()

    private var sensorManager: SensorManager? = null
    private var accelerometerSensor: Sensor? = null
    private var gyroscopeSensor: Sensor? = null
    private var powerManager: PowerManager? = null
    private var keyguardManager: KeyguardManager? = null
    private var audioManager: AudioManager? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    private var selectedGesture: GestureType = GestureType.DOUBLE_CHOP
    private var isListening = false

    private val screenReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF,
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT,
                    -> updateSensorRegistration()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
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
        registerReceiver(screenReceiver, filter)

        observeSettings()
        _isRunning.value = true
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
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

        _isRunning.value = true
        updateSensorRegistration()
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        runCatching { unregisterReceiver(screenReceiver) }
        sensorManager?.unregisterListener(this)
        isListening = false
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        if (OverlayActivity.isVisible) {
            doubleChopDetector.reset()
            wristTwistDetector.reset()
            quickFlipDetector.reset()
            return
        }

        when (selectedGesture) {
            GestureType.DOUBLE_CHOP -> {
                if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    doubleChopDetector.onGyroSample(
                        gyroX = event.values[0],
                        gyroY = event.values[1],
                        gyroZ = event.values[2],
                        timestampNs = event.timestamp,
                    )
                    return
                }

                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val detected =
                        doubleChopDetector.onSample(
                            accelX = event.values[0],
                            accelY = event.values[1],
                            accelZ = event.values[2],
                            timestampNs = event.timestamp,
                        )

                    if (detected) {
                        onGestureTriggered()
                    }
                }
            }

            GestureType.DOUBLE_WRIST_TWIST -> {
                if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    val detected =
                        wristTwistDetector.onSample(
                            gyroX = event.values[0],
                            gyroY = event.values[1],
                            gyroZ = event.values[2],
                            timestampNs = event.timestamp,
                        )

                    if (detected) {
                        onGestureTriggered()
                    }
                }
            }

            GestureType.QUICK_FLIP -> {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    val detected =
                        quickFlipDetector.onAccelSample(
                            accelX = event.values[0],
                            accelY = event.values[1],
                            accelZ = event.values[2],
                            timestampNs = event.timestamp,
                        )

                    if (detected) {
                        onGestureTriggered()
                    }
                } else if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    val detected =
                        quickFlipDetector.onGyroSample(
                            gyroX = event.values[0],
                            gyroY = event.values[1],
                            gyroZ = event.values[2],
                            timestampNs = event.timestamp,
                        )

                    if (detected) {
                        onGestureTriggered()
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private fun observeSettings() {
        val repository = DataStoreSettingsRepository(applicationContext.settingsDataStore)
        serviceScope.launch {
            repository.userSettings.collectLatest { settings ->
                sensorHandler?.post {
                    doubleChopDetector.sensitivity = settings.sensitivity
                    wristTwistDetector.sensitivity = settings.sensitivity
                    quickFlipDetector.sensitivity = settings.sensitivity
                    if (selectedGesture != settings.selectedGesture) {
                        doubleChopDetector.reset()
                        wristTwistDetector.reset()
                        quickFlipDetector.reset()
                        selectedGesture = settings.selectedGesture
                    }
                    Log.i(TAG, "Settings updated: gesture=$selectedGesture, sensitivity=${settings.sensitivity}")
                    updateSensorRegistration()
                }
            }
        }
    }

    private fun updateSensorRegistration() {
        val isInteractive = powerManager?.isInteractive == true
        val isUnlocked = keyguardManager?.isKeyguardLocked == false
        val shouldListen = isInteractive && isUnlocked

        if (shouldListen) {
            if (!isListening) {
                accelerometerSensor?.let { accel ->
                    sensorManager?.registerListener(
                        this,
                        accel,
                        SensorManager.SENSOR_DELAY_GAME,
                        sensorHandler,
                    )
                }
                gyroscopeSensor?.let { gyro ->
                    sensorManager?.registerListener(
                        this,
                        gyro,
                        SensorManager.SENSOR_DELAY_GAME,
                        sensorHandler,
                    )
                }
                isListening = true
                Log.d(TAG, "Motion listeners registered (gesture=$selectedGesture)")
            }
        } else {
            if (isListening) {
                sensorManager?.unregisterListener(this)
                doubleChopDetector.reset()
                wristTwistDetector.reset()
                quickFlipDetector.reset()
                isListening = false
                Log.d(TAG, "Motion listeners unregistered")
            }
        }
    }

    private fun onGestureTriggered() {
        if (OverlayActivity.isVisible) {
            doubleChopDetector.reset()
            wristTwistDetector.reset()
            quickFlipDetector.reset()
            return
        }

        val mode = audioManager?.mode
        if (mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
        ) {
            Log.i(TAG, "Gesture ignored: active phone call or ringtone in progress")
            return
        }

        runCatching {
            val vibrator = getSystemService(Vibrator::class.java)
            vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }

        val overlayIntent =
            Intent(this, OverlayActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            }
        startActivity(overlayIntent)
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
        val pendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, OverlayActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setContentTitle("ChopChop Search active")
            .setContentText("Trigger your gesture to search apps, contacts, and files")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val TAG = "ChopChopMotionService"
        private const val CHANNEL_ID = "chopchop_motion_channel"
        private const val NOTIFICATION_ID = 1001

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ChopChopMotionService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChopChopMotionService::class.java))
        }
    }
}
