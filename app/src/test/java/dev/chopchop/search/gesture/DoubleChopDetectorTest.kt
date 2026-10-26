package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [DoubleChopDetector] verifying blade-plane and gravity-aligned DSP state transitions,
 * recoil gates, timing windows, tuned sensitivity thresholds, knife-angle chops, axial roll rejection,
 * and 90ms stillness rest resets.
 */
class DoubleChopDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validDoubleChop_mediumSensitivity_triggersOnSecondRecoil() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Chop 1: Downward peak at 0ms (+24 m/s² Y, linear dynamic = +14.19 m/s² > 11.5 m/s²)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))

        // Chop 1: Upward recoil at 80ms (0 m/s² Y, linear dynamic = -9.81 m/s² <= -4.83 m/s²)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2: Downward peak at 220ms (+24 m/s² Y, 140ms since recoil 1 <= 260ms, elapsed 220ms in 100ms..500ms)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(220)))

        // Chop 2: Upward recoil at 280ms (0 m/s² Y, 60ms since peak 2 <= 200ms) -> confirms true double chop!
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(280))
        assertTrue("Expected double-chop to trigger on confirmed second stroke upward recoil at 280ms", triggered)
    }

    @Test
    fun twoSeparateSingleChopsWithPauseBetween_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Single Chop 1: Downward peak at 0ms and upward recoil at 80ms
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Hand comes to rest / stillness between 120ms and 240ms (linMag < 2.5 m/s² for >= 90ms)
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(120))) // Stillness starts
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(180)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(230))) // 110ms stillness -> reset to IDLE!

        // Much later at 380ms, user does another single chop stroke
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(380)))
        val secondStrokeRecoil = detector.onSample(0f, 0f, 0f, msToNs(460))
        assertFalse("Second stroke after rest pause must act as Stroke 1, never completing double-chop", secondStrokeRecoil)
    }

    @Test
    fun singleChop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Phase 1: Downward acceleration of single chop at 0ms (+25 m/s² Y)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(0)))

        // Phase 2: Bottom reversal upward at 80ms (0 m/s² Y)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Phase 3: Top braking deceleration stop at 180ms (+25 m/s² Y)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(180)))

        // Settle at top without subsequent recoil -> timeout resets to IDLE
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(420)))
    }

    @Test
    fun perpendicularZAxisDrop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Acceleration along Z axis (dropping flat onto desk)
        assertFalse(detector.onSample(0f, 9.81f, 25f, msToNs(0)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 9.81f, 25f, msToNs(220)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(280)))
    }

    @Test
    fun knifeAngleChop_45Degrees_triggersOnSecondRecoil() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Calibrate baseline gravity to 45 degrees
        for (i in 0..50) {
            detector.onSample(6.936f, 6.936f, 0f, msToNs(-500 + i * 5L))
        }

        // Chop 1 at 45° angle: accelX = 6.936 + 16.0f, accelY = 6.936 + 16.0f (linMag = ~22.6 m/s² > 11.5)
        assertFalse(detector.onSample(6.936f + 16.0f, 6.936f + 16.0f, 0f, msToNs(0)))

        // Recoil 1 at 45°: accelX = 0f, accelY = 0f (lin dynamic opposing gravity = ~9.81 m/s² >= 4.83)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2 at 45°: accelX = 6.936 + 16.0f, accelY = 6.936 + 16.0f
        assertFalse(detector.onSample(6.936f + 16.0f, 6.936f + 16.0f, 0f, msToNs(220)))

        // Recoil 2 at 45°: confirms trigger
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(280))
        assertTrue("Expected 45° knife-angle double chop to trigger", triggered)
    }

    @Test
    fun knifeAngleChop_90DegreesCleaver_triggersOnSecondRecoil() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Calibrate baseline gravity to 90 degrees sideways: X = 9.81 m/s², Y = 0 m/s²
        for (i in 0..50) {
            detector.onSample(9.81f, 0f, 0f, msToNs(-500 + i * 5L))
        }

        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(220)))
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(280))
        assertTrue("Expected 90° cleaver-grip double chop to trigger", triggered)
    }

    @Test
    fun axialWristTwistRotation_rejectedByGyroLockout() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Axial wrist twist detected via gyro: gyroY = 5.0 rad/s at 0ms (lockout for 180ms)
        detector.onGyroSample(0f, 5.0f, 0f, msToNs(0))

        // Chop motion occurring inside the 180ms lockout window (at 60ms)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(60)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(120)))

        // Second chop at 260ms still rejected because stroke 1 was ignored
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(260)))
    }

    @Test
    fun sensitivityLevels_enforceRespectiveThresholdsAndWindows() {
        val lowDetector = DoubleChopDetector(sensitivity = GestureSensitivity.LOW) // 16.0 m/s²
        val medDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM) // 11.5 m/s²
        val highDetector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH) // 8.0 m/s²

        lowDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        medDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        highDetector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // 19.0 m/s² accel (linMag = 9.19 m/s²):
        // - Ignored by LOW (needs 16.0)
        // - Ignored by MEDIUM (needs 11.5)
        // - Accepted by HIGH (needs 8.0)
        assertFalse(lowDetector.onSample(0f, 19f, 0f, msToNs(0)))
        assertFalse(medDetector.onSample(0f, 19f, 0f, msToNs(0)))
        assertFalse(highDetector.onSample(0f, 19f, 0f, msToNs(0)))

        // Complete high sensitivity stroke sequence
        assertFalse(highDetector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(highDetector.onSample(0f, 19f, 0f, msToNs(220)))
        val highTriggered = highDetector.onSample(0f, 0f, 0f, msToNs(280))
        assertTrue("HIGH sensitivity should trigger on 19.0 m/s² chop sequence", highTriggered)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Complete 1st double chop
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(220)))
        assertTrue(detector.onSample(0f, 0f, 0f, msToNs(280)))

        // Immediate 2nd double chop attempt at 600ms (within 1500ms cooldown)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(600)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(680)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(800)))
        assertFalse("Second trigger within 1500ms cooldown must be suppressed", detector.onSample(0f, 0f, 0f, msToNs(860)))

        // 3rd double chop after cooldown expires (at 2000ms > 280ms + 1500ms)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(2000)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(2080)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(2220)))
        assertTrue("Trigger after cooldown expiration must succeed", detector.onSample(0f, 0f, 0f, msToNs(2280)))
    }

    @Test
    fun lateralXDominantMotion_rejected() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Horizontal shake along X when phone is upright (linX = 25, linY = 0, gravity aligned with Y)
        assertFalse(detector.onSample(25f, 9.81f, 0f, msToNs(0)))
        assertFalse(detector.onSample(-25f, 9.81f, 0f, msToNs(80)))
        assertFalse(detector.onSample(25f, 9.81f, 0f, msToNs(220)))
        assertFalse(detector.onSample(-25f, 9.81f, 0f, msToNs(280)))
    }

    @Test
    fun settleCheck_afterTrigger_resets() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(220)))
        assertTrue(detector.onSample(0f, 0f, 0f, msToNs(280)))

        detector.reset()
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(350)))
    }
}
