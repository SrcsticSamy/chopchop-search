package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [DoubleChopDetector] verifying blade-plane and gravity-aligned DSP state transitions,
 * recoil gates, timing windows, tuned sensitivity thresholds, knife-angle chops, axial roll rejection,
 * and 160ms stillness rest resets.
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

        // Chop 1: Upward recoil at 80ms (0 m/s² Y, linear dynamic = -9.81 m/s² <= -2.99 m/s²)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2: Downward peak at 260ms (+24 m/s² Y, 180ms since recoil 1 <= 450ms, elapsed 260ms in 100ms..700ms)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(260)))

        // Chop 2: Upward recoil at 340ms (0 m/s² Y, 80ms since peak 2 <= 280ms) -> confirms true double chop!
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("Expected double-chop to trigger on confirmed second stroke upward recoil at 340ms", triggered)
    }

    @Test
    fun twoSeparateSingleChopsWithPauseBetween_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Single Chop 1: Downward peak at 0ms and upward recoil at 80ms
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Hand comes to rest / stillness between 100ms and 320ms (linMag < 2.2 m/s² for >= 160ms)
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(100))) // Stillness starts
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(180)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(280))) // 180ms stillness -> reset to IDLE!
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(320)))

        // Much later at 420ms, user does another single chop stroke
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(420)))
        val secondStrokeRecoil = detector.onSample(0f, 0f, 0f, msToNs(500))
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
    fun knifeAngleChop_45Degrees_triggersOnSecondRecoil() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity tilted 45°: X = 6.936 m/s², Y = 6.936 m/s²
        detector.onSample(6.936f, 6.936f, 0f, msToNs(-100))

        // Chop 1 at 45° angle: accelX = 6.936 + 16.0f, accelY = 6.936 + 16.0f (linMag = ~22.6 m/s² > 11.5)
        assertFalse(detector.onSample(6.936f + 16.0f, 6.936f + 16.0f, 0f, msToNs(0)))

        // Recoil 1 at 45°: accelX = 0f, accelY = 0f (lin dynamic opposing gravity = ~9.81 m/s² >= 2.99)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2 at 45°: accelX = 6.936 + 16.0f, accelY = 6.936 + 16.0f
        assertFalse(detector.onSample(6.936f + 16.0f, 6.936f + 16.0f, 0f, msToNs(260)))

        // Recoil 2 at 45°: confirms trigger
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("Expected 45° knife-angle double chop to trigger", triggered)
    }

    @Test
    fun knifeAngleChop_90DegreesCleaver_triggersOnSecondRecoil() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity 90° sideways: X = 9.81 m/s², Y = 0 m/s² (immediately initializes baseline)
        detector.onSample(9.81f, 0f, 0f, msToNs(-100))

        // Chop 1 downward along X axis: accelX = 24f, accelY = 0f
        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(0)))

        // Recoil 1: accelX = 0f, accelY = 0f
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2 downward along X: accelX = 24f, accelY = 0f
        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(260)))

        // Recoil 2: confirms trigger
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("Expected 90° cleaver-grip double chop to trigger", triggered)
    }

    @Test
    fun knifeAngleChop_downwardMinusGravityStroke_triggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Phone held upside down: baseline gravity along -Y (-9.81 m/s²)
        detector.onSample(0f, -9.81f, 0f, msToNs(-100))

        // Chop 1 downward along vertical gravity (negative body Y: -24 m/s²)
        assertFalse(detector.onSample(0f, -24f, 0f, msToNs(0)))

        // Recoil 1 upward
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Chop 2 downward along -Y
        assertFalse(detector.onSample(0f, -24f, 0f, msToNs(260)))

        // Recoil 2 upward confirms trigger
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("Expected double chop aligned with negative gravity to trigger cleanly", triggered)
    }

    @Test
    fun axialGyroWristTwist_suppressesDoubleChop_whileKnifeHingeAllowed() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Axial wrist twist detected via gyro: gyroY = 5.0 rad/s dominant over pitch/yaw (lockout for 180ms)
        detector.onGyroSample(gyroX = 1.0f, gyroY = 5.0f, gyroZ = 1.0f, timestampNs = msToNs(0))

        // Chop motion occurring inside the 180ms lockout window (at 60ms) must be rejected
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(60)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(120)))

        // Conversely, knife-chop hinge with high gyroZ and small gyroY must NOT lock out
        val knifeDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        knifeDetector.onSample(0f, 9.81f, 0f, msToNs(-100))

        knifeDetector.onGyroSample(gyroX = 1.0f, gyroY = 1.0f, gyroZ = 6.0f, timestampNs = msToNs(0))
        assertFalse(knifeDetector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(knifeDetector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(knifeDetector.onSample(0f, 24f, 0f, msToNs(260)))
        val knifeTriggered = knifeDetector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("Knife-edge chop hinge with gyroZ dominance must trigger cleanly", knifeTriggered)
    }

    @Test
    fun perpendicularZAxisDrop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Acceleration along Z axis (dropping flat onto desk)
        assertFalse(detector.onSample(0f, 9.81f, 25f, msToNs(0)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 9.81f, 25f, msToNs(260)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(340)))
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
        assertFalse(highDetector.onSample(0f, 19f, 0f, msToNs(260)))
        val highTriggered = highDetector.onSample(0f, 0f, 0f, msToNs(340))
        assertTrue("HIGH sensitivity should trigger on 19.0 m/s² chop sequence", highTriggered)
    }

    @Test
    fun retriggerWithoutCooldown_succeedsImmediately() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Complete 1st double chop
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(260)))
        assertTrue(detector.onSample(0f, 0f, 0f, msToNs(340)))

        // Immediate 2nd double chop attempt at 600ms (no cooldown suppression)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(600)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(680)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(860)))
        assertTrue("Second trigger without cooldown must succeed", detector.onSample(0f, 0f, 0f, msToNs(940)))
    }

    @Test
    fun lateralXDominantMotion_rejected() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Horizontal shake along X when phone is upright (linX = 25, linY = 0, gravity aligned with Y)
        assertFalse(detector.onSample(25f, 9.81f, 0f, msToNs(0)))
        assertFalse(detector.onSample(-25f, 9.81f, 0f, msToNs(80)))
        assertFalse(detector.onSample(25f, 9.81f, 0f, msToNs(260)))
        assertFalse(detector.onSample(-25f, 9.81f, 0f, msToNs(340)))
    }

    @Test
    fun settleCheck_afterTrigger_resets() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(260)))
        assertTrue(detector.onSample(0f, 0f, 0f, msToNs(340)))

        detector.reset()
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(400)))
    }

    @Test
    fun lastLinearMagnitude_reflectsFrozenGravityLinearAcceleration_andUpdatesDuringLockout() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertEquals(0f, detector.lastLinearMagnitude, 0.01f)

        // Active chop stroke (24.0 m/s² Y) - linear mag should be ~14.19 m/s² (24.0 - 9.81)
        detector.onSample(0f, 24.0f, 0f, msToNs(0))
        assertEquals(14.19f, detector.lastLinearMagnitude, 0.05f)

        // Repeat stroke to verify gravity did not drift upward towards 24 m/s²
        detector.onSample(0f, 24.0f, 0f, msToNs(20))
        assertEquals(14.19f, detector.lastLinearMagnitude, 0.05f)

        // Trigger axial wrist-twist gyro lockout
        detector.onGyroSample(gyroX = 1.0f, gyroY = 5.0f, gyroZ = 1.0f, timestampNs = msToNs(50))

        // Ingest sample within lockout window (returns false, but lastLinearMagnitude is still updated)
        val rejected = detector.onSample(0f, 24.0f, 0f, msToNs(100))
        assertFalse(rejected)
        assertEquals(14.19f, detector.lastLinearMagnitude, 0.05f)
    }

    @Test
    fun resetAll_clearsGravityInitializedSoNextRestingSampleReseedsImmediately() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Seed gravity in upright Y orientation
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertEquals(0f, detector.lastLinearMagnitude, 0.01f)

        // Simulate pocket/pause reset
        detector.resetAll()

        // Wake in a rotated 90-degree X orientation: must re-seed gravity on first sample (linMag == 0)
        assertFalse(detector.onSample(9.81f, 0f, 0f, msToNs(0)))
        assertEquals(0f, detector.lastLinearMagnitude, 0.01f)

        // Subsequent double chop in the new X orientation must trigger cleanly
        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(100)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(180)))
        assertFalse(detector.onSample(24f, 0f, 0f, msToNs(360)))
        assertTrue(detector.onSample(0f, 0f, 0f, msToNs(440)))
    }

    @Test
    fun timeoutBoundaries_resetDetectorAcrossEachStage() {
        // 1. First recoil timeout (> 320ms) resets to IDLE
        val d1 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        d1.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(d1.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(d1.onSample(0f, 0f, 0f, msToNs(325))) // > 320ms: expired
        assertFalse(d1.onSample(0f, 24f, 0f, msToNs(400)))
        assertFalse(d1.onSample(0f, 0f, 0f, msToNs(480)))

        // 2. First recoil -> second peak gap timeout (> 450ms) resets to IDLE
        val d2 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        d2.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(d2.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(d2.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(d2.onSample(0f, 24f, 0f, msToNs(540))) // 460ms since recoil 1 > 450ms
        assertFalse(d2.onSample(0f, 0f, 0f, msToNs(620)))

        // 3. Second recoil timeout (> 350ms) resets without triggering
        val d3 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        d3.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(d3.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(d3.onSample(0f, 0f, 0f, msToNs(80)))
        assertFalse(d3.onSample(0f, 24f, 0f, msToNs(260)))
        assertFalse(d3.onSample(0f, 0f, 0f, msToNs(620))) // 360ms > 350ms

        // 4. Too-early second peak (< 80ms from first peak) is rejected
        val d4 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        d4.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(d4.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(d4.onSample(0f, 0f, 0f, msToNs(30)))
        assertFalse(d4.onSample(0f, 24f, 0f, msToNs(70))) // 70ms < minGapNs (80ms)
        assertFalse(d4.onSample(0f, 0f, 0f, msToNs(140)))
    }

    @Test
    fun ratioAndAlignmentBoundaries_rejectWeakOrOppositeSecondStrokeAndWeakRecoil() {
        // 1. Weak recoil (< 20% of 11.5 = 2.3 m/s²) fails to advance past WAIT_FOR_FIRST_RECOIL
        val weakRecoilDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        weakRecoilDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(weakRecoilDetector.onSample(0f, 24f, 0f, msToNs(0)))
        // linY = 8.0 - 9.81 = -1.81 (|1.81| < 2.30)
        assertFalse(weakRecoilDetector.onSample(0f, 8.0f, 0f, msToNs(80)))
        assertFalse(weakRecoilDetector.onSample(0f, 24f, 0f, msToNs(260)))
        assertFalse(weakRecoilDetector.onSample(0f, 0f, 0f, msToNs(340)))

        // 2. Weak second peak (< 80% of 11.5 = 9.2 m/s²) does not advance to WAIT_FOR_SECOND_RECOIL
        val weakSecondDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        weakSecondDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(weakSecondDetector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(weakSecondDetector.onSample(0f, 0f, 0f, msToNs(80)))
        // linY = 18.0 - 9.81 = 8.19 (< 9.2)
        assertFalse(weakSecondDetector.onSample(0f, 18.0f, 0f, msToNs(260)))
        assertFalse(weakSecondDetector.onSample(0f, 0f, 0f, msToNs(340)))

        // 3. Opposite-direction second stroke (signedProj < 0.65 * linMag) is rejected
        val oppositeDirDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        oppositeDirDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        assertFalse(oppositeDirDetector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(oppositeDirDetector.onSample(0f, 0f, 0f, msToNs(80)))
        // Reverse Y peak (-15 m/s² -> linY = -24.81, opposite of dirY = +1)
        assertFalse(oppositeDirDetector.onSample(0f, -15f, 0f, msToNs(260)))
        assertFalse(oppositeDirDetector.onSample(0f, 20f, 0f, msToNs(340)))
    }
}
