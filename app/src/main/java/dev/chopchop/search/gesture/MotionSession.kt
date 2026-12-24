package dev.chopchop.search.gesture

import android.os.SystemClock
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class PracticeTriggerEvent(
    val gesture: GestureType,
    val peakValue: Float,
    val unit: String,
    val triggerCount: Int,
    val timestampMs: Long,
)

enum class CallAudioState {
    NORMAL,
    IN_CALL_OR_RINGING,
}

data class SensorSubscriptionState(
    val accelerometerActive: Boolean,
    val gyroscopeActive: Boolean,
) {
    val anyActive: Boolean
        get() = accelerometerActive || gyroscopeActive
}

interface MotionHardwareAdapter {
    fun updateSensorSubscriptions(
        needAccelerometer: Boolean,
        needGyroscope: Boolean,
    ): SensorSubscriptionState

    fun currentCallAudioState(): CallAudioState

    fun performTriggerHaptic()

    fun launchOverlay()
}

data class MotionSessionState(
    val isServiceRunning: Boolean = false,
    val sensorListenersActive: Boolean = false,
    val serviceStartTimeMs: Long = 0L,
    val selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
    val sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val isPracticeMode: Boolean = false,
    val lastPracticeTrigger: PracticeTriggerEvent? = null,
    val isRecordingCsv: Boolean = false,
    val recordedSampleCount: Int = 0,
    val isOverlayVisible: Boolean = false,
) {
    fun uptimeMillis(nowWallMs: Long = System.currentTimeMillis()): Long =
        if (isServiceRunning && serviceStartTimeMs > 0L) {
            (nowWallMs - serviceStartTimeMs).coerceAtLeast(0L)
        } else {
            0L
        }
}

class MotionSession(
    hardware: MotionHardwareAdapter? = null,
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val nowEpochMsProvider: () -> Long = currentTimeMillis,
    private val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(MotionSessionState())
    val state: StateFlow<MotionSessionState> = _state.asStateFlow()

    private val _pausedUntilEpochMs = MutableStateFlow(0L)
    val pausedUntilEpochMs: StateFlow<Long> = _pausedUntilEpochMs.asStateFlow()

    private val _livePracticeReading = MutableStateFlow(0f)
    val livePracticeReading: StateFlow<Float> = _livePracticeReading.asStateFlow()

    private val subscriptionLock = Any()
    private val lock = Any()
    private val doubleChopDetector = DoubleChopDetector()
    private val wristTwistDetector = WristTwistDetector()
    private val traceRecorder = SensorTraceRecorder()

    private var hardwareAdapter: MotionHardwareAdapter? = null
    private var isInteractive: Boolean = false
    private var isKeyguardLocked: Boolean = false
    private var lastOverlayLaunchElapsedMs: Long = 0L
    private var practiceTriggerCounter: Int = 0
    private var autoResumeJob: Job? = null

    init {
        if (hardware != null) {
            synchronized(lock) {
                hardwareAdapter = hardware
                isInteractive = true
                isKeyguardLocked = false
                _state.update { current ->
                    current.copy(
                        isServiceRunning = true,
                        serviceStartTimeMs = nowEpochMsProvider(),
                    )
                }
            }
            syncSensorSubscriptions()
        }
    }

    fun isPaused(nowEpochMs: Long = nowEpochMsProvider()): Boolean {
        val until = _pausedUntilEpochMs.value
        return until > 0L && until > nowEpochMs
    }

    fun pauseUntil(untilEpochMs: Long) {
        val remainingMs = untilEpochMs - nowEpochMsProvider()
        if (remainingMs <= 0L) {
            resume()
            return
        }
        synchronized(lock) {
            autoResumeJob?.cancel()
            _pausedUntilEpochMs.value = untilEpochMs
            autoResumeJob =
                coroutineScope.launch {
                    delay(remainingMs)
                    synchronized(lock) {
                        _pausedUntilEpochMs.value = 0L
                        autoResumeJob = null
                    }
                    syncSensorSubscriptions()
                }
        }
        syncSensorSubscriptions()
    }

    fun resume() {
        synchronized(lock) {
            autoResumeJob?.cancel()
            autoResumeJob = null
            _pausedUntilEpochMs.value = 0L
        }
        syncSensorSubscriptions()
    }

    fun attachHardware(
        adapter: MotionHardwareAdapter,
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
    ) {
        synchronized(lock) {
            hardwareAdapter = adapter
            this.isInteractive = isInteractive
            this.isKeyguardLocked = isKeyguardLocked
            _state.update { current ->
                current.copy(
                    isServiceRunning = true,
                    serviceStartTimeMs = nowEpochMsProvider(),
                )
            }
        }
        syncSensorSubscriptions()
    }

    fun onHostStartCommand(
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
    ) {
        val nowMs = nowEpochMsProvider()
        synchronized(lock) {
            this.isInteractive = isInteractive
            this.isKeyguardLocked = isKeyguardLocked
            _state.update { current ->
                val startTime = if (current.serviceStartTimeMs > 0L) current.serviceStartTimeMs else nowMs
                current.copy(
                    isServiceRunning = true,
                    serviceStartTimeMs = startTime,
                )
            }
        }
        syncSensorSubscriptions()
    }

    fun detachHardware(adapter: MotionHardwareAdapter? = null) {
        synchronized(subscriptionLock) {
            val oldAdapter: MotionHardwareAdapter?
            synchronized(lock) {
                if (adapter != null && hardwareAdapter !== adapter) {
                    return
                }
                oldAdapter = hardwareAdapter
                hardwareAdapter = null
                doubleChopDetector.resetAll()
                wristTwistDetector.reset()
                _state.update { current ->
                    current.copy(
                        isServiceRunning = false,
                        sensorListenersActive = false,
                        serviceStartTimeMs = 0L,
                    )
                }
            }
            oldAdapter?.updateSensorSubscriptions(
                needAccelerometer = false,
                needGyroscope = false,
            )
        }
    }

    fun updateDeviceInteractiveState(
        isInteractive: Boolean,
        isKeyguardLocked: Boolean,
    ) {
        synchronized(lock) {
            this.isInteractive = isInteractive
            this.isKeyguardLocked = isKeyguardLocked
        }
        syncSensorSubscriptions()
    }

    fun configure(
        gesture: GestureType,
        sensitivity: GestureSensitivity,
    ) {
        synchronized(lock) {
            if (doubleChopDetector.sensitivity != sensitivity) {
                doubleChopDetector.sensitivity = sensitivity
            }
            if (wristTwistDetector.sensitivity != sensitivity) {
                wristTwistDetector.sensitivity = sensitivity
            }
            _state.update { current ->
                if (current.selectedGesture != gesture || current.sensitivity != sensitivity) {
                    current.copy(
                        selectedGesture = gesture,
                        sensitivity = sensitivity,
                    )
                } else {
                    current
                }
            }
        }
        syncSensorSubscriptions()
    }

    private fun syncSensorSubscriptions() {
        synchronized(subscriptionLock) {
            val targetAdapter: MotionHardwareAdapter?
            val shouldListen: Boolean
            val needAccelerometer: Boolean
            // DOUBLE_CHOP requires gyroscope for 180ms axial wrist-twist lockout,
            // DOUBLE_WRIST_TWIST requires gyroscope for roll detection,
            // and CSV trace recording captures both sensors.
            val needGyroscope = true

            synchronized(lock) {
                val currentState = _state.value
                targetAdapter = hardwareAdapter
                shouldListen =
                    currentState.isServiceRunning &&
                    targetAdapter != null &&
                    isInteractive &&
                    !isKeyguardLocked &&
                    !isPaused()
                if (!shouldListen) {
                    doubleChopDetector.resetAll()
                    wristTwistDetector.reset()
                }
                needAccelerometer = (currentState.selectedGesture == GestureType.DOUBLE_CHOP) || currentState.isRecordingCsv
            }

            if (targetAdapter == null) {
                _state.update { current ->
                    if (current.sensorListenersActive) current.copy(sensorListenersActive = false) else current
                }
                return
            }

            if (shouldListen) {
                val sub =
                    targetAdapter.updateSensorSubscriptions(
                        needAccelerometer = needAccelerometer,
                        needGyroscope = needGyroscope,
                    )
                _state.update { current ->
                    if (current.sensorListenersActive != sub.anyActive) {
                        current.copy(sensorListenersActive = sub.anyActive)
                    } else {
                        current
                    }
                }
            } else {
                targetAdapter.updateSensorSubscriptions(
                    needAccelerometer = false,
                    needGyroscope = false,
                )
                _state.update { current ->
                    if (current.sensorListenersActive) {
                        current.copy(sensorListenersActive = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun onAccelerometerSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) {
        var shouldSyncSubscriptions = false
        val triggeredGesture: GestureType? =
            synchronized(lock) {
                if (isPaused()) {
                    return@synchronized null
                }
                val currentState = _state.value
                if (currentState.isRecordingCsv) {
                    traceRecorder.onAccelSample(x, y, z, timestampNs)
                    val count = traceRecorder.sampleCount()
                    val stillRecording = traceRecorder.isRecording
                    if (!stillRecording) {
                        shouldSyncSubscriptions = true
                    }
                    if (currentState.recordedSampleCount != count || currentState.isRecordingCsv != stillRecording) {
                        _state.update { current ->
                            current.copy(
                                isRecordingCsv = stillRecording,
                                recordedSampleCount = count,
                            )
                        }
                    }
                }

                if (currentState.selectedGesture == GestureType.DOUBLE_CHOP) {
                    val triggered = doubleChopDetector.onSample(x, y, z, timestampNs)
                    if (currentState.isPracticeMode) {
                        _livePracticeReading.value = doubleChopDetector.lastLinearMagnitude
                    }
                    if (triggered) GestureType.DOUBLE_CHOP else null
                } else {
                    null
                }
            }

        if (shouldSyncSubscriptions) {
            syncSensorSubscriptions()
        }
        if (triggeredGesture != null) {
            handleDetectedGesture(triggeredGesture)
        }
    }

    fun onGyroscopeSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) {
        var shouldSyncSubscriptions = false
        val triggeredGesture: GestureType? =
            synchronized(lock) {
                if (isPaused()) {
                    return@synchronized null
                }
                val currentState = _state.value
                if (currentState.isRecordingCsv) {
                    traceRecorder.onGyroSample(x, y, z, timestampNs)
                    val count = traceRecorder.sampleCount()
                    val stillRecording = traceRecorder.isRecording
                    if (!stillRecording) {
                        shouldSyncSubscriptions = true
                    }
                    if (currentState.recordedSampleCount != count || currentState.isRecordingCsv != stillRecording) {
                        _state.update { current ->
                            current.copy(
                                isRecordingCsv = stillRecording,
                                recordedSampleCount = count,
                            )
                        }
                    }
                }

                if (currentState.selectedGesture == GestureType.DOUBLE_CHOP) {
                    doubleChopDetector.onGyroSample(x, y, z, timestampNs)
                    null
                } else if (currentState.selectedGesture == GestureType.DOUBLE_WRIST_TWIST) {
                    if (currentState.isPracticeMode) {
                        _livePracticeReading.value = abs(y)
                    }
                    val triggered = wristTwistDetector.onSample(x, y, z, timestampNs)
                    if (triggered) GestureType.DOUBLE_WRIST_TWIST else null
                } else {
                    null
                }
            }

        if (shouldSyncSubscriptions) {
            syncSensorSubscriptions()
        }
        if (triggeredGesture != null) {
            handleDetectedGesture(triggeredGesture)
        }
    }

    private fun handleDetectedGesture(gesture: GestureType) {
        val nowElapsedMs = elapsedRealtimeMs()
        val currentAdapter: MotionHardwareAdapter?
        val isPractice: Boolean

        synchronized(lock) {
            if (isPaused()) {
                DiagnosticsLogger.warn(TAG, "Gesture $gesture blocked: session paused")
                doubleChopDetector.reset()
                wristTwistDetector.reset()
                return
            }
            val inCooldown =
                lastOverlayLaunchElapsedMs > 0L &&
                    (nowElapsedMs - lastOverlayLaunchElapsedMs < OVERLAY_LAUNCH_COOLDOWN_MS)
            val isOverlayVisible = _state.value.isOverlayVisible

            if (isOverlayVisible || inCooldown) {
                DiagnosticsLogger.warn(
                    TAG,
                    "Gesture $gesture blocked: isOverlayVisible=$isOverlayVisible, inCooldown=$inCooldown",
                )
                doubleChopDetector.reset()
                wristTwistDetector.reset()
                return
            }

            currentAdapter = hardwareAdapter
            isPractice = _state.value.isPracticeMode
        }

        val callState = currentAdapter?.currentCallAudioState() ?: CallAudioState.NORMAL
        if (callState == CallAudioState.IN_CALL_OR_RINGING) {
            DiagnosticsLogger.warn(TAG, "Gesture $gesture blocked: call active or ringing")
            return
        }

        DiagnosticsLogger.info(TAG, "Gesture triggered: $gesture")

        if (isPractice) {
            val peak: Float
            val unit: String
            val count: Int
            val nowMs = currentTimeMillis()
            synchronized(lock) {
                practiceTriggerCounter++
                count = practiceTriggerCounter
                peak = _livePracticeReading.value
                unit = if (gesture == GestureType.DOUBLE_CHOP) "m/s²" else "rad/s"
                val event =
                    PracticeTriggerEvent(
                        gesture = gesture,
                        peakValue = peak,
                        unit = unit,
                        triggerCount = count,
                        timestampMs = nowMs,
                    )
                _state.update { current ->
                    current.copy(lastPracticeTrigger = event)
                }
            }
            currentAdapter?.performTriggerHaptic()
            return
        }

        synchronized(lock) {
            lastOverlayLaunchElapsedMs = nowElapsedMs
        }
        currentAdapter?.performTriggerHaptic()
        currentAdapter?.launchOverlay()
    }

    fun setOverlayVisible(visible: Boolean) {
        synchronized(lock) {
            _state.update { current ->
                if (current.isOverlayVisible != visible) {
                    current.copy(isOverlayVisible = visible)
                } else {
                    current
                }
            }
        }
    }

    fun recordManualOverlayLaunch() {
        synchronized(lock) {
            lastOverlayLaunchElapsedMs = elapsedRealtimeMs()
        }
    }

    fun setPracticeMode(enabled: Boolean) {
        synchronized(lock) {
            if (!enabled) {
                _livePracticeReading.value = 0f
            }
            _state.update { current ->
                val targetLastTrigger = if (!enabled) null else current.lastPracticeTrigger
                if (current.isPracticeMode != enabled || current.lastPracticeTrigger != targetLastTrigger) {
                    current.copy(
                        isPracticeMode = enabled,
                        lastPracticeTrigger = targetLastTrigger,
                    )
                } else {
                    current
                }
            }
        }
        syncSensorSubscriptions()
    }

    fun simulatePracticeTrigger(
        gesture: GestureType = state.value.selectedGesture,
        sensitivity: GestureSensitivity = state.value.sensitivity,
    ) {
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
        val nowMs = currentTimeMillis()
        synchronized(lock) {
            practiceTriggerCounter++
            val count = practiceTriggerCounter
            val event =
                PracticeTriggerEvent(
                    gesture = gesture,
                    peakValue = peak,
                    unit = unit,
                    triggerCount = count,
                    timestampMs = nowMs,
                )
            _state.update { current ->
                current.copy(lastPracticeTrigger = event)
            }
        }
    }

    fun startCsvRecording() {
        synchronized(lock) {
            traceRecorder.startRecording()
            _state.update { current ->
                current.copy(
                    isRecordingCsv = true,
                    recordedSampleCount = 0,
                )
            }
        }
        syncSensorSubscriptions()
    }

    suspend fun stopAndExportCsv(cacheDir: File): File? {
        synchronized(lock) {
            traceRecorder.finishRecording()
            _state.update { current ->
                current.copy(
                    isRecordingCsv = false,
                    recordedSampleCount = 0,
                )
            }
        }
        syncSensorSubscriptions()
        return withContext(ioDispatcher) {
            try {
                val exportsDir = File(cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }
                val targetFile = File(exportsDir, "chopchop_sensor_trace_${currentTimeMillis()}.csv")
                traceRecorder.writeToFile(targetFile)
                targetFile
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                synchronized(lock) {
                    if (!traceRecorder.isRecording) {
                        traceRecorder.clear()
                    }
                }
            }
        }
    }

    companion object {
        const val TAG = "MotionSession"
        const val OVERLAY_LAUNCH_COOLDOWN_MS = 1000L
        private const val EXPORTS_DIR_NAME = "exports"

        val default: MotionSession = MotionSession()
    }
}
