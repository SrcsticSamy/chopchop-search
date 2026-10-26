package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/**
 * Unit tests for [DoubleChopDetector] verifying blade-plane and gravity-aligned DSP state transitions,
 * recoil gates, timing windows, tuned sensitivity thresholds, knife-angle chops, and axial roll rejection.
 */
class DoubleChopDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validDoubleChop_mediumSensitivity_triggersOnSecondPeak() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Chop 1: Downward peak at 0ms (+24 m/s² Y, linear dynamic = +14.19 m/s² > 11.5 m/s²)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))

        // Chop 1: Upward recoil at 100ms (0 m/s² Y, linear dynamic = -9.81 m/s² <= -2.875 m/s²)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(100)))

        // Chop 2: Downward peak at 300ms (+24 m/s² Y, within 105ms..750ms window) -> enters WAIT_FOR_SECOND_RECOIL
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(300)))

        // Chop 2: Upward recoil at 350ms (0 m/s² Y) -> confirms true double chop!
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("Expected double-chop to trigger on confirmed second stroke upward recoil at 350ms", triggered)
    }

    @Test
    fun singleChop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Phase 1: Downward acceleration of single chop at 0ms (+25 m/s² Y)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(0)))

        // Phase 2: Bottom reversal upward at 80ms (0 m/s² Y)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(80)))

        // Phase 3: Top braking deceleration stop at 200ms (+25 m/s² Y)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(200)))

        // After braking at the top, the hand comes to rest at 9.81 m/s² (no second bottom reversal occurs)
        for (ms in 220L..600L step 20L) {
            val triggered = detector.onSample(0f, 9.81f, 0f, msToNs(ms))
            assertFalse("Single chop with braking deceleration at top must never trigger", triggered)
        }
    }

    @Test
    fun sustainedHighAccelerationWithoutValley_doesNotTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Continuous +24 m/s² samples without upward recoil (never drops below -recoilThreshold)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(100)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(250)))
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(350)))
    }

    @Test
    fun secondChopTooEarlyOrTooLate_doesNotTrigger() {
        // Case A: Too early (< 105ms)
        val earlyDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        earlyDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        earlyDetector.onSample(0f, 24f, 0f, msToNs(0))
        earlyDetector.onSample(0f, 0f, 0f, msToNs(40))
        earlyDetector.onSample(0f, 24f, 0f, msToNs(80))
        val earlyTrigger = earlyDetector.onSample(0f, 0f, 0f, msToNs(100))
        assertFalse("Second stroke at 80ms (< 105ms) must not trigger", earlyTrigger)

        // Case B: Too late (> 750ms)
        val lateDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        lateDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        lateDetector.onSample(0f, 24f, 0f, msToNs(0))
        lateDetector.onSample(0f, 0f, 0f, msToNs(100))
        lateDetector.onSample(0f, 24f, 0f, msToNs(850))
        val lateTrigger = lateDetector.onSample(0f, 0f, 0f, msToNs(900))
        assertFalse("Second stroke at 850ms (> 750ms) must not trigger", lateTrigger)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // First valid double chop: 0ms -> 100ms -> 300ms -> 350ms
        detector.onSample(0f, 24f, 0f, msToNs(0))
        detector.onSample(0f, 0f, 0f, msToNs(100))
        detector.onSample(0f, 24f, 0f, msToNs(300))
        val firstTrigger = detector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("First double-chop at 350ms must trigger", firstTrigger)

        // Second double chop attempted at 800ms..1150ms (within 1500ms cooldown: 350ms + 1500ms = 1850ms)
        detector.onSample(0f, 24f, 0f, msToNs(800))
        detector.onSample(0f, 0f, 0f, msToNs(900))
        detector.onSample(0f, 24f, 0f, msToNs(1100))
        val secondTrigger = detector.onSample(0f, 0f, 0f, msToNs(1150))
        assertFalse("Second double-chop within cooldown must be suppressed", secondTrigger)

        // Third double chop attempted at 1900ms..2250ms (after cooldown expiration)
        detector.onSample(0f, 24f, 0f, msToNs(1900))
        detector.onSample(0f, 0f, 0f, msToNs(2000))
        detector.onSample(0f, 24f, 0f, msToNs(2200))
        val thirdTrigger = detector.onSample(0f, 0f, 0f, msToNs(2250))
        assertTrue("Third double-chop after cooldown expiration must trigger", thirdTrigger)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveThresholdsAndWindows() {
        // High sensitivity (8.0 m/s² linear threshold) triggers with +19.5 m/s² Y (linY = 9.69 m/s²)
        val highDetector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        highDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        highDetector.onSample(0f, 19.5f, 0f, msToNs(0))
        highDetector.onSample(0f, 0f, 0f, msToNs(100))
        highDetector.onSample(0f, 19.5f, 0f, msToNs(300))
        val highTrigger = highDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("HIGH sensitivity must trigger at 19.5 m/s² (9.69 m/s² linear)", highTrigger)

        // Medium sensitivity (11.5 m/s² linear threshold) fails with +19.5 m/s² Y (linY = 9.69 m/s²)
        val mediumDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        mediumDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        mediumDetector.onSample(0f, 19.5f, 0f, msToNs(0))
        mediumDetector.onSample(0f, 0f, 0f, msToNs(100))
        mediumDetector.onSample(0f, 19.5f, 0f, msToNs(300))
        val mediumFail = mediumDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertFalse("MEDIUM sensitivity must fail at 19.5 m/s² (below 11.5 m/s²)", mediumFail)

        // Medium sensitivity triggers with +24 m/s² Y (linY = 14.19 m/s² >= 11.5 m/s²)
        val mediumDetector2 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        mediumDetector2.onSample(0f, 9.81f, 0f, msToNs(-100))
        mediumDetector2.onSample(0f, 24f, 0f, msToNs(0))
        mediumDetector2.onSample(0f, 0f, 0f, msToNs(100))
        mediumDetector2.onSample(0f, 24f, 0f, msToNs(300))
        val mediumTrigger = mediumDetector2.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("MEDIUM sensitivity must trigger at 24 m/s²", mediumTrigger)

        // Low sensitivity (16.0 m/s² linear threshold) fails with +24 m/s² Y (linY = 14.19 m/s² < 16.0 m/s²)
        val lowDetector = DoubleChopDetector(sensitivity = GestureSensitivity.LOW)
        lowDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        lowDetector.onSample(0f, 24f, 0f, msToNs(0))
        lowDetector.onSample(0f, 0f, 0f, msToNs(100))
        lowDetector.onSample(0f, 24f, 0f, msToNs(300))
        val lowFail = lowDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertFalse("LOW sensitivity must fail at 24 m/s² (below 16.0 m/s²)", lowFail)

        // Low sensitivity triggers with +28 m/s² Y (linY = 18.19 m/s² >= 16.0 m/s²)
        val lowDetector2 = DoubleChopDetector(sensitivity = GestureSensitivity.LOW)
        lowDetector2.onSample(0f, 9.81f, 0f, msToNs(-100))
        lowDetector2.onSample(0f, 28f, 0f, msToNs(0))
        lowDetector2.onSample(0f, 0f, 0f, msToNs(100))
        lowDetector2.onSample(0f, 28f, 0f, msToNs(300))
        val lowTrigger = lowDetector2.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("LOW sensitivity must trigger at 28 m/s²", lowTrigger)
    }

    @Test
    fun knifeAngleChop_45DegreeAnd90DegreeSideEdge_triggersCleanly() {
        // Part A: 45-degree diagonal knife angle (gravity split evenly across X and Y: 6.936 m/s² each)
        val knife45Detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        knife45Detector.onSample(6.936f, 6.936f, 0f, msToNs(-100))

        // Downward chop 1 along 45-degree diagonal gravity vector
        assertFalse(knife45Detector.onSample(6.936f + 10.0f, 6.936f + 10.0f, 0f, msToNs(0)))
        // Recoil 1 upward along opposite diagonal
        assertFalse(knife45Detector.onSample(6.936f - 3.0f, 6.936f - 3.0f, 0f, msToNs(100)))
        // Downward chop 2
        assertFalse(knife45Detector.onSample(6.936f + 10.0f, 6.936f + 10.0f, 0f, msToNs(300)))
        // Recoil 2 upward
        val trigger45 = knife45Detector.onSample(6.936f - 3.0f, 6.936f - 3.0f, 0f, msToNs(350))
        assertTrue("45-degree knife angle chop must trigger cleanly", trigger45)

        // Part B: 90-degree side-edge cleaver chop (holding phone in landscape-cleaver grip: gravity along X)
        val cleaverDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        cleaverDetector.onSample(9.81f, 0f, 0f, msToNs(-100))

        // Downward chop 1 along side edge X
        assertFalse(cleaverDetector.onSample(24.0f, 0f, 0f, msToNs(0)))
        // Recoil 1 upward
        assertFalse(cleaverDetector.onSample(0f, 0f, 0f, msToNs(100)))
        // Downward chop 2
        assertFalse(cleaverDetector.onSample(24.0f, 0f, 0f, msToNs(300)))
        // Recoil 2 upward
        val triggerCleaver = cleaverDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("90-degree side-edge cleaver chop must trigger cleanly", triggerCleaver)
    }

    @Test
    fun axialGyroWristTwist_suppressesDoubleChop() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Axial doorknob roll (gyroY = 6.0 rad/s dominant over pitch/yaw)
        detector.onGyroSample(gyroX = 1.0f, gyroY = 6.0f, gyroZ = 1.0f, timestampNs = msToNs(0))

        // Attempted chop within 180ms lockout must be rejected
        val suppressed = detector.onSample(0f, 20f, 0f, msToNs(50))
        assertFalse("Axial wrist twist roll must lock out double chop detection", suppressed)

        // Conversely, a knife-edge chop hinge (gyroZ dominant, gyroY small) must NOT lock out
        val knifeHingeDetector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        knifeHingeDetector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Knife chop hinges around Z or X, so gyroY is minimal
        knifeHingeDetector.onGyroSample(gyroX = 0.5f, gyroY = 0.5f, gyroZ = 6.0f, timestampNs = msToNs(0))

        assertFalse(knifeHingeDetector.onSample(0f, 20f, 0f, msToNs(0)))
        assertFalse(knifeHingeDetector.onSample(0f, 0f, 0f, msToNs(100)))
        assertFalse(knifeHingeDetector.onSample(0f, 20f, 0f, msToNs(300)))
        val knifeTriggered = knifeHingeDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("Knife-edge chop with pitch/yaw hinge must trigger cleanly", knifeTriggered)
    }

    @Test
    fun walkingAndDeskPlacementTrace_producesZeroFalsePositives() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // 60 seconds of walking & desk oscillations: 50Hz = sample every 20ms = 3000 samples
        var triggerCount = 0
        for (i in 0 until 3000) {
            val tMs = i * 20L
            val tSec = tMs / 1000.0
            val walkingBounce = 9.81f + 3.5f * sin(2.0 * Math.PI * 2.0 * tSec).toFloat()
            val lateralSway = 1.2f * sin(2.0 * Math.PI * 1.0 * tSec).toFloat()

            if (detector.onSample(lateralSway, walkingBounce, 0f, msToNs(tMs))) {
                triggerCount++
            }
        }

        assertTrue("Simulated walking trace must produce 0 false triggers, got $triggerCount", triggerCount == 0)
    }

    @Test
    fun singleFastHandMoveStartAndStop_doesNotFalseTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Start of single hand movement: +32 m/s² Y at 0ms
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(0)))

        // Cruising: 9.81 m/s² Y at 100ms
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(100)))

        // Braking stop (opposite direction impulse): -15 m/s² Y at 250ms
        assertFalse(detector.onSample(0f, -15f, 0f, msToNs(250)))

        // Hand comes to rest at 9.81 m/s² from 300ms to 600ms
        for (ms in 300L..600L step 20L) {
            val triggered = detector.onSample(0f, 9.81f, 0f, msToNs(ms))
            assertFalse("Single hand swing start+stop must not trigger double chop", triggered)
        }
    }

    @Test
    fun zAxisFlatDropOrScreenSlap_doesNotFalseTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Spike 1: Strong Z-axis impact (e.g., slamming phone on desk or hard screen slap)
        assertFalse(detector.onSample(0f, 9.81f, 35f, msToNs(0)))
        assertFalse(detector.onSample(0f, 9.81f, -15f, msToNs(100)))

        // Spike 2: Second Z-axis impact
        assertFalse(detector.onSample(0f, 9.81f, 35f, msToNs(300)))
        val triggered = detector.onSample(0f, 9.81f, -15f, msToNs(350))

        assertFalse("Z-axis perpendicular impacts must be rejected by blade-plane filter", triggered)
    }
}
