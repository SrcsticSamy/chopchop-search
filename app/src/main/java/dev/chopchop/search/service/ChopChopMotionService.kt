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
 * Foreground service that captures accelerometer events to detect trigger gestures.
 *
 * FE / React Analogy:
 * Analogous to a persistent Web Worker / Service Worker background task that monitors
 * window `devicemotion` events, but pauses and unregisters event listeners whenever
 * `document.visibilityState === 'hidden'` (display off or lockscreen active) to guarantee
 * zero standby battery drain.
 */
class ChopChopMotionService :
    Service(),
    SensorEventListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val doubleChopDetector = DoubleChopDetector()

    private var sensorManager: SensorManager? = null
    private var linearAccelSensor: Sensor? = null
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
        linearAccelSensor =
            sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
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
        if (selectedGesture != GestureType.DOUBLE_CHOP) return
        if (OverlayActivity.isVisible) {
            doubleChopDetector.reset()
            return
        }

        if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            doubleChopDetector.onGyroSample(
                gyroX = event.values[0],
                gyroY = event.values[1],
                gyroZ = event.values[2],
                timestampNs = event.timestamp,
            )
            return
        }

        if (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION || event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            val detected =
                doubleChopDetector.onSample(
                    accelX = event.values[0],
                    accelY = event.values[1],
                    accelZ = event.values[2],
                    timestampNs = event.timestamp,
                    isLinearAcceleration = (event.sensor.type == Sensor.TYPE_LINEAR_ACCELERATION),
                )

            if (detected) {
                onGestureTriggered()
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
                    selectedGesture = settings.selectedGesture
                    Log.i(TAG, "Sensitivity updated to ${settings.sensitivity} (${settings.sensitivity.thresholdValue} m/s²)")
                    updateSensorRegistration()
                }
            }
        }
    }

    private fun updateSensorRegistration() {
        val isInteractive = powerManager?.isInteractive == true
        val isUnlocked = keyguardManager?.isKeyguardLocked == false
        val shouldListen = isInteractive && isUnlocked && (selectedGesture == GestureType.DOUBLE_CHOP)

        if (shouldListen) {
            if (!isListening && linearAccelSensor != null) {
                sensorManager?.registerListener(
                    this,
                    linearAccelSensor,
                    SensorManager.SENSOR_DELAY_GAME,
                    sensorHandler,
                )
                gyroscopeSensor?.let { gyro ->
                    sensorManager?.registerListener(
                        this,
                        gyro,
                        SensorManager.SENSOR_DELAY_GAME,
                        sensorHandler,
                    )
                }
                isListening = true
                Log.d(TAG, "Motion listeners registered")
            }
        } else {
            if (isListening) {
                sensorManager?.unregisterListener(this)
                doubleChopDetector.reset()
                isListening = false
                Log.d(TAG, "Motion listeners unregistered")
            }
        }
    }

    private fun onGestureTriggered() {
        if (OverlayActivity.isVisible) {
            doubleChopDetector.reset()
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
                    description = "Monitors double chop gesture to launch search overlay"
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
            .setContentText("Double chop your phone to search apps, contacts, and files")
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
