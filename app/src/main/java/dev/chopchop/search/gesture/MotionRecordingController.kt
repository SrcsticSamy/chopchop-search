package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

internal data class RecordingSnapshot(
    val isRecording: Boolean,
    val sampleCount: Int,
    val stoppedByLimit: Boolean,
)

/**
 * Coordinates CSV sensor trace recording and practice-mode trigger event creation.
 * Callers must hold the owning session lock when invoking mutable state methods,
 * except [exportCsv], which performs I/O on [ioDispatcher] and clears via [onClear].
 */
internal class MotionRecordingController(
    private val traceRecorder: SensorTraceRecorder = SensorTraceRecorder(),
) {
    private var practiceTriggerCounter: Int = 0

    val isRecording: Boolean
        get() = traceRecorder.isRecording

    fun startRecording() {
        traceRecorder.startRecording()
    }

    fun finishRecording() {
        traceRecorder.finishRecording()
    }

    fun recordAccelSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ): RecordingSnapshot {
        traceRecorder.onAccelSample(x, y, z, timestampNs)
        return snapshot()
    }

    fun recordGyroSample(
        x: Float,
        y: Float,
        z: Float,
        timestampNs: Long,
    ): RecordingSnapshot {
        traceRecorder.onGyroSample(x, y, z, timestampNs)
        return snapshot()
    }

    private fun snapshot(): RecordingSnapshot {
        val count = traceRecorder.sampleCount()
        val stillRecording = traceRecorder.isRecording
        return RecordingSnapshot(
            isRecording = stillRecording,
            sampleCount = count,
            stoppedByLimit = !stillRecording,
        )
    }

    fun nextPracticeTrigger(
        gesture: GestureType,
        peakValue: Float,
        timestampMs: Long,
    ): PracticeTriggerEvent {
        practiceTriggerCounter++
        return PracticeTriggerEvent(
            gesture = gesture,
            peakValue = peakValue,
            unit = unitFor(gesture),
            triggerCount = practiceTriggerCounter,
            timestampMs = timestampMs,
        )
    }

    fun simulatedPeak(
        gesture: GestureType,
        sensitivity: GestureSensitivity,
    ): Float =
        when (gesture) {
            GestureType.DOUBLE_CHOP -> sensitivity.thresholdMS2 + SIMULATED_CHOP_HEADROOM_MS2
            GestureType.DOUBLE_WRIST_TWIST -> sensitivity.thresholdRadS + SIMULATED_TWIST_HEADROOM_RAD_S
        }

    suspend fun exportCsv(
        cacheDir: File,
        ioDispatcher: CoroutineDispatcher,
        timestampMs: Long,
        onClear: () -> Unit,
    ): File? =
        withContext(ioDispatcher) {
            try {
                val exportsDir = File(cacheDir, EXPORTS_DIR_NAME).apply { mkdirs() }
                val targetFile = File(exportsDir, "chopchop_sensor_trace_$timestampMs.csv")
                traceRecorder.writeToFile(targetFile)
                targetFile
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                onClear()
            }
        }

    fun clearIfIdle() {
        if (!traceRecorder.isRecording) {
            traceRecorder.clear()
        }
    }

    private fun unitFor(gesture: GestureType): String =
        when (gesture) {
            GestureType.DOUBLE_CHOP -> UNIT_ACCEL
            GestureType.DOUBLE_WRIST_TWIST -> UNIT_GYRO
        }

    companion object {
        private const val EXPORTS_DIR_NAME = "exports"
        private const val UNIT_ACCEL = "m/s²"
        private const val UNIT_GYRO = "rad/s"
        private const val SIMULATED_CHOP_HEADROOM_MS2 = 2.5f
        private const val SIMULATED_TWIST_HEADROOM_RAD_S = 1.2f
    }
}
