package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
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
 * 1. Face-Up Baseline: Smoothed Z acceleration is positive within face-up cone in `State.IDLE`.
 * 2. Flip Face-Down: Within 450ms, phone inverts so `smoothedZ <= faceDownMaxZ` and aligns within face-down cone,
 *    entering `State.FLIPPED_FACE_DOWN`.
 * 3. Return Face-Up: Within [maxFlipReturnNs] (650–850ms), phone rotates back face-up within face-up cone, triggering launch!
 *
 * Anti-False-Positive Protections:
 * - Gravity Envelope Filter: Discards samples with magnitude outside 6.0..15.5 m/s² (shakes/twists linear acceleration).
 * - 3D Cone Alignment: Requires `abs(accelZ)` to dominate `inPlaneMag` (rejects 90°–120° side tilts and wrist twists).
 * - Multi-Sample Turnover: With `Z_SMOOTHING_ALPHA = 0.45f`, requires multiple sustained samples in the target cone.
 * - Desk Placement Timeout: If left face-down longer than [maxFlipReturnNs], gesture times out without triggering on later pickup.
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

        // Gravity envelope filter: discard samples corrupted by strong linear acceleration spikes
        val rawMag = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
        if (rawMag !in MIN_GRAVITY_MAGNITUDE..MAX_GRAVITY_MAGNITUDE) {
            return false
        }

        // Low-pass filter on Z-axis to require multi-sample confirmation
        if (!zInitialized) {
            smoothedZ = accelZ
            zInitialized = true
        } else {
            smoothedZ = Z_SMOOTHING_ALPHA * smoothedZ + (1f - Z_SMOOTHING_ALPHA) * accelZ
        }

        val inPlaneMag = sqrt(accelX * accelX + accelY * accelY)
        val faceUpMinZ = getFaceUpMinZ(sensitivity)
        val faceDownMaxZ = getFaceDownMaxZ(sensitivity)
        val faceDownZDominance = getFaceDownZDominance(sensitivity)
        val maxFlipReturnNs = getMaxFlipReturnNs(sensitivity)

        val isTrulyFaceUp = smoothedZ >= faceUpMinZ && accelZ >= inPlaneMag * FACE_UP_Z_DOMINANCE
        val isTrulyFaceDown = smoothedZ <= faceDownMaxZ && abs(accelZ) >= inPlaneMag * faceDownZDominance

        return when (state) {
            State.IDLE -> {
                if (isTrulyFaceUp) {
                    isFaceUpEstablished = true
                    lastFaceUpTimestampNs = timestampNs
                    false
                } else if (isFaceUpEstablished && isTrulyFaceDown) {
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
                } else if (isTrulyFaceUp && downDurationNs >= MIN_PHASE_DURATION_NS) {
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
            GestureSensitivity.LOW -> 7.4f
            GestureSensitivity.MEDIUM -> 6.5f
            GestureSensitivity.HIGH -> 5.6f
        }

    private fun getFaceDownMaxZ(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> -8.2f
            GestureSensitivity.MEDIUM -> -7.5f
            GestureSensitivity.HIGH -> -6.7f
        }

    private fun getFaceDownZDominance(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 1.45f
            GestureSensitivity.MEDIUM -> 1.25f
            GestureSensitivity.HIGH -> 1.05f
        }

    private fun getMaxFlipReturnNs(sensitivity: GestureSensitivity): Long =
        when (sensitivity) {
            GestureSensitivity.LOW -> 650_000_000L
            GestureSensitivity.MEDIUM -> 750_000_000L
            GestureSensitivity.HIGH -> 850_000_000L
        }

    private enum class State {
        IDLE,
        FLIPPED_FACE_DOWN,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val MIN_GRAVITY_MAGNITUDE: Float = 6.0f
        const val MAX_GRAVITY_MAGNITUDE: Float = 15.5f
        const val Z_SMOOTHING_ALPHA: Float = 0.45f
        const val FACE_UP_Z_DOMINANCE: Float = 0.85f
        const val MIN_PHASE_DURATION_NS: Long = 50_000_000L
        const val MAX_FLIP_DOWN_TRANSITION_NS: Long = 450_000_000L
    }
}
