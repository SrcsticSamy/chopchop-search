package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Directional peak-recoil classifier for physical "Double Chop" motions based on
 * Blade-Plane (X-Y plane) + Gravity-Vector alignment and gyroscope axial roll rejection.
 *
 * FE Analogy:
 * Think of this detector as a high-pass gesture stream filter combining vector projection and a
 * directional state machine (similar to a strict multi-stroke swipe or drag-and-drop recognizer).
 *
 * Detection Flow (4-Phase Double Chop):
 * 1. Chop 1 Downward: Dynamic linear acceleration aligned with vertical gravity within the device's
 *    blade plane (X-Y) exceeds [peakThreshold] (`State.IDLE`).
 * 2. Recoil Valley 1: Direction reverses upward at bottom of stroke (`signedProj <= -recoilThreshold`),
 *    confirming Stroke 1 ended (`State.WAIT_FOR_FIRST_RECOIL`).
 * 3. Chop 2 Downward: Second downward acceleration exceeds `peakThreshold * SECOND_PEAK_RATIO`
 *    (`State.WAIT_FOR_SECOND_PEAK`).
 * 4. Recoil Valley 2: Direction reverses upward again at bottom of Stroke 2 (`signedProj <= -recoilThreshold`),
 *    confirming Stroke 2 actually finished and rejecting 3-phase single-chop braking stops (`State.WAIT_FOR_SECOND_RECOIL`).
 *
 * Anti-False-Positive Protections:
 * - Blade-Plane Dominance (`BLADE_PLANE_MIN_RATIO`): Rejects flat Z screen slaps and table drops.
 * - Gravity-Axis Alignment (`GRAVITY_ALIGNMENT_MIN_RATIO`): Ensures stroke moves vertically along gravity,
 *   supporting knife-angle (45° diagonal X+Y), side-edge (90° X), and upright (Y) chops, while rejecting
 *   horizontal shakes and twists.
 * - Axial Roll Gyro Guard (`onGyroSample`): Doorknob-style wrist twists rotate around the Y-axis (`abs(gyroY) > 4.0`),
 *   locking out detection for 180ms without blocking genuine knife chops (which hinge around Z or X).
 * - Single Swing Immunity: A single hand swing down and back up produces only 1 downward peak, 1 bottom reversal,
 *   and 1 upward braking stop; without a second bottom reversal valley, it never triggers.
 * - Cooldown Guard: Enforces 1.5s silence after a confirmed trigger to prevent multi-launches.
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
    private var secondPeakMag: Float = 0f
    private var lastTriggerTimestampNs: Long? = null
    private var lastWristTwistTimestampNs: Long? = null

    // Low-pass gravity tracking filter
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
     * Rejects doorknob-style axial wrist twists that roll predominantly around the Y-axis.
     */
    fun onGyroSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ) {
        val pitchYawMag = sqrt(gyroX * gyroX + gyroZ * gyroZ)
        if (abs(gyroY) >= WRIST_TWIST_GYRO_Y_MIN && abs(gyroY) > pitchYawMag * WRIST_TWIST_ROLL_DOMINANCE) {
            lastWristTwistTimestampNs = timestampNs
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

        // Wrist-twist lockout: silence triggers during/shortly after strong axial roll
        val lastTwist = lastWristTwistTimestampNs
        if (lastTwist != null && timestampNs - lastTwist in 0L..WRIST_TWIST_LOCKOUT_NS) {
            reset()
            return false
        }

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

        val linX = accelX - gravityX
        val linY = accelY - gravityY
        val linZ = accelZ - gravityZ
        val linMag = sqrt(linX * linX + linY * linY + linZ * linZ)

        // Blade-plane check: chop motion is in the device's X-Y plane
        val inPlaneMag = sqrt(linX * linX + linY * linY)
        val isBladePlaneDominant = linMag > 0.01f && (inPlaneMag >= linMag * BLADE_PLANE_MIN_RATIO)

        // Gravity-alignment check: chop motion moves predominantly vertically along the gravity vector
        val gMag = sqrt(gravityX * gravityX + gravityY * gravityY + gravityZ * gravityZ)
        val gravityDot =
            if (gMag > 0.1f) {
                abs(linX * gravityX + linY * gravityY + linZ * gravityZ) / gMag
            } else {
                inPlaneMag
            }
        val isGravityAligned = linMag > 0.01f && (gravityDot >= linMag * GRAVITY_ALIGNMENT_MIN_RATIO)
        val isValidChopStroke = isBladePlaneDominant && isGravityAligned

        val peakThreshold = sensitivity.thresholdValue
        val recoilThreshold = peakThreshold * RECOIL_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        return when (state) {
            State.IDLE -> {
                if (linMag >= peakThreshold && isValidChopStroke) {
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
                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    if (signedProj > firstPeakMag && isValidChopStroke) {
                        firstPeakMag = signedProj
                        firstPeakTimestampNs = timestampNs
                        dirX = linX / linMag
                        dirY = linY / linMag
                        dirZ = linZ / linMag
                    } else if (signedProj <= -recoilThreshold) {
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
                    val isDirectionAligned = linMag > 0.01f && ((signedProj / linMag) >= DIRECTION_ALIGNMENT_MIN)

                    if (signedProj >= peakThreshold * SECOND_PEAK_RATIO &&
                        isValidChopStroke &&
                        isDirectionAligned &&
                        elapsedNs >= minGapNs
                    ) {
                        secondPeakTimestampNs = timestampNs
                        secondPeakMag = signedProj
                        state = State.WAIT_FOR_SECOND_RECOIL
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_RECOIL -> {
                val sinceSecondPeakNs = timestampNs - secondPeakTimestampNs
                if (sinceSecondPeakNs > MAX_SECOND_RECOIL_WAIT_NS) {
                    reset()
                    false
                } else {
                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    if (signedProj > secondPeakMag && isValidChopStroke) {
                        secondPeakMag = signedProj
                        secondPeakTimestampNs = timestampNs
                        false
                    } else if (signedProj <= -recoilThreshold) {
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
        secondPeakMag = 0f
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
        lastWristTwistTimestampNs = null
    }

    private fun getTimingWindow(sensitivity: GestureSensitivity): Pair<Long, Long> =
        when (sensitivity) {
            GestureSensitivity.LOW -> Pair(115_000_000L, 700_000_000L)
            GestureSensitivity.MEDIUM -> Pair(105_000_000L, 750_000_000L)
            GestureSensitivity.HIGH -> Pair(95_000_000L, 800_000_000L)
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
        const val BLADE_PLANE_MIN_RATIO: Float = 0.70f
        const val GRAVITY_ALIGNMENT_MIN_RATIO: Float = 0.58f
        const val RECOIL_RATIO: Float = 0.25f
        const val SECOND_PEAK_RATIO: Float = 0.90f
        const val DIRECTION_ALIGNMENT_MIN: Float = 0.65f
        const val WRIST_TWIST_GYRO_Y_MIN: Float = 4.0f
        const val WRIST_TWIST_ROLL_DOMINANCE: Float = 1.15f
        const val WRIST_TWIST_LOCKOUT_NS: Long = 180_000_000L
        const val MAX_SECOND_RECOIL_WAIT_NS: Long = 250_000_000L
    }
}
