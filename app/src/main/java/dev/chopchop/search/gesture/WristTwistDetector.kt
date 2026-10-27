package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.hypot

/**
 * State machine detector for Motorola-style double wrist-twist gestures.
 *
 * Symmetrical bidirectional roll detector:
 * - Requires both high peak angular velocity (rad/s) and minimum integrated rotation angle (rad).
 * - Distinguishes deliberate wrist twists from brief micro-twitches or incidental handling.
 */
class WristTwistDetector(
    var sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
) {
    private var onTwistDetectedCallback: (() -> Unit)? = null

    constructor(
        thresholdRadS: Float,
        onTwistDetected: (() -> Unit)? = null,
    ) : this(
        sensitivity =
            when {
                thresholdRadS <= 5.5f -> GestureSensitivity.HIGH
                thresholdRadS <= 7.5f -> GestureSensitivity.MEDIUM
                else -> GestureSensitivity.LOW
            },
    ) {
        this.onTwistDetectedCallback = onTwistDetected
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

    private var restStartTimeNs: Long? = null
    private var lastSampleTimestampNs: Long? = null
    private var currentStrokeAngleRad: Float = 0f
    private var lastTriggerTimestampNs: Long? = null

    val currentState: State
        get() = state

    fun getPeakThreshold(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 8.5f
            GestureSensitivity.MEDIUM -> 6.5f
            GestureSensitivity.HIGH -> 4.8f
        }

    fun getMinTwistAngleRad(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 0.60f
            GestureSensitivity.MEDIUM -> 0.45f
            GestureSensitivity.HIGH -> 0.32f
        }

    fun onSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ): Boolean = onSensorChanged(gyroX, gyroY, gyroZ, timestampNs)

    fun onSensorChanged(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ): Boolean {
        val lastTrigger = lastTriggerTimestampNs
        if (lastTrigger != null && timestampNs - lastTrigger < COOLDOWN_NS) return false

        val dtSec =
            if (lastSampleTimestampNs != null && timestampNs > lastSampleTimestampNs!!) {
                ((timestampNs - lastSampleTimestampNs!!) / 1_000_000_000f).coerceIn(0.005f, 0.060f)
            } else {
                0.040f
            }
        lastSampleTimestampNs = timestampNs

        val peakThreshold = getPeakThreshold(sensitivity)
        val minTwistAngleRad = getMinTwistAngleRad(sensitivity)
        val returnThreshold = peakThreshold * RETURN_RATIO

        val pitchYawMag = hypot(gyroX.toDouble(), gyroZ.toDouble()).toFloat()
        val isAxialRollDominant = abs(gyroY) >= pitchYawMag * AXIAL_ROLL_MIN_RATIO

        when (state) {
            State.IDLE -> {
                if (abs(gyroY) >= peakThreshold && isAxialRollDominant) {
                    twistSign = if (gyroY >= 0f) 1f else -1f
                    firstPeakTimestampNs = timestampNs
                    firstPeakMag = abs(gyroY)
                    currentStrokeAngleRad = abs(gyroY) * dtSec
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
                        restStartTimeNs = null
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

                val totalAngularSpeed =
                    kotlin.math
                        .sqrt(
                            (gyroX * gyroX + gyroY * gyroY + gyroZ * gyroZ).toDouble(),
                        ).toFloat()

                if (totalAngularSpeed < REST_GYRO_MAX) {
                    if (restStartTimeNs == null) {
                        restStartTimeNs = timestampNs
                    } else if (timestampNs - restStartTimeNs!! > REST_RESET_DURATION_NS) {
                        reset()
                        return false
                    }
                } else {
                    restStartTimeNs = null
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
                    if (currentStrokeAngleRad >= minTwistAngleRad * 0.85f) {
                        reset()
                        lastTriggerTimestampNs = timestampNs
                        onTwistDetectedCallback?.invoke()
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
        restStartTimeNs = null
        lastSampleTimestampNs = null
        currentStrokeAngleRad = 0f
    }

    companion object {
        const val AXIAL_ROLL_MIN_RATIO = 1.15f
        const val RETURN_RATIO = 0.55f
        const val COOLDOWN_NS = 1_500_000_000L
        const val SECOND_TWIST_RATIO = 0.90f

        const val MAX_FIRST_RETURN_WAIT_NS = 320_000_000L
        const val MAX_RETURN_TO_SECOND_TWIST_NS = 380_000_000L
        const val MAX_RETURN_WAIT_NS = 320_000_000L
        const val MIN_GAP_BETWEEN_PEAKS_NS = 120_000_000L

        const val REST_GYRO_MAX = 0.8f
        const val REST_RESET_DURATION_NS = 150_000_000L
    }
}
