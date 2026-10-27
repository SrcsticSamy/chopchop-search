package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests verifying double wrist-twist gesture detection, angle integration,
 * sensitivity scaling, and rejection of micro-twitches or non-axial motion.
 */
class WristTwistDetectorTest {
    private lateinit var detector: WristTwistDetector

    @Before
    fun setUp() {
        detector = WristTwistDetector()
    }

    @Test
    fun getPeakThreshold_scalesWithSensitivity() {
        assertEquals(8.5f, detector.getPeakThreshold(GestureSensitivity.LOW), 0.01f)
        assertEquals(6.5f, detector.getPeakThreshold(GestureSensitivity.MEDIUM), 0.01f)
        assertEquals(4.8f, detector.getPeakThreshold(GestureSensitivity.HIGH), 0.01f)
    }

    @Test
    fun getMinTwistAngleRad_scalesWithSensitivity() {
        assertEquals(0.60f, detector.getMinTwistAngleRad(GestureSensitivity.LOW), 0.01f)
        assertEquals(0.45f, detector.getMinTwistAngleRad(GestureSensitivity.MEDIUM), 0.01f)
        assertEquals(0.32f, detector.getMinTwistAngleRad(GestureSensitivity.HIGH), 0.01f)
    }

    @Test
    fun validDoubleWristTwist_triggersSuccessfully() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1: Positive roll (~0.70 rad)
        assertFalse(detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 1: Negative roll
        assertFalse(detector.onSensorChanged(0.1f, -4.5f, 0.1f, timeNs))
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)
        timeNs += 130_000_000L // Min gap between peaks

        // Stroke 2: Positive roll (~0.52 rad)
        assertFalse(detector.onSensorChanged(0.1f, 6.5f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSensorChanged(0.1f, 6.5f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 2: Negative roll
        val triggered = detector.onSensorChanged(0.1f, -4.5f, 0.1f, timeNs)
        assertTrue(triggered)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun smallAngleMicroTwitch_rejectedEvenIfVelocityHitsThreshold() {
        var timeNs = 1_000_000_000L

        // High velocity (7.0 rad/s) but only 10ms stroke (dt = 0.01s -> 0.07 rad < 0.45 rad)
        assertFalse(detector.onSensorChanged(0.05f, 7.0f, 0.05f, timeNs))
        timeNs += 10_000_000L

        // Immediate negative return without accumulating minimum twist angle
        val returnResult = detector.onSensorChanged(0.05f, -4.5f, 0.05f, timeNs)
        assertFalse(returnResult)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun nonAxialMotion_pitchOrYawDominant_isIgnored() {
        val timeNs = 1_000_000_000L

        // gyroY is high, but pitch (gyroX) and yaw (gyroZ) are also high
        val result = detector.onSensorChanged(6.0f, 7.0f, 5.0f, timeNs)
        assertFalse(result)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun singleTwistWithoutSecondTwist_resetsAfterTimeout() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSensorChanged(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Wait past MAX_RETURN_TO_SECOND_TWIST_NS (380ms)
        timeNs += 400_000_000L
        detector.onSensorChanged(0.1f, 1.0f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun stillRestBetweenTwists_resetsDetector() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSensorChanged(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Device lies still (>150ms of stillness)
        timeNs += 50_000_000L
        detector.onSensorChanged(0.01f, 0.02f, 0.01f, timeNs)
        timeNs += 160_000_000L
        detector.onSensorChanged(0.01f, 0.02f, 0.01f, timeNs)

        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun stillRestBetweenTwists_resetsEvenWithNonZeroPitchAndYaw() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSensorChanged(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSensorChanged(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Roll is still (|gyroY| < 0.8 rad/s) even though pitch/yaw are non-zero (1.5 rad/s)
        timeNs += 50_000_000L
        detector.onSensorChanged(1.5f, 0.02f, 1.2f, timeNs)
        timeNs += 160_000_000L
        detector.onSensorChanged(1.5f, 0.02f, 1.2f, timeNs)

        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }
}
