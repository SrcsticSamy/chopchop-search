package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType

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
