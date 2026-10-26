package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.sqrt

/**
 * Pure Kotlin digital signal processing (DSP) classifier for physical "Quick Flip" motions
 * ("Flip face-down and immediately back face-up").
 *
 * FE Analogy:
 * Think of this detector as a multi-modal angular integrator + orientation checkpoint.
 * Just as a gesture controller checks that a paddle completed a genuine 180° rotation out and back,
 * QuickFlipDetector integrates gyroscope angular velocity ($\int \omega \, dt \approx 180^\circ$)
 * with minimum angular velocity thresholds while verifying gravity endpoints with the accelerometer.
 *
 * Detection Flow (3-Phase Integrated Rotary State Machine):
 * 1. Face-Up Baseline: Phone screen was face-up recently (`latestAccelZ >= 4.5 m/s²`) in `State.IDLE`.
 * 2. Flip Face-Down: High in-plane angular velocity ($\omega \ge 2.5\text{ rad/s}$) locks the rotation axis.
 *    Integrates angle until reversal ($\omega \le -2.0\text{ rad/s}$):
 *    - Integrated angle exceeds [minFlipAngleRad] (~123°–152° rotation).
 *    - Peak speed exceeds [minPeakSpeedRadS] (4.5–7.5 rad/s).
 *    - Accelerometer verified screen reached face-down (`minAccelZDuringFlip <= -5.0 m/s²`).
 * 3. Return Face-Up: Hand reverses rotation back toward user within [MAX_PHASE_DURATION_NS] (550ms):
 *    - Return angle exceeds `minFlipAngleRad * 0.85` (~180° back).
 *    - Peak return speed exceeds `minPeakSpeedRadS * 0.85`.
 *    - Screen orientation returned to face-up (`latestAccelZ >= 4.5 m/s²`).
 *
 * Anti-False-Positive Protections:
 * - 180° Gyro Rotation Barrier: 60°–90° wrist twists only reach 1.0–1.57 rad, far below the required 2.15–2.65 rad.
 * - Dynamic Angular Speed Gate: Lazy slow turns (< 4.5 rad/s) or long pauses (> 550ms) time out without triggering.
 * - Dual-Sensor Fusion: Rejects pure gyro twitches without physical inversion, and rejects shock impacts without rotation.
 * - Cooldown Guard: Enforces 1.5s silence after confirmed trigger to prevent multi-launches.
 */
class QuickFlipDetector(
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
    private var latestAccelZ: Float = 9.81f
    private var wasFaceUpRecently: Boolean = false
    private var lastFaceUpTimestampNs: Long = 0L
    private var minAccelZDuringFlip: Float = 9.81f

    private var lastGyroTimestampNs: Long? = null
    private var flipDownStartTimestampNs: Long = 0L
    private var flipUpStartTimestampNs: Long = 0L

    private var axisX: Float = 0f
    private var axisY: Float = 1f
    private var downAngleRad: Float = 0f
    private var downPeakSpeedRadS: Float = 0f
    private var upAngleRad: Float = 0f
    private var upPeakSpeedRadS: Float = 0f
    private var lastTriggerTimestampNs: Long? = null

    /**
     * Processes a single 3-axis accelerometer sample in m/s².
     */
    fun onAccelSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
    ): Boolean {
        latestAccelZ = accelZ

        if (state == State.IDLE && accelZ >= FACE_UP_MIN_Z) {
            wasFaceUpRecently = true
            lastFaceUpTimestampNs = timestampNs
        }

        if (state != State.IDLE && accelZ < minAccelZDuringFlip) {
            minAccelZDuringFlip = accelZ
        }

        if (state == State.RETURNING_FACE_UP) {
            return checkReturnTrigger(timestampNs)
        }

        return false
    }

    /**
     * Backward-compatible alias for accelerometer-only ingestion.
     */
    fun onSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
    ): Boolean = onAccelSample(accelX, accelY, accelZ, timestampNs)

    /**
     * Processes a single 3-axis gyroscope sample in rad/s.
     */
    fun onGyroSample(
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

        val lastGyro = lastGyroTimestampNs
        val dtSec =
            if (lastGyro != null && timestampNs > lastGyro) {
                ((timestampNs - lastGyro) / 1_000_000_000f).coerceIn(0.002f, 0.060f)
            } else {
                0.020f
            }
        lastGyroTimestampNs = timestampNs

        val planarSpeed = sqrt(gyroX * gyroX + gyroY * gyroY)

        return when (state) {
            State.IDLE -> {
                if (wasFaceUpRecently &&
                    (timestampNs - lastFaceUpTimestampNs <= FACE_UP_RECENCY_MAX_NS) &&
                    planarSpeed >= START_ROTATION_MIN_RAD_S
                ) {
                    axisX = gyroX / planarSpeed
                    axisY = gyroY / planarSpeed
                    flipDownStartTimestampNs = timestampNs
                    downAngleRad = planarSpeed * dtSec
                    downPeakSpeedRadS = planarSpeed
                    minAccelZDuringFlip = latestAccelZ
                    state = State.FLIPPING_DOWN
                }
                false
            }

            State.FLIPPING_DOWN -> {
                if (timestampNs - flipDownStartTimestampNs > MAX_PHASE_DURATION_NS) {
                    reset()
                    false
                } else {
                    val signedOmega = gyroX * axisX + gyroY * axisY
                    if (signedOmega > 0f) {
                        downAngleRad += signedOmega * dtSec
                        if (signedOmega > downPeakSpeedRadS) {
                            downPeakSpeedRadS = signedOmega
                        }
                        false
                    } else if (signedOmega <= -RETURN_REVERSAL_MIN_RAD_S) {
                        val minFlipAngleRad = getMinFlipAngleRad(sensitivity)
                        val minPeakSpeedRadS = getMinPeakSpeedRadS(sensitivity)
                        val isDownAngleMet = downAngleRad >= minFlipAngleRad
                        val isDownSpeedMet = downPeakSpeedRadS >= minPeakSpeedRadS
                        val isDownAccelMet = minAccelZDuringFlip <= FACE_DOWN_MAX_Z

                        if (isDownAngleMet && isDownSpeedMet && isDownAccelMet) {
                            flipUpStartTimestampNs = timestampNs
                            upAngleRad = (-signedOmega) * dtSec
                            upPeakSpeedRadS = -signedOmega
                            state = State.RETURNING_FACE_UP
                        } else {
                            reset()
                        }
                        false
                    } else {
                        false
                    }
                }
            }

            State.RETURNING_FACE_UP -> {
                if (timestampNs - flipUpStartTimestampNs > MAX_PHASE_DURATION_NS) {
                    reset()
                    false
                } else {
                    val signedOmega = gyroX * axisX + gyroY * axisY
                    if (signedOmega < 0f) {
                        val returnSpeed = -signedOmega
                        upAngleRad += returnSpeed * dtSec
                        if (returnSpeed > upPeakSpeedRadS) {
                            upPeakSpeedRadS = returnSpeed
                        }
                    }
                    checkReturnTrigger(timestampNs)
                }
            }
        }
    }

    private fun checkReturnTrigger(timestampNs: Long): Boolean {
        val minFlipAngleRad = getMinFlipAngleRad(sensitivity)
        val minPeakSpeedRadS = getMinPeakSpeedRadS(sensitivity)
        val isReturnAngleMet = upAngleRad >= minFlipAngleRad * RETURN_ANGLE_RATIO
        val isReturnSpeedMet = upPeakSpeedRadS >= minPeakSpeedRadS * RETURN_SPEED_RATIO
        val isFaceUpMet = latestAccelZ >= FACE_UP_MIN_Z

        return if (isReturnAngleMet && isReturnSpeedMet && isFaceUpMet) {
            lastTriggerTimestampNs = timestampNs
            reset()
            true
        } else {
            false
        }
    }

    /**
     * Resets active flip state back to IDLE.
     */
    fun reset() {
        state = State.IDLE
        flipDownStartTimestampNs = 0L
        flipUpStartTimestampNs = 0L
        downAngleRad = 0f
        downPeakSpeedRadS = 0f
        upAngleRad = 0f
        upPeakSpeedRadS = 0f
        minAccelZDuringFlip = 9.81f
    }

    /**
     * Fully resets detector state, clears cooldown and baseline readings.
     */
    fun resetAll() {
        reset()
        wasFaceUpRecently = false
        lastFaceUpTimestampNs = 0L
        lastGyroTimestampNs = null
        latestAccelZ = 9.81f
        lastTriggerTimestampNs = null
    }

    private fun getMinFlipAngleRad(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 2.65f
            GestureSensitivity.MEDIUM -> 2.40f
            GestureSensitivity.HIGH -> 2.15f
        }

    private fun getMinPeakSpeedRadS(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 7.5f
            GestureSensitivity.MEDIUM -> 5.8f
            GestureSensitivity.HIGH -> 4.5f
        }

    private enum class State {
        IDLE,
        FLIPPING_DOWN,
        RETURNING_FACE_UP,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val FACE_UP_MIN_Z: Float = 4.5f
        const val FACE_DOWN_MAX_Z: Float = -5.0f
        const val FACE_UP_RECENCY_MAX_NS: Long = 400_000_000L
        const val START_ROTATION_MIN_RAD_S: Float = 2.5f
        const val RETURN_REVERSAL_MIN_RAD_S: Float = 2.0f
        const val RETURN_ANGLE_RATIO: Float = 0.85f
        const val RETURN_SPEED_RATIO: Float = 0.85f
        const val MAX_PHASE_DURATION_NS: Long = 550_000_000L
    }
}
