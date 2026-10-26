package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.sqrt

/**
 * Pure Kotlin digital signal processing (DSP) classifier for physical "Double Chop" motions.
 *
 * FE Analogy:
 * Think of this detector as a stateful, debounced custom gesture hook (e.g., `useDoubleChopGesture`)
 * or an RxJS buffered stream pipe `scan()` over 50Hz sensor frames. Just as a double-click / double-tap
 * listener in UI programming transitions from `IDLE -> FIRST_DOWN -> UP_VALLEY -> SECOND_DOWN` with
 * strict timing windows to reject dragging or resting fingers, this classifier processes acceleration vectors
 * through a 3-state Peak-Valley-Peak finite state machine before emitting a trigger event.
 */
class DoubleChopDetector(
    sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    private val cooldownNs: Long = DEFAULT_COOLDOWN_NS,
) {
    var sensitivity: GestureSensitivity = sensitivity
        set(value) {
            field = value
            reset()
        }

    private var state: State = State.IDLE
    private var firstPeakTimestampNs: Long = 0L
    private var lastTriggerTimestampNs: Long? = null

    /**
     * Processes a single 3-axis accelerometer sample.
     *
     * @param accelX Acceleration along X-axis in m/s²
     * @param accelY Acceleration along Y-axis in m/s²
     * @param accelZ Acceleration along Z-axis in m/s²
     * @param timestampNs Hardware sensor timestamp in nanoseconds
     * @return `true` if this sample completes a confirmed double-chop gesture, `false` otherwise
     */
    fun onSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
    ): Boolean {
        // Cooldown guard: silence triggers within cooldownNs of last successful trigger
        val lastTrigger = lastTriggerTimestampNs
        if (lastTrigger != null && timestampNs - lastTrigger < cooldownNs) {
            return false
        }

        val magnitude = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
        val peakThreshold = sensitivity.thresholdValue
        val valleyThreshold = peakThreshold * VALLEY_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        return when (state) {
            State.IDLE -> {
                if (magnitude >= peakThreshold) {
                    firstPeakTimestampNs = timestampNs
                    state = State.WAIT_FOR_VALLEY
                }
                false
            }

            State.WAIT_FOR_VALLEY -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                if (elapsedNs > maxGapNs) {
                    reset()
                    false
                } else {
                    if (magnitude <= valleyThreshold) {
                        state = State.WAIT_FOR_SECOND_PEAK
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_PEAK -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                if (elapsedNs > maxGapNs) {
                    if (magnitude >= peakThreshold) {
                        firstPeakTimestampNs = timestampNs
                        state = State.WAIT_FOR_VALLEY
                    } else {
                        reset()
                    }
                    false
                } else if (magnitude >= peakThreshold) {
                    if (elapsedNs >= minGapNs) {
                        lastTriggerTimestampNs = timestampNs
                        reset()
                        true
                    } else {
                        // Premature bounce before minGapNs: re-wait for valley
                        state = State.WAIT_FOR_VALLEY
                        false
                    }
                } else {
                    false
                }
            }
        }
    }

    /**
     * Resets the stroke detection state back to IDLE.
     * Preserves cooldown state so rapid shaking cannot bypass cooldown.
     */
    fun reset() {
        state = State.IDLE
        firstPeakTimestampNs = 0L
    }

    /**
     * Resets both stroke detection and cooldown state.
     */
    fun resetAll() {
        reset()
        lastTriggerTimestampNs = null
    }

    private fun getTimingWindow(sensitivity: GestureSensitivity): Pair<Long, Long> =
        when (sensitivity) {
            GestureSensitivity.LOW -> Pair(200_000_000L, 500_000_000L)
            GestureSensitivity.MEDIUM -> Pair(200_000_000L, 550_000_000L)
            GestureSensitivity.HIGH -> Pair(180_000_000L, 600_000_000L)
        }

    private enum class State {
        IDLE,
        WAIT_FOR_VALLEY,
        WAIT_FOR_SECOND_PEAK,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val VALLEY_RATIO: Float = 0.60f
    }
}
