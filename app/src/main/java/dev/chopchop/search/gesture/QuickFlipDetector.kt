package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import kotlin.math.sqrt

typealias Sensitivity = GestureSensitivity

class QuickFlipDetector(
    var sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
) {
    enum class State {
        IDLE,
        FLIPPING_DOWN,
        RETURNING_FACE_UP,
    }

    companion object {
        const val GRAVITY_MAGNITUDE = 9.81f
        const val START_MIN_GZ = -1.5f
        const val START_ROTATION_MIN_RAD_S = 2.5f
        const val RETURN_REVERSAL_MIN_RAD_S = 2.0f
        const val MIN_GZ_DROP = 4.8f
        const val RETURN_MIN_GZ = -1.0f
        const val RETURN_ANGLE_RATIO = 0.80f
        const val RETURN_SPEED_RATIO = 0.80f
        const val MAX_PHASE_DURATION_NS = 550_000_000L
        const val COOLDOWN_NS = 1_500_000_000L
    }

    private var gX: Float = 0f
    private var gY: Float = 0f
    private var gZ: Float = GRAVITY_MAGNITUDE
    private var gravityInitialized: Boolean = false

    var state: State = State.IDLE
        private set

    private var lastTriggerTimestampNs: Long = 0L
    private var lastGyroTimestampNs: Long = 0L
    private var flipDownStartTimestampNs: Long = 0L
    private var flipUpStartTimestampNs: Long = 0L

    private var axisX: Float = 0f
    private var axisY: Float = 0f
    private var startGz: Float = 0f
    private var minGzDuringFlip: Float = 0f
    private var downAngleRad: Float = 0f
    private var downPeakSpeedRadS: Float = 0f
    private var upAngleRad: Float = 0f
    private var upPeakSpeedRadS: Float = 0f

    val fusedGx: Float get() = gX
    val fusedGy: Float get() = gY
    val fusedGz: Float get() = gZ

    fun onAccelSample(
        accelX: Float,
        accelY: Float,
        accelZ: Float,
        timestampNs: Long,
    ): Boolean {
        val rawMag = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
        if (!gravityInitialized && rawMag > 1.0f) {
            val scale = GRAVITY_MAGNITUDE / rawMag
            gX = accelX * scale
            gY = accelY * scale
            gZ = accelZ * scale
            gravityInitialized = true
        } else if (rawMag in 7.2f..12.5f) {
            val scale = GRAVITY_MAGNITUDE / rawMag
            val aNormX = accelX * scale
            val aNormY = accelY * scale
            val aNormZ = accelZ * scale
            val alpha = if (state == State.IDLE) 0.35f else 0.10f
            val blendX = (1f - alpha) * gX + alpha * aNormX
            val blendY = (1f - alpha) * gY + alpha * aNormY
            val blendZ = (1f - alpha) * gZ + alpha * aNormZ
            val blendMag = sqrt(blendX * blendX + blendY * blendY + blendZ * blendZ)
            if (blendMag > 0.0001f) {
                val normScale = GRAVITY_MAGNITUDE / blendMag
                gX = blendX * normScale
                gY = blendY * normScale
                gZ = blendZ * normScale
            }
        }

        if (state != State.IDLE && gZ < minGzDuringFlip) {
            minGzDuringFlip = gZ
        }

        if (state == State.RETURNING_FACE_UP) {
            return checkReturnTrigger(timestampNs)
        }

        return false
    }

    fun onGyroSample(
        gyroX: Float,
        gyroY: Float,
        gyroZ: Float,
        timestampNs: Long,
    ): Boolean {
        if (lastTriggerTimestampNs > 0L && timestampNs - lastTriggerTimestampNs < COOLDOWN_NS) {
            if (state != State.IDLE) {
                reset()
            }
            return false
        }

        val dtSec =
            if (lastGyroTimestampNs == 0L || timestampNs <= lastGyroTimestampNs) {
                0.020f
            } else {
                ((timestampNs - lastGyroTimestampNs) / 1_000_000_000f).coerceIn(0.002f, 0.060f)
            }
        lastGyroTimestampNs = timestampNs

        val nx = gX + (gY * gyroZ - gZ * gyroY) * dtSec
        val ny = gY + (gZ * gyroX - gX * gyroZ) * dtSec
        val nz = gZ + (gX * gyroY - gY * gyroX) * dtSec
        val nMag = sqrt(nx * nx + ny * ny + nz * nz)
        if (nMag > 0.0001f) {
            val scale = GRAVITY_MAGNITUDE / nMag
            gX = nx * scale
            gY = ny * scale
            gZ = nz * scale
        }

        if (state != State.IDLE && gZ < minGzDuringFlip) {
            minGzDuringFlip = gZ
        }

        val planarSpeed = sqrt(gyroX * gyroX + gyroY * gyroY)

        when (state) {
            State.IDLE -> {
                if (gZ >= START_MIN_GZ && planarSpeed >= START_ROTATION_MIN_RAD_S) {
                    axisX = gyroX / planarSpeed
                    axisY = gyroY / planarSpeed
                    startGz = gZ
                    minGzDuringFlip = gZ
                    flipDownStartTimestampNs = timestampNs
                    downAngleRad = planarSpeed * dtSec
                    downPeakSpeedRadS = planarSpeed
                    state = State.FLIPPING_DOWN
                }
            }

            State.FLIPPING_DOWN -> {
                if (timestampNs - flipDownStartTimestampNs > MAX_PHASE_DURATION_NS) {
                    reset()
                    return false
                }

                val signedOmega = gyroX * axisX + gyroY * axisY
                if (signedOmega > 0f) {
                    downAngleRad += signedOmega * dtSec
                    if (signedOmega > downPeakSpeedRadS) {
                        downPeakSpeedRadS = signedOmega
                    }
                    if (gZ < minGzDuringFlip) {
                        minGzDuringFlip = gZ
                    }
                } else if (signedOmega <= -RETURN_REVERSAL_MIN_RAD_S) {
                    val reachedFaceDown = minGzDuringFlip <= getFaceDownMaxGz(sensitivity)
                    val minAngleMet = downAngleRad >= getMinFlipAngleRad(sensitivity)
                    val gzDropMet = (startGz - minGzDuringFlip) >= MIN_GZ_DROP
                    val peakSpeedMet = downPeakSpeedRadS >= getMinPeakSpeedRadS(sensitivity)

                    if (reachedFaceDown && minAngleMet && gzDropMet && peakSpeedMet) {
                        state = State.RETURNING_FACE_UP
                        flipUpStartTimestampNs = timestampNs
                        upAngleRad = (-signedOmega) * dtSec
                        upPeakSpeedRadS = -signedOmega
                    } else {
                        reset()
                    }
                }
            }

            State.RETURNING_FACE_UP -> {
                if (timestampNs - flipUpStartTimestampNs > MAX_PHASE_DURATION_NS) {
                    reset()
                    return false
                }

                val signedOmega = gyroX * axisX + gyroY * axisY
                if (signedOmega < 0f) {
                    val returnSpeed = -signedOmega
                    upAngleRad += returnSpeed * dtSec
                    if (returnSpeed > upPeakSpeedRadS) {
                        upPeakSpeedRadS = returnSpeed
                    }
                }

                return checkReturnTrigger(timestampNs)
            }
        }

        return false
    }

    private fun checkReturnTrigger(timestampNs: Long): Boolean {
        if (state != State.RETURNING_FACE_UP) return false
        val minReturnAngle = getMinFlipAngleRad(sensitivity) * RETURN_ANGLE_RATIO
        val minReturnSpeed = getMinPeakSpeedRadS(sensitivity) * RETURN_SPEED_RATIO
        val angleMet = upAngleRad >= minReturnAngle
        val speedMet = upPeakSpeedRadS >= minReturnSpeed
        val gzMet = gZ >= RETURN_MIN_GZ && (gZ - minGzDuringFlip) >= MIN_GZ_DROP

        if (angleMet && speedMet && gzMet) {
            lastTriggerTimestampNs = timestampNs
            reset()
            return true
        }
        return false
    }

    fun reset() {
        state = State.IDLE
        axisX = 0f
        axisY = 0f
        startGz = 0f
        minGzDuringFlip = 0f
        downAngleRad = 0f
        downPeakSpeedRadS = 0f
        upAngleRad = 0f
        upPeakSpeedRadS = 0f
        flipDownStartTimestampNs = 0L
        flipUpStartTimestampNs = 0L
    }

    internal fun getFaceDownMaxGz(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> -7.8f
            GestureSensitivity.MEDIUM -> -7.2f
            GestureSensitivity.HIGH -> -6.4f
        }

    internal fun getMinFlipAngleRad(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 1.35f
            GestureSensitivity.MEDIUM -> 1.15f
            GestureSensitivity.HIGH -> 0.95f
        }

    internal fun getMinPeakSpeedRadS(sensitivity: GestureSensitivity): Float =
        when (sensitivity) {
            GestureSensitivity.LOW -> 7.0f
            GestureSensitivity.MEDIUM -> 5.4f
            GestureSensitivity.HIGH -> 4.2f
        }
}
