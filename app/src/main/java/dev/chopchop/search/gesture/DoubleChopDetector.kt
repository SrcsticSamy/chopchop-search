package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin digital signal processing (DSP) classifier for physical "Double Chop" motions.
 *
 * Detection Principle:
 * Operates as a multi-stage physical motion classifier requiring two complete downward acceleration strokes
 * and subsequent upward recoil decelerations within calibrated timing and angle windows.
 *
 * Detection Flow (4-Phase Symmetrical State Machine):
 * 1. Chop 1 Peak: Acceleration exceeds [dynamicThreshold] along the blade-plane and gravity vector (`State.IDLE`).
 * 2. Chop 1 Recoil: Upward braking deceleration reverses along stroke vector (`State.WAIT_FOR_FIRST_RECOIL`).
 * 3. Chop 2 Peak: Second downward stroke exceeds `dynamicThreshold * SECOND_PEAK_RATIO` in same direction
 *    (`State.WAIT_FOR_SECOND_PEAK`).
 * 4. Chop 2 Recoil: Second upward braking deceleration completes true double-chop (`State.WAIT_FOR_SECOND_RECOIL`).
 *
 * Anti-False-Positive Protections:
 * - Blade-Plane Dominance: Requires dynamic acceleration in the phone's X-Y plane (`BLADE_PLANE_MIN_RATIO = 0.70f`).
 * - Gravity Alignment: Linear acceleration must align with vertical gravity axis (`GRAVITY_ALIGNMENT_MIN_RATIO = 0.58f`).
 * - Axial Gyro Lockout: Rejects chops when axial Y-roll (wrist twist) exceeds 4.8 rad/s and dominates pitch/yaw.
 * - Rest Pause Reset: Any 160ms stillness pause (`linMag < 2.2 m/s²`) between strokes resets to `IDLE`.
 */
internal class DoubleChopDetector(
    sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
) {
    var lastLinearMagnitude: Float = 0f
        private set

    @Volatile
    var sensitivity: GestureSensitivity = sensitivity
        set(value) {
            field = value
            updateSensitivityConfig(value)
            reset()
        }

    private var minGapNs: Long = DEFAULT_MIN_GAP_NS
    private var maxGapNs: Long = DEFAULT_MAX_GAP_NS
    private var peakThreshold: Float = 0f
    private var peakThresholdSq: Float = 0f
    private var recoilThreshold: Float = 0f

    init {
        updateSensitivityConfig(sensitivity)
    }

    private fun updateSensitivityConfig(sens: GestureSensitivity) {
        val threshold = getDynamicThreshold(sens)
        peakThreshold = threshold
        peakThresholdSq = threshold * threshold
        recoilThreshold = threshold * RECOIL_RATIO
        when (sens) {
            GestureSensitivity.LOW -> {
                minGapNs = LOW_MIN_GAP_NS
                maxGapNs = LOW_MAX_GAP_NS
            }
            GestureSensitivity.MEDIUM -> {
                minGapNs = DEFAULT_MIN_GAP_NS
                maxGapNs = DEFAULT_MAX_GAP_NS
            }
            GestureSensitivity.HIGH -> {
                minGapNs = HIGH_MIN_GAP_NS
                maxGapNs = HIGH_MAX_GAP_NS
            }
        }
    }

    private var gravityX: Float = 0f
    private var gravityY: Float = STANDARD_GRAVITY_MS2
    private var gravityZ: Float = 0f
    private var gravityMag: Float = STANDARD_GRAVITY_MS2
    private var gravityInitialized: Boolean = false

    private var state: State = State.IDLE
    private var dirX: Float = 0f
    private var dirY: Float = 1f
    private var dirZ: Float = 0f

    private var firstPeakTimestampNs: Long = 0L
    private var firstPeakMag: Float = 0f
    private var firstRecoilTimestampNs: Long = 0L
    private var hasQuietSince: Boolean = false
    private var quietSinceTimestampNs: Long = 0L

    private var secondPeakTimestampNs: Long = 0L
    private var secondPeakMag: Float = 0f

    private var hasWristTwist: Boolean = false
    private var lastWristTwistTimestampNs: Long = 0L

    /**
     * Processes a single 3-axis accelerometer sample in m/s².
     */
    fun onSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
        updateMagnitude: Boolean = true,
    ): Boolean {
        val rawMagSq = accelX * accelX + accelY * accelY + accelZ * accelZ
        // Initialize gravity immediately on resting sample; otherwise freeze during active chop strokes
        if (!gravityInitialized && rawMagSq in GRAVITY_INIT_MIN_SQ..GRAVITY_INIT_MAX_SQ) {
            gravityX = accelX
            gravityY = accelY
            gravityZ = accelZ
            gravityMag = sqrt(rawMagSq)
            gravityInitialized = true
        } else if (state == State.IDLE && rawMagSq in GRAVITY_UPDATE_MIN_SQ..GRAVITY_UPDATE_MAX_SQ) {
            gravityX = GRAVITY_ALPHA * gravityX + (1f - GRAVITY_ALPHA) * accelX
            gravityY = GRAVITY_ALPHA * gravityY + (1f - GRAVITY_ALPHA) * accelY
            gravityZ = GRAVITY_ALPHA * gravityZ + (1f - GRAVITY_ALPHA) * accelZ
            gravityMag = sqrt(gravityX * gravityX + gravityY * gravityY + gravityZ * gravityZ)
        }

        val linX = accelX - gravityX
        val linY = accelY - gravityY
        val linZ = accelZ - gravityZ
        val linMagSq = linX * linX + linY * linY + linZ * linZ
        if (state == State.IDLE && linMagSq < peakThresholdSq) {
            if (updateMagnitude) {
                lastLinearMagnitude = sqrt(linMagSq)
            }
            return false
        }

        val linMag = sqrt(linMagSq)
        lastLinearMagnitude = linMag

        // Axial gyro lockout guard: reject chops if phone was rotating around Y-axis (wrist twist)
        if (hasWristTwist && timestampNs - lastWristTwistTimestampNs < WRIST_TWIST_LOCKOUT_NS) {
            reset()
            return false
        }

        // Blade-plane dominance: phone moves in its longitudinal/transverse plane
        val inPlaneMag = sqrt(linX * linX + linY * linY)
        val isBladePlaneDominant = inPlaneMag >= linMag * BLADE_PLANE_MIN_RATIO

        // Gravity-aligned motion check: projects linear acceleration onto vertical gravity axis
        val gMag = gravityMag
        val gravityDot =
            if (gMag > 0.1f) {
                abs(linX * gravityX + linY * gravityY + linZ * gravityZ) / gMag
            } else {
                inPlaneMag
            }
        val isGravityAligned = gravityDot >= linMag * GRAVITY_ALIGNMENT_MIN_RATIO

        val signedProj = linX * dirX + linY * dirY + linZ * dirZ

        return when (state) {
            State.IDLE -> {
                if (linMag >= peakThreshold && isBladePlaneDominant && isGravityAligned) {
                    dirX = linX / linMag
                    dirY = linY / linMag
                    dirZ = linZ / linMag
                    firstPeakTimestampNs = timestampNs
                    firstPeakMag = linMag
                    state = State.WAIT_FOR_FIRST_RECOIL
                }
                false
            }

            State.WAIT_FOR_FIRST_RECOIL -> {
                val elapsedSincePeak = timestampNs - firstPeakTimestampNs
                if (elapsedSincePeak > MAX_FIRST_RECOIL_WAIT_NS) {
                    reset()
                    false
                } else {
                    if (signedProj > firstPeakMag && isBladePlaneDominant && isGravityAligned) {
                        firstPeakMag = signedProj
                        firstPeakTimestampNs = timestampNs
                    } else if (signedProj <= -recoilThreshold) {
                        firstRecoilTimestampNs = timestampNs
                        hasQuietSince = false
                        quietSinceTimestampNs = 0L
                        state = State.WAIT_FOR_SECOND_PEAK
                    }
                    false
                }
            }

            State.WAIT_FOR_SECOND_PEAK -> {
                val elapsedNs = timestampNs - firstPeakTimestampNs
                val sinceFirstRecoilNs = timestampNs - firstRecoilTimestampNs
                if (sinceFirstRecoilNs > MAX_RECOIL_TO_SECOND_PEAK_NS || elapsedNs > maxGapNs) {
                    reset()
                    false
                } else {
                    // Dead-stop / rest reset: if hand pauses still for 160ms, cancel armed double-chop
                    if (linMag < REST_MAGNITUDE_MAX) {
                        val quietStart =
                            if (hasQuietSince) {
                                quietSinceTimestampNs
                            } else {
                                hasQuietSince = true
                                quietSinceTimestampNs = timestampNs
                                timestampNs
                            }
                        if (timestampNs - quietStart >= REST_RESET_DURATION_NS) {
                            reset()
                            return false
                        }
                    } else {
                        hasQuietSince = false
                        quietSinceTimestampNs = 0L
                    }

                    if (linMag >= peakThreshold * SECOND_PEAK_RATIO &&
                        isBladePlaneDominant &&
                        isGravityAligned &&
                        signedProj >= linMag * DIRECTION_ALIGNMENT_MIN &&
                        elapsedNs >= minGapNs &&
                        sinceFirstRecoilNs >= MIN_RECOIL_TO_SECOND_PEAK_NS
                    ) {
                        secondPeakTimestampNs = timestampNs
                        secondPeakMag = linMag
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
                    if (signedProj > secondPeakMag && isBladePlaneDominant && isGravityAligned) {
                        secondPeakMag = signedProj
                        secondPeakTimestampNs = timestampNs
                        false
                    } else if (signedProj <= -recoilThreshold) {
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
     * Informs the detector of rotational gyroscope activity to reject chops during axial wrist twists.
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
            hasWristTwist = true
            reset()
        }
    }

    /**
     * Resets stroke detection state back to IDLE.
     * Preserves gravity baseline.
     */
    fun reset() {
        state = State.IDLE
        dirX = 0f
        dirY = 1f
        dirZ = 0f
        firstPeakTimestampNs = 0L
        firstPeakMag = 0f
        firstRecoilTimestampNs = 0L
        hasQuietSince = false
        quietSinceTimestampNs = 0L
        secondPeakTimestampNs = 0L
        secondPeakMag = 0f
    }

    /**
     * Resets stroke detection and resets gravity baseline to resting orientation.
     */
    fun resetAll() {
        reset()
        lastLinearMagnitude = 0f
        hasWristTwist = false
        lastWristTwistTimestampNs = 0L
        gravityX = 0f
        gravityY = STANDARD_GRAVITY_MS2
        gravityZ = 0f
        gravityMag = STANDARD_GRAVITY_MS2
        gravityInitialized = false
    }

    private fun getDynamicThreshold(sensitivity: GestureSensitivity): Float = sensitivity.thresholdMS2

    private enum class State {
        IDLE,
        WAIT_FOR_FIRST_RECOIL,
        WAIT_FOR_SECOND_PEAK,
        WAIT_FOR_SECOND_RECOIL,
    }

    companion object {
        const val GRAVITY_ALPHA: Float = 0.85f
        const val WRIST_TWIST_GYRO_Y_MIN: Float = 4.8f
        const val WRIST_TWIST_ROLL_DOMINANCE: Float = 1.25f
        const val WRIST_TWIST_LOCKOUT_NS: Long = 180_000_000L
        const val BLADE_PLANE_MIN_RATIO: Float = 0.70f
        const val GRAVITY_ALIGNMENT_MIN_RATIO: Float = 0.58f
        const val DIRECTION_ALIGNMENT_MIN: Float = 0.65f
        const val RECOIL_RATIO: Float = 0.20f
        const val SECOND_PEAK_RATIO: Float = 0.80f
        const val MAX_FIRST_RECOIL_WAIT_NS: Long = 320_000_000L
        const val MIN_RECOIL_TO_SECOND_PEAK_NS: Long = 30_000_000L
        const val MAX_RECOIL_TO_SECOND_PEAK_NS: Long = 450_000_000L
        const val REST_MAGNITUDE_MAX: Float = 2.2f
        const val REST_RESET_DURATION_NS: Long = 160_000_000L
        const val MAX_SECOND_RECOIL_WAIT_NS: Long = 350_000_000L
        private const val STANDARD_GRAVITY_MS2: Float = 9.81f
        private const val GRAVITY_INIT_MIN_SQ: Float = 7.0f * 7.0f
        private const val GRAVITY_INIT_MAX_SQ: Float = 12.5f * 12.5f
        private const val GRAVITY_UPDATE_MIN_SQ: Float = 8.5f * 8.5f
        private const val GRAVITY_UPDATE_MAX_SQ: Float = 11.2f * 11.2f
        private const val LOW_MIN_GAP_NS: Long = 85_000_000L
        private const val LOW_MAX_GAP_NS: Long = 680_000_000L
        private const val DEFAULT_MIN_GAP_NS: Long = 80_000_000L
        private const val DEFAULT_MAX_GAP_NS: Long = 720_000_000L
        private const val HIGH_MIN_GAP_NS: Long = 75_000_000L
        private const val HIGH_MAX_GAP_NS: Long = 760_000_000L
    }
}
