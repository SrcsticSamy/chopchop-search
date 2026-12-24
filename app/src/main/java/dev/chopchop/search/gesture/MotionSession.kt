package dev.chopchop.search.gesture

import android.os.SystemClock
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import kotlin.math.abs

class MotionSession(
    hardware: MotionHardwareAdapter? = null,
    private val elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
    private val nowEpochMsProvider: () -> Long = currentTimeMillis,
    coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(MotionSessionState())
    val state: StateFlow<MotionSessionState> = _state.asStateFlow()

    private val _livePracticeReading = MutableStateFlow(0f)
    val livePracticeReading: StateFlow<Float> = _livePracticeReading.asStateFlow()

    private val subscriptionLock = Any()
    private val lock = Any()
    private val doubleChopDetector = DoubleChopDetector()
    private val wristTwistDetector = WristTwistDetector()
    private val recordingController = MotionRecordingController()
    private val pauseController =
        MotionPauseController(nowEpochMsProvider, coroutineScope, lock, ::syncSensorSubscriptions)

    val pausedUntilEpochMs: StateFlow<Long> = pauseController.pausedUntilEpochMs

    @Volatile
    private var selectedGestureFast: GestureType = GestureType.DOUBLE_CHOP

    @Volatile
    private var isPracticeModeFast: Boolean = false

    @Volatile
    private var isRecordingCsvFast: Boolean = false

    private var hardwareAdapter: MotionHardwareAdapter? = null
    private var isInteractive: Boolean = false
    private var isKeyguardLocked: Boolean = false
    private var lastOverlayLaunchElapsedMs: Long = 0L

    init {
        if (hardware != null) {
            attachHardware(hardware, isInteractive = true, isKeyguardLocked = false)
        }
    }

    fun isPaused(): Boolean = pauseController.isPaused()

    fun isPaused(nowEpochMs: Long): Boolean = pauseController.isPaused(nowEpochMs)

    fun pauseUntil(untilEpochMs: Long) {
        pauseController.pauseUntil(untilEpochMs)
        syncSensorSubscriptions()
    }

    fun resume() {
        pauseController.resume()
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
            _state.update { it.copy(isServiceRunning = true, serviceStartTimeMs = nowEpochMsProvider()) }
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
                current.copy(isServiceRunning = true, serviceStartTimeMs = startTime)
            }
        }
        syncSensorSubscriptions()
    }

    fun detachHardware(adapter: MotionHardwareAdapter? = null) {
        synchronized(subscriptionLock) {
            val oldAdapter: MotionHardwareAdapter?
            synchronized(lock) {
                if (adapter != null && hardwareAdapter !== adapter) return
                oldAdapter = hardwareAdapter
                hardwareAdapter = null
                resetDetectorsLocked()
                _state.update {
                    it.copy(isServiceRunning = false, sensorListenersActive = false, serviceStartTimeMs = 0L)
                }
            }
            oldAdapter?.updateSensorSubscriptions(needAccelerometer = false, needGyroscope = false)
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
            if (doubleChopDetector.sensitivity != sensitivity) doubleChopDetector.sensitivity = sensitivity
            if (wristTwistDetector.sensitivity != sensitivity) wristTwistDetector.sensitivity = sensitivity
            selectedGestureFast = gesture
            _state.update { current ->
                if (current.selectedGesture != gesture || current.sensitivity != sensitivity) {
                    current.copy(selectedGesture = gesture, sensitivity = sensitivity)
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
            // DOUBLE_CHOP needs gyro for 180ms axial twist lockout; DOUBLE_WRIST_TWIST and CSV both need gyro.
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
                if (!shouldListen) resetDetectorsLocked()
                needAccelerometer =
                    (currentState.selectedGesture == GestureType.DOUBLE_CHOP) ||
                    currentState.isRecordingCsv
            }

            if (targetAdapter == null) {
                updateSensorListenersActive(false)
                return
            }

            val anyActive =
                if (shouldListen) {
                    targetAdapter.updateSensorSubscriptions(needAccelerometer, needGyroscope).anyActive
                } else {
                    targetAdapter.updateSensorSubscriptions(needAccelerometer = false, needGyroscope = false)
                    false
                }
            updateSensorListenersActive(anyActive)
        }
    }

    private fun updateSensorListenersActive(active: Boolean) {
        _state.update { current ->
            if (current.sensorListenersActive != active) current.copy(sensorListenersActive = active) else current
        }
    }

    private fun resetDetectorsLocked() {
        doubleChopDetector.resetAll()
        wristTwistDetector.reset()
    }

    private fun applyRecordingSnapshotLocked(snapshot: RecordingSnapshot) {
        isRecordingCsvFast = snapshot.isRecording
        _state.update { currentState ->
            if (currentState.recordedSampleCount != snapshot.sampleCount ||
                currentState.isRecordingCsv != snapshot.isRecording
            ) {
                currentState.copy(isRecordingCsv = snapshot.isRecording, recordedSampleCount = snapshot.sampleCount)
            } else {
                currentState
            }
        }
    }

    fun onAccelerometerSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) = processSensorSample(
        record = { recordingController.recordAccelSample(x, y, z, timestampNs) },
        detect = {
            if (selectedGestureFast == GestureType.DOUBLE_CHOP) {
                val practiceMode = isPracticeModeFast
                val triggered = doubleChopDetector.onSample(x, y, z, timestampNs, updateMagnitude = practiceMode)
                if (practiceMode) {
                    _livePracticeReading.value = doubleChopDetector.lastLinearMagnitude
                }
                if (triggered) GestureType.DOUBLE_CHOP else null
            } else {
                null
            }
        },
    )

    fun onGyroscopeSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ) = processSensorSample(
        record = { recordingController.recordGyroSample(x, y, z, timestampNs) },
        detect = {
            when (selectedGestureFast) {
                GestureType.DOUBLE_CHOP -> {
                    doubleChopDetector.onGyroSample(x, y, z, timestampNs)
                    null
                }
                GestureType.DOUBLE_WRIST_TWIST -> {
                    if (isPracticeModeFast) _livePracticeReading.value = abs(y)
                    if (wristTwistDetector.onSample(x, y, z, timestampNs)) GestureType.DOUBLE_WRIST_TWIST else null
                }
            }
        },
    )

    private inline fun processSensorSample(
        record: () -> RecordingSnapshot,
        detect: () -> GestureType?,
    ) {
        var shouldSyncSubscriptions = false
        val triggeredGesture: GestureType? =
            synchronized(lock) {
                if (pauseController.isPaused()) return@synchronized null
                if (isRecordingCsvFast) {
                    val snapshot = record()
                    shouldSyncSubscriptions = snapshot.stoppedByLimit
                    applyRecordingSnapshotLocked(snapshot)
                }
                detect()
            }
        if (shouldSyncSubscriptions) syncSensorSubscriptions()
        if (triggeredGesture != null) handleDetectedGesture(triggeredGesture)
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

        if (currentAdapter?.currentCallAudioState() == CallAudioState.IN_CALL_OR_RINGING) {
            DiagnosticsLogger.warn(TAG, "Gesture $gesture blocked: call active or ringing")
            return
        }

        DiagnosticsLogger.info(TAG, "Gesture triggered: $gesture")

        if (isPractice) {
            val nowMs = currentTimeMillis()
            synchronized(lock) {
                val event = recordingController.nextPracticeTrigger(gesture, _livePracticeReading.value, nowMs)
                _state.update { it.copy(lastPracticeTrigger = event) }
            }
            currentAdapter?.performTriggerHaptic()
            return
        }

        synchronized(lock) { lastOverlayLaunchElapsedMs = nowElapsedMs }
        currentAdapter?.performTriggerHaptic()
        currentAdapter?.launchOverlay()
    }

    fun setOverlayVisible(visible: Boolean) {
        synchronized(lock) {
            _state.update { current ->
                if (current.isOverlayVisible != visible) current.copy(isOverlayVisible = visible) else current
            }
        }
    }

    fun recordManualOverlayLaunch() {
        synchronized(lock) { lastOverlayLaunchElapsedMs = elapsedRealtimeMs() }
    }

    fun setPracticeMode(enabled: Boolean) {
        synchronized(lock) {
            isPracticeModeFast = enabled
            if (!enabled) _livePracticeReading.value = 0f
            _state.update { current ->
                val targetLastTrigger = if (!enabled) null else current.lastPracticeTrigger
                if (current.isPracticeMode != enabled || current.lastPracticeTrigger != targetLastTrigger) {
                    current.copy(isPracticeMode = enabled, lastPracticeTrigger = targetLastTrigger)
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
        val peak = recordingController.simulatedPeak(gesture, sensitivity)
        val nowMs = currentTimeMillis()
        synchronized(lock) {
            val event = recordingController.nextPracticeTrigger(gesture, peak, nowMs)
            _state.update { it.copy(lastPracticeTrigger = event) }
        }
    }

    fun startCsvRecording() {
        synchronized(lock) {
            isRecordingCsvFast = true
            recordingController.startRecording()
            _state.update { it.copy(isRecordingCsv = true, recordedSampleCount = 0) }
        }
        syncSensorSubscriptions()
    }

    suspend fun stopAndExportCsv(cacheDir: File): File? {
        synchronized(lock) {
            isRecordingCsvFast = false
            recordingController.finishRecording()
            _state.update { it.copy(isRecordingCsv = false, recordedSampleCount = 0) }
        }
        syncSensorSubscriptions()
        return recordingController.exportCsv(
            cacheDir = cacheDir,
            ioDispatcher = ioDispatcher,
            timestampMs = currentTimeMillis(),
            onClear = { synchronized(lock) { recordingController.clearIfIdle() } },
        )
    }

    companion object {
        const val TAG = "MotionSession"
        const val OVERLAY_LAUNCH_COOLDOWN_MS = 1000L

        val default: MotionSession = MotionSession()
    }
}
