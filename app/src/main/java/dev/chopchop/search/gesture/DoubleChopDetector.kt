package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.sqrt

/**
 * Directional peak-recoil classifier for physical "Double Chop" motions supporting hardware
 * linear acceleration and gyroscope rotation rejection.
 *
 * FE Analogy:
 * Think of this detector as a high-pass gesture stream filter combining vector projection and a
 * directional state machine (similar to a strict multi-stroke swipe or drag-and-drop recognizer).
 *
 * Key DSP Principles:
 * 1. Supports hardware Sensor.TYPE_LINEAR_ACCELERATION (gravity pre-removed via sensor fusion)
 *    with graceful fallback to low-pass gravity subtraction.
 * 2. Enforces Chop-Plane dominance (X/Y vertical motion) to reject Z-axis table drops and screen taps.
 * 3. Incorporates gyroscope angular velocity monitoring (onGyroSample) to instantly reject wrist twists
 *    and device flips without false-triggering on downward chop deceleration.
 * 4. Tracks peak maximum during Stroke 1 to prevent premature wind-up triggering on HIGH sensitivity.
 * 5. Requires signed collinear recoil and settle gates before confirming gesture completion.
 */
class DoubleChopDetector(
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
    private var firstPeakTimestampNs: Long = 0L
    private var firstPeakMag: Float = 0f
    private var secondPeakTimestampNs: Long = 0L
    private var lastTriggerTimestampNs: Long? = null
    private var lastHighRotationTimestampNs: Long? = null

    // Gravity tracking low-pass filter (used when isLinearAcceleration == false)
    private var gravityX: Float = 0f
    private var gravityY: Float = 9.81f
    private var gravityZ: Float = 0f
    private var gravityInitialized: Boolean = false

    // Chop 1 directional unit vector
    private var dirX: Float = 0f
    private var dirY: Float = 0f
    private var dirZ: Float = 0f

    /**
     * Processes a gyroscope sample in rad/s.
     * High angular velocity (e.g. wrist twists, flips) silences chop detection for [ROTATION_SUPPRESSION_NS].
     */
    fun onGyroSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ) {
        val omega = sqrt(gyroX * gyroX + gyroY * gyroY + gyroZ * gyroZ)
        if (omega >= MAX_CHOP_ANGULAR_VELOCITY_RAD_S) {
            lastHighRotationTimestampNs = timestampNs
            reset()
        }
    }

    /**
     * Processes a single 3-axis accelerometer sample.
     *
     * @param accelX Acceleration along X-axis in m/s²
     * @param accelY Acceleration along Y-axis in m/s²
     * @param accelZ Acceleration along Z-axis in m/s²
     * @param timestampNs Hardware sensor timestamp in nanoseconds
     * @param isLinearAcceleration `true` if input is already isolated dynamic linear acceleration
     * @return `true` if this sample completes a confirmed double-chop gesture, `false` otherwise
     */
    fun onSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
        isLinearAcceleration: Boolean = false,
    ): Boolean {
        // Cooldown guard: silence triggers within cooldownNs of last successful trigger
        val lastTrigger = lastTriggerTimestampNs
        if (lastTrigger != null && timestampNs - lastTrigger < cooldownNs) {
            return false
        }

        // Gyro rotation guard: silence triggers during/shortly after strong axial twists
        val lastRotation = lastHighRotationTimestampNs
        if (lastRotation != null && timestampNs - lastRotation < ROTATION_SUPPRESSION_NS) {
            return false
        }

        val linX: Float
        val linY: Float
        val linZ: Float

        if (isLinearAcceleration) {
            linX = accelX
            linY = accelY
            linZ = accelZ
        } else {
            val rawMag = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
            if (!gravityInitialized) {
                if (rawMag in GRAVITY_MIN_MAGNITUDE..GRAVITY_MAX_MAGNITUDE) {
                    gravityX = accelX
                    gravityY = accelY
                    gravityZ = accelZ
                } else {
                    gravityX = 0f
                    gravityY = 9.81f
                    gravityZ = 0f
                }
                gravityInitialized = true
            } else if (state == State.IDLE && rawMag in GRAVITY_MIN_MAGNITUDE..GRAVITY_MAX_MAGNITUDE) {
                gravityX = GRAVITY_ALPHA * gravityX + (1f - GRAVITY_ALPHA) * accelX
                gravityY = GRAVITY_ALPHA * gravityY + (1f - GRAVITY_ALPHA) * accelY
                gravityZ = GRAVITY_ALPHA * gravityZ + (1f - GRAVITY_ALPHA) * accelZ
            }
            linX = accelX - gravityX
            linY = accelY - gravityY
            linZ = accelZ - gravityZ
        }

        val linMag = sqrt(linX * linX + linY * linY + linZ * linZ)
        val chopPlaneMag = sqrt(linX * linX + linY * linY)

        val peakThreshold = sensitivity.thresholdValue
        val recoilThreshold = peakThreshold * RECOIL_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        return when (state) {
            State.IDLE -> {
                val isChopPlaneDominant = linMag > 0.01f && (chopPlaneMag >= linMag * CHOP_PLANE_MIN_RATIO)
                if (linMag >= peakThreshold && isChopPlaneDominant) {
                    firstPeakTimestampNs = timestampNs
                    firstPeakMag = linMag
                    dirX = linX / linMag
                    dirY = linY / linMag
                    dirZ = linZ / linMag
                    state = State.WAIT_FOR_FIRST_RECOIL
                }
                false
            }

            State.WAIT_FOR_FIRST_RECOIL -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                if (elapsedNs > maxGapNs) {
                    reset()
                    false
                } else {
                    val isChopPlaneDominant = linMag > 0.01f && (chopPlaneMag >= linMag * CHOP_PLANE_MIN_RATIO)
                    if (linMag > firstPeakMag && isChopPlaneDominant) {
                        firstPeakMag = linMag
                        firstPeakTimestampNs = timestampNs
                        dirX = linX / linMag
                        dirY = linY / linMag
                        dirZ = linZ / linMag
                    }

                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    val isCollinearRecoil = linMag > 0.01f && ((-signedProj / linMag) >= 0.55f)
                    if (signedProj <= -recoilThreshold && isCollinearRecoil) {
                        state = State.WAIT_FOR_SECOND_PEAK
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_PEAK -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                if (elapsedNs > maxGapNs) {
                    reset()
                    false
                } else {
                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    val isChopPlaneDominant = linMag > 0.01f && (chopPlaneMag >= linMag * CHOP_PLANE_MIN_RATIO)
                    val isDirectionAligned = linMag > 0.01f && ((signedProj / linMag) >= 0.70f)

                    if (signedProj >= peakThreshold && isChopPlaneDominant && isDirectionAligned) {
                        if (elapsedNs >= minGapNs) {
                            secondPeakTimestampNs = timestampNs
                            state = State.WAIT_FOR_SECOND_RECOIL
                        }
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_RECOIL -> {
                val strokeDurationNs = timestampNs - secondPeakTimestampNs
                if (strokeDurationNs > MAX_STROKE_DURATION_NS) {
                    reset()
                    false
                } else {
                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    val hasOppositeRecoil = signedProj <= -recoilThreshold
                    val hasSettled = strokeDurationNs >= MIN_SETTLE_NS && linMag <= peakThreshold * 0.45f

                    if (hasOppositeRecoil || hasSettled) {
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
     * Preserves cooldown and gravity baselines.
     */
    fun reset() {
        state = State.IDLE
        firstPeakTimestampNs = 0L
        firstPeakMag = 0f
        secondPeakTimestampNs = 0L
        dirX = 0f
        dirY = 0f
        dirZ = 0f
    }

    /**
     * Resets stroke detection and clears cooldown/rotation timestamps.
     */
    fun resetAll() {
        reset()
        lastTriggerTimestampNs = null
        lastHighRotationTimestampNs = null
    }

    private fun getTimingWindow(sensitivity: GestureSensitivity): Pair<Long, Long> =
        when (sensitivity) {
            GestureSensitivity.LOW -> Pair(160_000_000L, 500_000_000L)
            GestureSensitivity.MEDIUM -> Pair(150_000_000L, 550_000_000L)
            GestureSensitivity.HIGH -> Pair(140_000_000L, 600_000_000L)
        }

    private enum class State {
        IDLE,
        WAIT_FOR_FIRST_RECOIL,
        WAIT_FOR_SECOND_PEAK,
        WAIT_FOR_SECOND_RECOIL,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val GRAVITY_ALPHA: Float = 0.80f
        const val GRAVITY_MIN_MAGNITUDE: Float = 7.0f
        const val GRAVITY_MAX_MAGNITUDE: Float = 12.5f
        const val CHOP_PLANE_MIN_RATIO: Float = 0.70f
        const val RECOIL_RATIO: Float = 0.30f
        const val MAX_STROKE_DURATION_NS: Long = 180_000_000L
        const val MIN_SETTLE_NS: Long = 25_000_000L
        const val MAX_CHOP_ANGULAR_VELOCITY_RAD_S: Float = 8.5f
        const val ROTATION_SUPPRESSION_NS: Long = 200_000_000L
    }
}
