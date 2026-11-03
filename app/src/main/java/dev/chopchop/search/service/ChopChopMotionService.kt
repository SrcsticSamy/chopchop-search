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
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.chopchop.search.MainActivity
import dev.chopchop.search.R
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.DoubleChopDetector
import dev.chopchop.search.gesture.SensorTraceRecorder
import dev.chopchop.search.gesture.WristTwistDetector
import dev.chopchop.search.overlay.OverlayActivity
import dev.chopchop.search.search.DeviceContactsRepository
import dev.chopchop.search.search.DeviceFileRepository
import dev.chopchop.search.search.DeviceSystemSettingsRepository
import dev.chopchop.search.search.LauncherAppsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

data class PracticeTriggerEvent(
    val gesture: GestureType,
    val peakValue: Float,
    val unit: String,
    val triggerCount: Int,
    val timestampMs: Long,
)

class ChopChopMotionService :
    Service(),
    SensorEventListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val doubleChopDetector = DoubleChopDetector()
    private val wristTwistDetector = WristTwistDetector()

    private var sensorManager: SensorManager? = null
    private var accelerometerSensor: Sensor? = null
    private var gyroscopeSensor: Sensor? = null
    private var powerManager: PowerManager? = null
    private var keyguardManager: KeyguardManager? = null
    private var audioManager: AudioManager? = null
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    @Volatile
    private var selectedGesture: GestureType = GestureType.DOUBLE_CHOP

    @Volatile
    private var currentSensitivity: GestureSensitivity = GestureSensitivity.MEDIUM

    @Volatile
    private var isListening = false

    @Volatile
    private var registeredAccel = false

    @Volatile
    private var registeredGyro = false

    private var gravX = 0f
    private var gravY = 9.81f
    private var gravZ = 0f
    private var gravInitialized = false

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
                        updateSensorRegistration()
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        updateSensorRegistration()
                        sensorHandler?.postDelayed({ updateSensorRegistration() }, 300L)
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        updateSensorRegistration()
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        instance = this
        serviceStartTimeMs = System.currentTimeMillis()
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
        warmSearchRepositories()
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

        DiagnosticsLogger.info(
            TAG,
            "Service onStartCommand: flags=$flags, startId=$startId, foreground service notification posted",
        )

        _isRunning.value = true
        updateSensorRegistration()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        DiagnosticsLogger.info(TAG, "Service onDestroy: service destroyed")
        if (instance === this) instance = null
        _isRunning.value = false
        _sensorListenersActive.value = false
        serviceStartTimeMs = 0L
        runCatching { unregisterReceiver(screenReceiver) }
        sensorHandler?.removeCallbacksAndMessages(null)
        sensorManager?.unregisterListener(this)
        registeredAccel = false
        registeredGyro = false
        isListening = false
        sensorThread?.quitSafely()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeSettings() {
        val repository = DataStoreSettingsRepository.getInstance(applicationContext)
        serviceScope.launch {
            repository.userSettings
                .distinctUntilChangedBy { it.selectedGesture to it.sensitivity }
                .collectLatest { settings ->
                    currentSensitivity = settings.sensitivity
                    doubleChopDetector.sensitivity = settings.sensitivity
                    wristTwistDetector.sensitivity = settings.sensitivity
                    selectedGesture = settings.selectedGesture
                    updateSensorRegistration()
                }
        }
    }

    private fun warmSearchRepositories() {
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                DataStoreSettingsRepository.getInstance(applicationContext)
                LauncherAppsRepository.getInstance(applicationContext)
                DeviceSystemSettingsRepository.getInstance(applicationContext)

                val contactsRepo = DeviceContactsRepository.getInstance(applicationContext)
                if (contactsRepo.hasContactsPermission()) {
                    contactsRepo.refreshContacts()
                }

                val fileRepo = DeviceFileRepository.getInstance(applicationContext)
                if (fileRepo.hasFileAccess()) {
                    fileRepo.refreshFiles()
                }

                OverlayActivity.markFullRefresh()
                getOrCreateOverlayPendingIntent(applicationContext)
            }.onFailure { exception ->
                DiagnosticsLogger.error(TAG, "Failed warming repositories", exception)
            }
        }
    }

    private fun updateSensorRegistration() {
        val handler = sensorHandler
        if (handler != null && Looper.myLooper() != handler.looper) {
            handler.post { updateSensorRegistrationInternal() }
        } else {
            updateSensorRegistrationInternal()
        }
    }

    private fun updateSensorRegistrationInternal() {
        val isInteractive = powerManager?.isInteractive == true
        val isUnlocked = keyguardManager?.isKeyguardLocked == false
        val shouldListen = isInteractive && isUnlocked

        if (shouldListen) {
            val needAccel = (selectedGesture == GestureType.DOUBLE_CHOP) || _isRecordingCsv.value
            val needGyro = true

            if (needAccel && !registeredAccel) {
                accelerometerSensor?.let { accel ->
                    val success =
                        sensorManager?.registerListener(
                            this,
                            accel,
                            SensorManager.SENSOR_DELAY_GAME,
                            sensorHandler,
                        ) == true
                    registeredAccel = success
                    DiagnosticsLogger.info(TAG, "Registered accelerometer: success=$success")
                }
            } else if (!needAccel && registeredAccel) {
                accelerometerSensor?.let { accel ->
                    sensorManager?.unregisterListener(this, accel)
                    registeredAccel = false
                    DiagnosticsLogger.info(TAG, "Unregistered accelerometer (not needed for $selectedGesture)")
                }
            }

            if (needGyro && !registeredGyro) {
                gyroscopeSensor?.let { gyro ->
                    val success =
                        sensorManager?.registerListener(
                            this,
                            gyro,
                            SensorManager.SENSOR_DELAY_GAME,
                            sensorHandler,
                        ) == true
                    registeredGyro = success
                    DiagnosticsLogger.info(TAG, "Registered gyroscope: success=$success")
                }
            } else if (!needGyro && registeredGyro) {
                gyroscopeSensor?.let { gyro ->
                    sensorManager?.unregisterListener(this, gyro)
                    registeredGyro = false
                    DiagnosticsLogger.info(TAG, "Unregistered gyroscope")
                }
            }

            isListening = registeredAccel || registeredGyro
            _sensorListenersActive.value = isListening
        } else {
            if (registeredAccel || registeredGyro || isListening) {
                DiagnosticsLogger.info(
                    TAG,
                    "Unregistering sensors: isInteractive=$isInteractive, isUnlocked=$isUnlocked",
                )
                sensorManager?.unregisterListener(this)
                registeredAccel = false
                registeredGyro = false
                doubleChopDetector.reset()
                wristTwistDetector.reset()
                isListening = false
                _sensorListenersActive.value = false
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        if (_isRecordingCsv.value) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    traceRecorder.onAccelSample(
                        event.values[0],
                        event.values[1],
                        event.values[2],
                        event.timestamp,
                    )
                    _recordedSampleCount.value = traceRecorder.sampleCount()
                }
                Sensor.TYPE_GYROSCOPE -> {
                    traceRecorder.onGyroSample(
                        event.values[0],
                        event.values[1],
                        event.values[2],
                        event.timestamp,
                    )
                    _recordedSampleCount.value = traceRecorder.sampleCount()
                }
            }
        }

        if (_isPracticeMode.value) {
            when (event.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> {
                    if (selectedGesture == GestureType.DOUBLE_CHOP) {
                        val ax = event.values[0]
                        val ay = event.values[1]
                        val az = event.values[2]
                        val rawMag = kotlin.math.sqrt(ax * ax + ay * ay + az * az)
                        if (!gravInitialized && rawMag in 7.0f..12.5f) {
                            gravX = ax
                            gravY = ay
                            gravZ = az
                            gravInitialized = true
                        } else {
                            val alpha = 0.85f
                            gravX = alpha * gravX + (1f - alpha) * ax
                            gravY = alpha * gravY + (1f - alpha) * ay
                            gravZ = alpha * gravZ + (1f - alpha) * az
                        }
                        val lx = ax - gravX
                        val ly = ay - gravY
                        val lz = az - gravZ
                        val magnitude = kotlin.math.sqrt(lx * lx + ly * ly + lz * lz)
                        _livePracticeReading.value = magnitude
                    }
                }
                Sensor.TYPE_GYROSCOPE -> {
                    if (selectedGesture == GestureType.DOUBLE_WRIST_TWIST) {
                        _livePracticeReading.value = abs(event.values[1])
                    }
                }
            }
        }

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                if (selectedGesture == GestureType.DOUBLE_CHOP) {
                    val triggered =
                        doubleChopDetector.onSample(
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.timestamp,
                        )
                    if (triggered) onGestureTriggered(GestureType.DOUBLE_CHOP)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (selectedGesture == GestureType.DOUBLE_CHOP) {
                    doubleChopDetector.onGyroSample(
                        event.values[0],
                        event.values[1],
                        event.values[2],
                        event.timestamp,
                    )
                } else if (selectedGesture == GestureType.DOUBLE_WRIST_TWIST) {
                    val triggered =
                        wristTwistDetector.onSample(
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.timestamp,
                        )
                    if (triggered) onGestureTriggered(GestureType.DOUBLE_WRIST_TWIST)
                }
            }
        }
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int,
    ) = Unit

    private fun onGestureTriggered(gesture: GestureType) {
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val inCooldown =
            lastOverlayLaunchElapsedMs > 0L &&
                (nowElapsedMs - lastOverlayLaunchElapsedMs < OVERLAY_LAUNCH_COOLDOWN_MS)

        if (OverlayActivity.isVisible || inCooldown) {
            DiagnosticsLogger.warn(
                TAG,
                "Gesture $gesture blocked: OverlayActivity isVisible=${OverlayActivity.isVisible}, inCooldown=$inCooldown",
            )
            doubleChopDetector.reset()
            wristTwistDetector.reset()
            return
        }

        val mode = audioManager?.mode
        if (mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
        ) {
            DiagnosticsLogger.warn(TAG, "Gesture $gesture blocked: audio mode=$mode")
            return
        }

        DiagnosticsLogger.info(TAG, "Gesture triggered: $gesture")
        if (_isPracticeMode.value) {
            triggerHapticFeedback()
            practiceTriggerCounter++
            val peak = _livePracticeReading.value
            val unit =
                when (gesture) {
                    GestureType.DOUBLE_CHOP -> "m/s²"
                    GestureType.DOUBLE_WRIST_TWIST -> "rad/s"
                }
            _lastPracticeTrigger.value =
                PracticeTriggerEvent(
                    gesture = gesture,
                    peakValue = peak,
                    unit = unit,
                    triggerCount = practiceTriggerCounter,
                    timestampMs = System.currentTimeMillis(),
                )
            return
        }

        lastOverlayLaunchElapsedMs = nowElapsedMs
        triggerHapticFeedback()
        launchOverlay(this)
    }

    private fun triggerHapticFeedback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator?.vibrate(
                VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK),
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                vibrator?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(50L)
            }
        }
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
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )

        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setContentTitle("ChopChop Search active")
            .setContentText("Trigger your gesture to search apps, contacts, and files")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val TAG = "ChopChopMotionService"
        const val CHANNEL_ID = "chopchop_motion_channel"
        const val NOTIFICATION_ID = 1001
        private const val OVERLAY_REQUEST_CODE = 2001
        const val OVERLAY_LAUNCH_COOLDOWN_MS = 1000L

        @Volatile
        private var lastOverlayLaunchElapsedMs = 0L

        @Volatile
        private var instance: ChopChopMotionService? = null

        private var practiceTriggerCounter = 0
        private var serviceStartTimeMs = 0L

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _sensorListenersActive = MutableStateFlow(false)
        val sensorListenersActiveFlow: StateFlow<Boolean> = _sensorListenersActive.asStateFlow()

        val sensorListenersActive: Boolean
            get() = _sensorListenersActive.value

        val serviceUptimeMillis: Long
            get() =
                if (serviceStartTimeMs > 0L && _isRunning.value) {
                    System.currentTimeMillis() - serviceStartTimeMs
                } else {
                    0L
                }

        private val _isPracticeMode = MutableStateFlow(false)
        val isPracticeMode: StateFlow<Boolean> = _isPracticeMode.asStateFlow()

        private val _livePracticeReading = MutableStateFlow(0f)
        val livePracticeReading: StateFlow<Float> = _livePracticeReading.asStateFlow()

        private val _lastPracticeTrigger = MutableStateFlow<PracticeTriggerEvent?>(null)
        val lastPracticeTrigger: StateFlow<PracticeTriggerEvent?> = _lastPracticeTrigger.asStateFlow()

        private val _isRecordingCsv = MutableStateFlow(false)
        val isRecordingCsv: StateFlow<Boolean> = _isRecordingCsv.asStateFlow()

        private val _recordedSampleCount = MutableStateFlow(0)
        val recordedSampleCount: StateFlow<Int> = _recordedSampleCount.asStateFlow()

        private val traceRecorder = SensorTraceRecorder()

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ChopChopMotionService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ChopChopMotionService::class.java))
        }

        fun setPracticeMode(enabled: Boolean) {
            _isPracticeMode.value = enabled
            if (!enabled) {
                _livePracticeReading.value = 0f
                _lastPracticeTrigger.value = null
            }
            instance?.updateSensorRegistration()
        }

        fun simulatePracticeTrigger(
            gesture: GestureType,
            sensitivity: GestureSensitivity,
        ) {
            practiceTriggerCounter++
            val peak =
                when (gesture) {
                    GestureType.DOUBLE_CHOP -> sensitivity.thresholdMS2 + 2.5f
                    GestureType.DOUBLE_WRIST_TWIST -> sensitivity.thresholdRadS + 1.2f
                }
            val unit =
                when (gesture) {
                    GestureType.DOUBLE_CHOP -> "m/s²"
                    GestureType.DOUBLE_WRIST_TWIST -> "rad/s"
                }
            _lastPracticeTrigger.value =
                PracticeTriggerEvent(
                    gesture = gesture,
                    peakValue = peak,
                    unit = unit,
                    triggerCount = practiceTriggerCounter,
                    timestampMs = System.currentTimeMillis(),
                )
        }

        fun startCsvRecording() {
            traceRecorder.startRecording()
            _isRecordingCsv.value = true
            _recordedSampleCount.value = 0
            instance?.updateSensorRegistration()
        }

        fun stopAndExportCsv(context: Context): File? {
            traceRecorder.stopRecording()
            _isRecordingCsv.value = false
            _recordedSampleCount.value = 0
            return try {
                val file = File(context.cacheDir, "chopchop_sensor_trace_${System.currentTimeMillis()}.csv")
                traceRecorder.writeToFile(file)
            } catch (_: Exception) {
                null
            } finally {
                traceRecorder.clear()
                instance?.updateSensorRegistration()
            }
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
            lastOverlayLaunchElapsedMs = SystemClock.elapsedRealtime()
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
