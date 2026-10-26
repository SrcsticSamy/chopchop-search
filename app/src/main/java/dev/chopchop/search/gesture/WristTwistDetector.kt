package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin digital signal processing (DSP) classifier for physical "Double Wrist Twist" motions.
 *
 * FE Analogy:
 * Think of this detector as a multi-stage gesture recognizer for an axial rotary knob or doorknob
 * flick interaction. Just as a double-click requires two complete down-and-up cycles, a double wrist twist
 * requires two outward flicks and return rotations along the device's longitudinal Y-axis.
 *
 * Detection Flow (4-Phase Rotary State Machine):
 * 1. Twist 1 Outward: High angular velocity along the phone's longitudinal Y-axis exceeds [peakThreshold] (`State.IDLE`).
 * 2. Return 1 Inward: Hand reverses rotation (`signedGyro <= -returnThreshold`) back toward the user (`State.WAIT_FOR_FIRST_RETURN`).
 * 3. Twist 2 Outward: Second outward rotary flick in the initial direction exceeds `peakThreshold * SECOND_TWIST_RATIO` (`State.WAIT_FOR_SECOND_TWIST`).
 * 4. Return 2 Inward: Second inward return completes (`signedGyro <= -returnThreshold`), leaving the screen facing the user (`State.WAIT_FOR_SECOND_RETURN`).
 *
 * Anti-False-Positive Protections:
 * - Axial Y-Roll Dominance: Requires `abs(gyroY) >= pitchYawMag * AXIAL_ROLL_MIN_RATIO`, rejecting knife chops and pitching swings.
 * - Symmetrical Return Requirement: A single out-and-back twist stops after Phase 2 and never triggers Phase 3/4.
 * - Rest Pause Reset: Any 90ms stillness pause (`abs(gyroY) < 1.0 rad/s`) between strokes resets to `IDLE`.
 * - Cooldown Guard: Enforces 1.5s silence after a confirmed trigger to prevent multi-launches.
 */
class WristTwistDetector(
    sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    private val cooldownNs: Long = DEFAULT_COOLDOWN_NS,
) {
    @Volatile
    var sensitivity: GestureSensitivity = sensitivity
        set(value) {
            field = value
            reset()
        }

    private var state: State = State.IDLE
    private var twistSign: Float = 1f
    private var firstPeakTimestampNs: Long = 0L
    private var firstPeakMag: Float = 0f
    private var firstReturnTimestampNs: Long = 0L
    private var quietSinceTimestampNs: Long? = null
    private var secondPeakTimestampNs: Long = 0L
    private var secondPeakMag: Float = 0f
    private var lastTriggerTimestampNs: Long? = null

    /**
     * Processes a single 3-axis gyroscope sample in rad/s.
     *
     * @param gyroX Angular velocity around X-axis (pitch) in rad/s
     * @param gyroY Angular velocity around Y-axis (axial roll) in rad/s
     * @param gyroZ Angular velocity around Z-axis (yaw) in rad/s
     * @param timestampNs Hardware sensor timestamp in nanoseconds
     * @return `true` if this sample completes a confirmed double wrist twist gesture, `false` otherwise
     */
    fun onSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ): Boolean {
        // Cooldown guard: silence triggers within cooldownNs of last successful trigger
        val lastTrigger = lastTriggerTimestampNs
        if (lastTrigger != null && timestampNs - lastTrigger < cooldownNs) {
            return false
        }

        val pitchYawMag = sqrt(gyroX * gyroX + gyroZ * gyroZ)
        val isAxialRollDominant = abs(gyroY) >= pitchYawMag * AXIAL_ROLL_MIN_RATIO

        val peakThreshold = getPeakThreshold(sensitivity)
        val returnThreshold = peakThreshold * RETURN_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        return when (state) {
            State.IDLE -> {
                if (abs(gyroY) >= peakThreshold && isAxialRollDominant) {
                    twistSign = if (gyroY >= 0f) 1f else -1f
                    firstPeakTimestampNs = timestampNs
                    firstPeakMag = abs(gyroY)
                    state = State.WAIT_FOR_FIRST_RETURN
                }
                false
            }

            State.WAIT_FOR_FIRST_RETURN -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                if (elapsedNs > MAX_FIRST_RETURN_WAIT_NS) {
                    reset()
                    false
                } else {
                    val signedGyro = gyroY * twistSign
                    if (signedGyro > firstPeakMag && isAxialRollDominant) {
                        firstPeakMag = signedGyro
                        firstPeakTimestampNs = timestampNs
                    } else if (signedGyro <= -returnThreshold && isAxialRollDominant) {
                        firstReturnTimestampNs = timestampNs
                        quietSinceTimestampNs = null
                        state = State.WAIT_FOR_SECOND_TWIST
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_TWIST -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                val sinceFirstReturnNs = timestampNs - firstReturnTimestampNs
                if (sinceFirstReturnNs > MAX_RETURN_TO_SECOND_TWIST_NS || elapsedNs > maxGapNs) {
                    reset()
                    false
                } else {
                    // Dead-stop / rest reset: if wrist rotation stops still for 90ms, cancel armed double-twist
                    if (abs(gyroY) < REST_GYRO_MAX) {
                        val quietStart = quietSinceTimestampNs ?: timestampNs.also { quietSinceTimestampNs = it }
                        if (timestampNs - quietStart >= REST_RESET_DURATION_NS) {
                            reset()
                            return false
                        }
                    } else {
                        quietSinceTimestampNs = null
                    }

                    val signedGyro = gyroY * twistSign
                    if (signedGyro >= peakThreshold * SECOND_TWIST_RATIO &&
                        isAxialRollDominant &&
                        elapsedNs >= minGapNs
                    ) {
                        secondPeakTimestampNs = timestampNs
                        secondPeakMag = signedGyro
                        state = State.WAIT_FOR_SECOND_RETURN
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_RETURN -> {
                val sinceSecondPeakNs = timestampNs - secondPeakTimestampNs
                if (sinceSecondPeakNs > MAX_RETURN_WAIT_NS) {
                    reset()
                    false
                } else {
                    val signedGyro = gyroY * twistSign
                    if (signedGyro > secondPeakMag && isAxialRollDominant) {
                        secondPeakMag = signedGyro
                        secondPeakTimestampNs = timestampNs
                        false
                    } else if (signedGyro <= -returnThreshold && isAxialRollDominant) {
                        lastTriggerTimestampNs = timestampNs
                        reset()
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }

    /**
     * Resets stroke detection state back to IDLE.
     * Preserves cooldown baseline.
     */
    fun reset() {
        state = State.IDLE
        twistSign = 1f
        firstPeakTimestampNs = 0L
        firstPeakMag = 0f
        firstReturnTimestampNs = 0L
        quietSinceTimestampNs = null
        secondPeakTimestampNs = 0L
        secondPeakMag = 0f
    }

    /**
     * Resets stroke detection and clears cooldown timestamp.
     */
    fun resetAll() {
        reset()
        lastTriggerTimestampNs = null
    }

    private fun getPeakThreshold(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 7.0f
            GestureSensitivity.MEDIUM -> 5.0f
            GestureSensitivity.HIGH -> 3.5f
        }

    private fun getTimingWindow(sensitivity: GestureSensitivity): Pair<Long, Long> =
        when (sensitivity) {
            GestureSensitivity.LOW -> Pair(105_000_000L, 480_000_000L)
            GestureSensitivity.MEDIUM -> Pair(95_000_000L, 520_000_000L)
            GestureSensitivity.HIGH -> Pair(85_000_000L, 560_000_000L)
        }

    private enum class State {
        IDLE,
        WAIT_FOR_FIRST_RETURN,
        WAIT_FOR_SECOND_TWIST,
        WAIT_FOR_SECOND_RETURN,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val AXIAL_ROLL_MIN_RATIO: Float = 0.90f
        const val RETURN_RATIO: Float = 0.45f
        const val SECOND_TWIST_RATIO: Float = 0.85f
        const val MAX_FIRST_RETURN_WAIT_NS: Long = 260_000_000L
        const val MAX_RETURN_TO_SECOND_TWIST_NS: Long = 260_000_000L
        const val REST_GYRO_MAX: Float = 1.0f
        const val REST_RESET_DURATION_NS: Long = 90_000_000L
        const val MAX_RETURN_WAIT_NS: Long = 260_000_000L
    }
}
