package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Gravity-compensated directional peak-recoil classifier for physical "Double Chop" motions.
 *
 * FE Analogy:
 * Think of this detector as a high-pass gesture stream filter combining vector projection and a
 * directional state machine (similar to a strict multi-stroke swipe or drag-and-drop recognizer).
 *
 * Why gravity compensation, signed recoil, and inertial excursion matter:
 * Raw accelerometer magnitude includes ~9.81 m/s² of static gravity.
 * 1. Tracking and subtracting gravity via a low-pass filter isolates pure dynamic linear acceleration.
 * 2. Enforcing Chop-Plane dominance (X/Y vertical motion) rejects Z-axis table drops and screen taps.
 * 3. Enforcing an Inertial Excursion Gate (rawMag - 9.81 m/s²) prevents pure wrist twists / device rotations
 *    from masquerading as chops (rotational tilt shifts gravity against a frozen baseline, generating fake
 *    linear acceleration without real inertial excursion).
 * 4. Tracking peak maximum avoids premature wind-up triggering on HIGH sensitivity.
 * 5. Requiring signed collinear recoil and tilt-invariant settle confirms full physical stroke execution.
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
    private var firstPeakMag: Float = 0f
    private var secondPeakTimestampNs: Long = 0L
    private var lastTriggerTimestampNs: Long? = null

    // Gravity tracking low-pass filter
    private var gravityX: Float = 0f
    private var gravityY: Float = 9.81f
    private var gravityZ: Float = 0f
    private var gravityInitialized: Boolean = false

    // Chop 1 directional unit vector
    private var dirX: Float = 0f
    private var dirY: Float = 0f
    private var dirZ: Float = 0f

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

        val rawMag = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)

        // Gravity filter initialization & update
        if (!gravityInitialized) {
            if (rawMag in 7.0f..12.5f) {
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
            // Update gravity smoothly during steady resting orientation (rawMag ~ 1G)
            gravityX = GRAVITY_ALPHA * gravityX + (1f - GRAVITY_ALPHA) * accelX
            gravityY = GRAVITY_ALPHA * gravityY + (1f - GRAVITY_ALPHA) * accelY
            gravityZ = GRAVITY_ALPHA * gravityZ + (1f - GRAVITY_ALPHA) * accelZ
        }

        // Linear dynamic acceleration
        val linX = accelX - gravityX
        val linY = accelY - gravityY
        val linZ = accelZ - gravityZ
        val linMag = sqrt(linX * linX + linY * linY + linZ * linZ)
        val chopPlaneMag = sqrt(linX * linX + linY * linY)

        val peakThreshold = sensitivity.thresholdValue * PEAK_THRESHOLD_SCALE
        val recoilThreshold = peakThreshold * RECOIL_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        val dynamicExcursion = rawMag - GRAVITY_EARTH
        val hasInertialSpike = dynamicExcursion >= peakThreshold * INERTIAL_EXCURSION_RATIO

        return when (state) {
            State.IDLE -> {
                val isChopPlaneDominant = linMag > 0.01f && (chopPlaneMag >= linMag * CHOP_PLANE_MIN_RATIO)
                if (linMag >= peakThreshold && isChopPlaneDominant && hasInertialSpike) {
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
                    if (linMag > firstPeakMag && isChopPlaneDominant && hasInertialSpike) {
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

                    if (signedProj >= peakThreshold && isChopPlaneDominant && isDirectionAligned && hasInertialSpike) {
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
                    val hasSettled =
                        strokeDurationNs >= MIN_SETTLE_NS &&
                            abs(rawMag - GRAVITY_EARTH) <= SETTLE_GRAVITY_TOLERANCE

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
     * Resets stroke detection and clears cooldown timestamp.
     */
    fun resetAll() {
        reset()
        lastTriggerTimestampNs = null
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
        const val GRAVITY_EARTH: Float = 9.81f
        const val GRAVITY_MIN_MAGNITUDE: Float = 7.0f
        const val GRAVITY_MAX_MAGNITUDE: Float = 12.5f
        const val CHOP_PLANE_MIN_RATIO: Float = 0.70f
        const val PEAK_THRESHOLD_SCALE: Float = 0.90f
        const val RECOIL_RATIO: Float = 0.35f
        const val INERTIAL_EXCURSION_RATIO: Float = 0.55f
        const val SETTLE_GRAVITY_TOLERANCE: Float = 4.0f
        const val MAX_STROKE_DURATION_NS: Long = 180_000_000L
        const val MIN_SETTLE_NS: Long = 25_000_000L
    }
}
