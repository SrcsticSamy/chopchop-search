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
        assertFalse(detector.onSample(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, 7.0f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 1: Negative roll
        assertFalse(detector.onSample(0.1f, -4.5f, 0.1f, timeNs))
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)
        timeNs += 130_000_000L // Min gap between peaks

        // Stroke 2: Positive roll (~0.52 rad)
        assertFalse(detector.onSample(0.1f, 6.5f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, 6.5f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 2: Negative roll
        val triggered = detector.onSample(0.1f, -4.5f, 0.1f, timeNs)
        assertTrue(triggered)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun smallAngleMicroTwitch_rejectedEvenIfVelocityHitsThreshold() {
        var timeNs = 1_000_000_000L

        // High velocity (7.0 rad/s) but only 10ms stroke (dt = 0.01s -> 0.07 rad < 0.45 rad)
        assertFalse(detector.onSample(0.05f, 7.0f, 0.05f, timeNs))
        timeNs += 10_000_000L

        // Immediate negative return without accumulating minimum twist angle
        val returnResult = detector.onSample(0.05f, -4.5f, 0.05f, timeNs)
        assertFalse(returnResult)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun nonAxialMotion_pitchOrYawDominant_isIgnored() {
        val timeNs = 1_000_000_000L

        // gyroY is high, but pitch (gyroX) and yaw (gyroZ) are also high
        val result = detector.onSample(6.0f, 7.0f, 5.0f, timeNs)
        assertFalse(result)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun singleTwistWithoutSecondTwist_resetsAfterTimeout() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSample(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Wait past MAX_RETURN_TO_SECOND_TWIST_NS (380ms)
        timeNs += 400_000_000L
        detector.onSample(0.1f, 1.0f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun stillRestBetweenTwists_resetsDetector() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSample(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Device lies still (>150ms of stillness)
        timeNs += 50_000_000L
        detector.onSample(0.01f, 0.02f, 0.01f, timeNs)
        timeNs += 160_000_000L
        detector.onSample(0.01f, 0.02f, 0.01f, timeNs)

        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun stillRestBetweenTwists_resetsEvenWithNonZeroPitchAndYaw() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        detector.onSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1
        detector.onSample(0.1f, -4.5f, 0.1f, timeNs)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // Roll is still (|gyroY| < 0.8 rad/s) even though pitch/yaw are non-zero (1.5 rad/s)
        timeNs += 50_000_000L
        detector.onSample(1.5f, 0.02f, 1.2f, timeNs)
        timeNs += 160_000_000L
        detector.onSample(1.5f, 0.02f, 1.2f, timeNs)

        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun reset_clearsLastSampleTimestampSoNextSampleUsesDefaultDt() {
        // Seed lastSampleTimestampNs prior to reset
        detector.onSample(0.1f, 0.5f, 0.1f, 1_000_000_000L)
        detector.reset()

        // 200ms later, feed a single high-velocity micro-twitch (7.6 rad/s).
        // If dtSec clamped to 0.060s from stale timestamp, angle would be 7.6 * 0.060 = 0.456 >= 0.45 rad.
        // Because reset() clears hasLastSample/lastSampleTimestampNs, dtSec is 0.020s (0.152 rad < 0.45 rad).
        assertFalse(detector.onSample(0.1f, 7.6f, 0.1f, 1_200_000_000L))
        assertEquals(WristTwistDetector.State.WAIT_FOR_FIRST_RETURN, detector.currentState)

        assertFalse(detector.onSample(0.1f, -4.5f, 0.1f, 1_210_000_000L))
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun negativeFirstTwist_triggersSymmetrically() {
        var timeNs = 1_000_000_000L
        val dtNs = 40_000_000L

        // Stroke 1: Negative roll first (~0.70 rad)
        assertFalse(detector.onSample(0.1f, -7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, -7.0f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, -7.0f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 1: Positive roll
        assertFalse(detector.onSample(0.1f, 4.5f, 0.1f, timeNs))
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)
        timeNs += 130_000_000L

        // Stroke 2: Negative roll
        assertFalse(detector.onSample(0.1f, -6.5f, 0.1f, timeNs))
        timeNs += dtNs
        assertFalse(detector.onSample(0.1f, -6.5f, 0.1f, timeNs))
        timeNs += dtNs

        // Return 2: Positive roll triggers
        assertTrue(detector.onSample(0.1f, 4.5f, 0.1f, timeNs))
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }

    @Test
    fun timeoutAndGapAndRatioBoundaries_enforceConstraints() {
        // 1. First return timeout (> 320ms) resets to IDLE
        var t = 1_000_000_000L
        detector.onSample(0.1f, 7.0f, 0.1f, t)
        t += 330_000_000L
        assertFalse(detector.onSample(0.1f, -4.5f, 0.1f, t))
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)

        // 2. Second peak below 0.90 * 6.5 = 5.85 rad/s does not advance
        detector.reset()
        t = 2_000_000_000L
        val dtNs = 40_000_000L
        repeat(3) {
            detector.onSample(0.1f, 7.0f, 0.1f, t)
            t += dtNs
        }
        detector.onSample(0.1f, -4.5f, 0.1f, t)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        t += 130_000_000L
        detector.onSample(0.1f, 5.5f, 0.1f, t) // < 5.85 rad/s
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_TWIST, detector.currentState)

        // 3. Second return timeout (> 320ms) resets to IDLE
        detector.onSample(0.1f, 6.5f, 0.1f, t + 20_000_000L)
        assertEquals(WristTwistDetector.State.WAIT_FOR_SECOND_RETURN, detector.currentState)
        assertFalse(detector.onSample(0.1f, -4.5f, 0.1f, t + 350_000_000L))
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)

        // 4. Second stroke with insufficient accumulated angle (< 0.85 * 0.45 = 0.3825 rad) resets without triggering
        detector.reset()
        t = 3_000_000_000L
        repeat(3) {
            detector.onSample(0.1f, 7.0f, 0.1f, t)
            t += dtNs
        }
        detector.onSample(0.1f, -4.5f, 0.1f, t)
        t += 130_000_000L
        detector.onSample(0.1f, 5.9f, 0.1f, t) // passes 5.85 rad/s threshold, angle = 5.9 * 0.060 = 0.354 < 0.3825 rad
        t += 10_000_000L
        assertFalse(detector.onSample(0.1f, -4.5f, 0.1f, t))
        assertEquals(WristTwistDetector.State.IDLE, detector.currentState)
    }
}
