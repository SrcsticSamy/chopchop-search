package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Directional peak-recoil classifier for physical "Double Chop" motions based on
 * longitudinal Y-axis acceleration dominance and vector projection.
 *
 * FE Analogy:
 * Think of this detector as a high-pass gesture stream filter combining vector projection and a
 * directional state machine (similar to a strict multi-stroke swipe or drag-and-drop recognizer).
 *
 * Detection Flow:
 * 1. Chop 1 Downward: Dynamic linear acceleration along Y-axis exceeds [peakThreshold] (`State.IDLE`).
 * 2. Recoil Valley: Direction reverses upward (`signedProj <= -recoilThreshold`), confirming Stroke 1 ended (`State.WAIT_FOR_FIRST_RECOIL`).
 * 3. Chop 2 Downward: Second dynamic linear acceleration in the original stroke direction triggers immediately (`State.WAIT_FOR_SECOND_PEAK`).
 *
 * Anti-False-Positive Protections:
 * - Chop-Axis Dominance: Requires `abs(linY) >= linMag * 0.38f` and `abs(linY) >= abs(linX) * 0.80f` to reject lateral wrist twists and flat desk slaps.
 * - Single Swing Immunity: A single hand swing produces only 1 positive peak and 1 braking stop (opposite sign); without a 2nd positive peak, it never triggers.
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
    private var lastTriggerTimestampNs: Long? = null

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

        val isChopAxisDominant =
            linMag > 0.01f &&
                (abs(linY) >= linMag * CHOP_AXIS_MIN_RATIO) &&
                (abs(linY) >= abs(linX) * LATERAL_X_REJECT_RATIO)

        val peakThreshold = sensitivity.thresholdValue
        val recoilThreshold = peakThreshold * RECOIL_RATIO
        val (minGapNs, maxGapNs) = getTimingWindow(sensitivity)

        return when (state) {
            State.IDLE -> {
                if (linMag >= peakThreshold && isChopAxisDominant) {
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
                    if (signedProj > firstPeakMag && isChopAxisDominant) {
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
                        isChopAxisDominant &&
                        isDirectionAligned &&
                        elapsedNs >= minGapNs
                    ) {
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
            GestureSensitivity.LOW -> Pair(115_000_000L, 700_000_000L)
            GestureSensitivity.MEDIUM -> Pair(105_000_000L, 750_000_000L)
            GestureSensitivity.HIGH -> Pair(95_000_000L, 800_000_000L)
        }

    private enum class State {
        IDLE,
        WAIT_FOR_FIRST_RECOIL,
        WAIT_FOR_SECOND_PEAK,
    }

    companion object {
        const val DEFAULT_COOLDOWN_NS: Long = 1_500_000_000L
        const val GRAVITY_ALPHA: Float = 0.80f
        const val GRAVITY_MIN_MAGNITUDE: Float = 7.0f
        const val GRAVITY_MAX_MAGNITUDE: Float = 12.5f
        const val CHOP_AXIS_MIN_RATIO: Float = 0.38f
        const val LATERAL_X_REJECT_RATIO: Float = 0.80f
        const val RECOIL_RATIO: Float = 0.22f
        const val SECOND_PEAK_RATIO: Float = 0.80f
        const val DIRECTION_ALIGNMENT_MIN: Float = 0.55f
    }
}
