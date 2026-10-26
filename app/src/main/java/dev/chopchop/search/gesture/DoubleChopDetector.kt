package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Directional peak-recoil classifier for physical "Double Chop" motions based on
 * longitudinal Y-axis acceleration dominance and vector projection.
 *
 * FE Analogy:
 * Think of this detector as a high-pass gesture stream filter combining vector projection and a
 * directional state machine (similar to a strict multi-stroke swipe or drag-and-drop recognizer).
 *
 * Why longitudinal Y-axis dominance matters:
 * A genuine hatchet chop moves predominantly along the device's longitudinal Y-axis (abs(linY)),
 * whereas wrist twists or random shakes rotate around the phone, throwing acceleration predominantly
 * onto the lateral X and perpendicular Z axes. Enforcing Y-axis dominance eliminates wrist twist
 * false triggers cleanly without requiring gyroscope hardware.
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

        val isChopAxisDominant = linMag > 0.01f && (abs(linY) >= linMag * CHOP_AXIS_MIN_RATIO)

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
                    if (linMag > firstPeakMag && isChopAxisDominant) {
                        firstPeakMag = linMag
                        firstPeakTimestampNs = timestampNs
                        dirX = linX / linMag
                        dirY = linY / linMag
                        dirZ = linZ / linMag
                    }

                    val signedProj = linX * dirX + linY * dirY + linZ * dirZ
                    if (signedProj <= -recoilThreshold) {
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
                    val isDirectionAligned = linMag > 0.01f && ((signedProj / linMag) >= 0.65f)

                    if (signedProj >= peakThreshold && isChopAxisDominant && isDirectionAligned && elapsedNs >= minGapNs) {
                        secondPeakTimestampNs = timestampNs
                        state = State.WAIT_FOR_SECOND_RECOIL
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
                            linMag <= max(peakThreshold * 0.45f, 6.5f)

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
            GestureSensitivity.LOW -> Pair(140_000_000L, 650_000_000L)
            GestureSensitivity.MEDIUM -> Pair(130_000_000L, 700_000_000L)
            GestureSensitivity.HIGH -> Pair(120_000_000L, 750_000_000L)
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
        const val CHOP_AXIS_MIN_RATIO: Float = 0.60f
        const val RECOIL_RATIO: Float = 0.30f
        const val MAX_STROKE_DURATION_NS: Long = 180_000_000L
        const val MIN_SETTLE_NS: Long = 25_000_000L
    }
}
