package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs

/**
 * State machine detector for Motorola-style double wrist-twist gestures.
 *
 * Symmetrical bidirectional roll detector:
 * - Requires both high peak angular velocity (rad/s) and minimum integrated rotation angle (rad).
 * - Distinguishes deliberate wrist twists from brief micro-twitches or incidental handling.
 */
internal class WristTwistDetector(
    sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
) {
    @Volatile
    var sensitivity: GestureSensitivity = sensitivity
        set(value) {
            field = value
            updateCachedThresholds(value)
        }

    private var peakThreshold: Float = 0f
    private var returnThreshold: Float = 0f
    private var minTwistAngleRad: Float = 0f

    init {
        updateCachedThresholds(sensitivity)
    }

    private fun updateCachedThresholds(sens: GestureSensitivity) {
        val peak = getPeakThreshold(sens)
        peakThreshold = peak
        returnThreshold = peak * RETURN_RATIO
        minTwistAngleRad = getMinTwistAngleRad(sens)
    }

    enum class State {
        IDLE,
        WAIT_FOR_FIRST_RETURN,
        WAIT_FOR_SECOND_TWIST,
        WAIT_FOR_SECOND_RETURN,
    }

    private var state = State.IDLE

    private var twistSign = 0f
    private var firstPeakTimestampNs = 0L
    private var firstPeakMag = 0f

    private var firstReturnTimestampNs = 0L
    private var secondPeakTimestampNs = 0L
    private var secondPeakMag = 0f

    private var hasRestStartTime = false
    private var restStartTimeNs = 0L
    private var hasLastSample = false
    private var lastSampleTimestampNs = 0L
    private var currentStrokeAngleRad: Float = 0f

    val currentState: State
        get() = state

    fun getPeakThreshold(sensitivity: GestureSensitivity): Float = sensitivity.thresholdRadS

    fun getMinTwistAngleRad(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> MIN_TWIST_ANGLE_LOW_RAD
            GestureSensitivity.MEDIUM -> MIN_TWIST_ANGLE_MEDIUM_RAD
            GestureSensitivity.HIGH -> MIN_TWIST_ANGLE_HIGH_RAD
        }

    fun onSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ): Boolean {
        val absGyroY = abs(gyroY)
        if (state == State.IDLE && absGyroY < peakThreshold) {
            lastSampleTimestampNs = timestampNs
            hasLastSample = true
            return false
        }

        val dtSec =
            if (hasLastSample && timestampNs > lastSampleTimestampNs) {
                ((timestampNs - lastSampleTimestampNs) / NANOS_PER_SECOND).coerceIn(MIN_DT_SEC, MAX_DT_SEC)
            } else {
                DEFAULT_DT_SEC
            }
        lastSampleTimestampNs = timestampNs
        hasLastSample = true

        val pitchYawSq = gyroX * gyroX + gyroZ * gyroZ
        val isAxialRollDominant = (gyroY * gyroY) >= pitchYawSq * AXIAL_ROLL_MIN_RATIO_SQ

        when (state) {
            State.IDLE -> {
                if (isAxialRollDominant) {
                    twistSign = if (gyroY >= 0f) 1f else -1f
                    firstPeakTimestampNs = timestampNs
                    firstPeakMag = absGyroY
                    currentStrokeAngleRad = absGyroY * dtSec
                    state = State.WAIT_FOR_FIRST_RETURN
                }
            }

            State.WAIT_FOR_FIRST_RETURN -> {
                val elapsedSincePeak = timestampNs - firstPeakTimestampNs
                if (elapsedSincePeak > MAX_FIRST_RETURN_WAIT_NS) {
                    reset()
                    return false
                }

                val signedGyro = gyroY * twistSign
                if (signedGyro > 0f && isAxialRollDominant) {
                    currentStrokeAngleRad += signedGyro * dtSec
                    if (signedGyro > firstPeakMag) {
                        firstPeakMag = signedGyro
                    }
                } else if (signedGyro <= -returnThreshold && isAxialRollDominant) {
                    if (currentStrokeAngleRad >= minTwistAngleRad) {
                        firstReturnTimestampNs = timestampNs
                        hasRestStartTime = false
                        restStartTimeNs = 0L
                        state = State.WAIT_FOR_SECOND_TWIST
                    } else {
                        reset()
                    }
                }
            }

            State.WAIT_FOR_SECOND_TWIST -> {
                val elapsedSinceReturn = timestampNs - firstReturnTimestampNs
                if (elapsedSinceReturn > MAX_RETURN_TO_SECOND_TWIST_NS) {
                    reset()
                    return false
                }

                if (absGyroY < STILLNESS_MAX_RAD_S) {
                    if (!hasRestStartTime) {
                        hasRestStartTime = true
                        restStartTimeNs = timestampNs
                    } else if (timestampNs - restStartTimeNs > REST_RESET_DURATION_NS) {
                        reset()
                        return false
                    }
                } else {
                    hasRestStartTime = false
                    restStartTimeNs = 0L
                }

                val elapsedFromFirstPeak = timestampNs - firstPeakTimestampNs
                val signedGyro = gyroY * twistSign
                val requiredSecondPeak = peakThreshold * SECOND_TWIST_RATIO

                if (signedGyro >= requiredSecondPeak && isAxialRollDominant && elapsedFromFirstPeak >= MIN_GAP_BETWEEN_PEAKS_NS) {
                    secondPeakTimestampNs = timestampNs
                    secondPeakMag = signedGyro
                    currentStrokeAngleRad = signedGyro * dtSec
                    state = State.WAIT_FOR_SECOND_RETURN
                }
            }

            State.WAIT_FOR_SECOND_RETURN -> {
                val elapsedSinceSecondPeak = timestampNs - secondPeakTimestampNs
                if (elapsedSinceSecondPeak > MAX_RETURN_WAIT_NS) {
                    reset()
                    return false
                }

                val signedGyro = gyroY * twistSign
                if (signedGyro > 0f && isAxialRollDominant) {
                    currentStrokeAngleRad += signedGyro * dtSec
                    if (signedGyro > secondPeakMag) {
                        secondPeakMag = signedGyro
                    }
                } else if (signedGyro <= -returnThreshold && isAxialRollDominant) {
                    if (currentStrokeAngleRad >= minTwistAngleRad * SECOND_RETURN_ANGLE_RATIO) {
                        reset()
                        return true
                    } else {
                        reset()
                    }
                }
            }
        }

        return false
    }

    fun reset() {
        state = State.IDLE
        twistSign = 0f
        firstPeakTimestampNs = 0L
        firstPeakMag = 0f
        firstReturnTimestampNs = 0L
        secondPeakTimestampNs = 0L
        secondPeakMag = 0f
        hasRestStartTime = false
        restStartTimeNs = 0L
        hasLastSample = false
        lastSampleTimestampNs = 0L
        currentStrokeAngleRad = 0f
    }

    companion object {
        const val AXIAL_ROLL_MIN_RATIO = 1.15f
        const val AXIAL_ROLL_MIN_RATIO_SQ = AXIAL_ROLL_MIN_RATIO * AXIAL_ROLL_MIN_RATIO
        const val RETURN_RATIO = 0.55f
        const val SECOND_TWIST_RATIO = 0.90f

        const val MAX_FIRST_RETURN_WAIT_NS = 320_000_000L
        const val MAX_RETURN_TO_SECOND_TWIST_NS = 380_000_000L
        const val MAX_RETURN_WAIT_NS = 320_000_000L
        const val MIN_GAP_BETWEEN_PEAKS_NS = 120_000_000L

        const val STILLNESS_MAX_RAD_S = 0.8f
        const val REST_RESET_DURATION_NS = 150_000_000L

        private const val NANOS_PER_SECOND = 1_000_000_000f
        private const val MIN_DT_SEC = 0.005f
        private const val MAX_DT_SEC = 0.060f
        private const val DEFAULT_DT_SEC = 0.020f
        private const val MIN_TWIST_ANGLE_LOW_RAD = 0.60f
        private const val MIN_TWIST_ANGLE_MEDIUM_RAD = 0.45f
        private const val MIN_TWIST_ANGLE_HIGH_RAD = 0.32f
        private const val SECOND_RETURN_ANGLE_RATIO = 0.85f
    }
}
