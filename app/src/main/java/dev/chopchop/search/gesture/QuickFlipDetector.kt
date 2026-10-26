package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.sqrt

/**
 * Pure Kotlin digital signal processing (DSP) classifier for physical "Quick Flip" motions
 * ("Flip face-down and immediately back face-up").
 *
 * FE Analogy:
 * Think of this detector as a turnover toggle gesture. The user starts with the screen facing up,
 * quickly flips the phone screen-down (overturning the gravitational Z-axis), and snaps it back face-up.
 *
 * Detection Flow (2-Phase Gravitational Inversion State Machine):
 * 1. Face-Up Baseline: Smoothed Z acceleration is positive (`smoothedZ >= faceUpMinZ`) in `State.IDLE`.
 * 2. Flip Face-Down: Within 500ms, phone inverts so `smoothedZ <= faceDownMaxZ`, entering `State.FLIPPED_FACE_DOWN`.
 * 3. Return Face-Up: Within [maxFlipReturnNs] (e.g. 850ms), phone rotates back face-up (`smoothedZ >= faceUpMinZ`), triggering launch!
 *
 * Anti-False-Positive Protections:
 * - High-G Impact Filter: Discards samples with `rawMag > 24.0 m/s²` (table slams, screen slaps) without corrupting Z smoothing.
 * - Desk Placement Timeout: If left face-down longer than [maxFlipReturnNs], gesture times out without triggering on later pickup.
 * - Minimum Phase Duration: Requires at least 50ms in transition/face-down states to reject high-frequency vibration artifacts.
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

    private var smoothedZ: Float = 9.81f
    private var zInitialized: Boolean = false
    private var isFaceUpEstablished: Boolean = false
    private var lastFaceUpTimestampNs: Long = 0L
    private var flippedDownTimestampNs: Long = 0L
    private var lastTriggerTimestampNs: Long? = null
    private var state: State = State.IDLE

    /**
     * Processes a single 3-axis accelerometer sample in m/s².
     *
     * @param accelX Acceleration along X body axis in m/s²
     * @param accelY Acceleration along Y body axis in m/s²
     * @param accelZ Acceleration along Z body axis (perpendicular to screen) in m/s²
     * @param timestampNs Hardware sensor timestamp in nanoseconds
     * @return `true` if this sample completes a confirmed quick flip gesture, `false` otherwise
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

        // High-G impact filter: ignore violent screen slaps or desk slams without corrupting smoothedZ
        val rawMag = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
        if (rawMag > MAX_VALID_MAGNITUDE) {
            return false
        }

        // Low-pass filter on Z-axis to smooth vibration noise while preserving fast flip response
        if (!zInitialized) {
            smoothedZ = accelZ
            zInitialized = true
        } else {
            smoothedZ = Z_SMOOTHING_ALPHA * smoothedZ + (1f - Z_SMOOTHING_ALPHA) * accelZ
        }

        val faceUpMinZ = getFaceUpMinZ(sensitivity)
        val faceDownMaxZ = getFaceDownMaxZ(sensitivity)
        val maxFlipReturnNs = getMaxFlipReturnNs(sensitivity)

        return when (state) {
            State.IDLE -> {
                if (smoothedZ >= faceUpMinZ) {
                    isFaceUpEstablished = true
                    lastFaceUpTimestampNs = timestampNs
                    false
                } else if (isFaceUpEstablished && smoothedZ <= faceDownMaxZ) {
                    val flipDownElapsedNs = timestampNs - lastFaceUpTimestampNs
                    if (flipDownElapsedNs in MIN_PHASE_DURATION_NS..MAX_FLIP_DOWN_TRANSITION_NS) {
                        flippedDownTimestampNs = timestampNs
                        state = State.FLIPPED_FACE_DOWN
                    } else if (flipDownElapsedNs > MAX_FLIP_DOWN_TRANSITION_NS) {
                        isFaceUpEstablished = false
                    }
                    false
                } else {
                    false
                }
            }

            State.FLIPPED_FACE_DOWN -> {
                val downDurationNs = timestampNs - flippedDownTimestampNs
                if (downDurationNs > maxFlipReturnNs) {
                    // Left face-down too long (e.g. placed on desk); cancel without triggering
                    state = State.IDLE
                    isFaceUpEstablished = false
                    false
                } else if (smoothedZ >= faceUpMinZ && downDurationNs >= MIN_PHASE_DURATION_NS) {
                    lastTriggerTimestampNs = timestampNs
                    reset()
                    true
                } else {
                    false
                }
            }
        }
    }

    /**
     * Resets transient flip state back to IDLE.
     * Preserves smoothed baseline and cooldown timestamp.
     */
    fun reset() {
        state = State.IDLE
        isFaceUpEstablished = false
        flippedDownTimestampNs = 0L
    }

    /**
     * Fully resets detector state, clears cooldown, and re-arms Z baseline filter.
     */
    fun resetAll() {
        reset()
        lastTriggerTimestampNs = null
        zInitialized = false
        smoothedZ = 9.81f
    }

    private fun getFaceUpMinZ(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 5.0f
            GestureSensitivity.MEDIUM -> 3.8f
            GestureSensitivity.HIGH -> 2.6f
        }

    private fun getFaceDownMaxZ(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> -5.2f
            GestureSensitivity.MEDIUM -> -3.8f
            GestureSensitivity.HIGH -> -2.6f
        }

    private fun getMaxFlipReturnNs(sensitivity: GestureSensitivity): Long =
        when (sensitivity) {
            GestureSensitivity.LOW -> 750_000_000L
            GestureSensitivity.MEDIUM -> 850_000_000L
            GestureSensitivity.HIGH -> 950_000_000L
        }

    private enum class State {
        IDLE,
        FLIPPED_FACE_DOWN,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val MAX_VALID_MAGNITUDE: Float = 24.0f
        const val Z_SMOOTHING_ALPHA: Float = 0.35f
        const val MIN_PHASE_DURATION_NS: Long = 50_000_000L
        const val MAX_FLIP_DOWN_TRANSITION_NS: Long = 500_000_000L
    }
}
