package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/**
 * Unit tests for [DoubleChopDetector] verifying gravity-compensated directional DSP state transitions,
 * recoil gates, timing windows, sensitivity thresholds, and anti-false-positive regressions.
 */
class DoubleChopDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validDoubleChop_mediumSensitivity_triggersOnSecondPeak() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Chop 1: Downward peak at 0ms (+32 m/s² Y, linear dynamic = +22.19 m/s² > 19.8 m/s²)
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(0)))

        // Chop 1: Upward recoil at 100ms (0 m/s² Y, linear dynamic = -9.81 m/s² <= -6.93 m/s²)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(100)))

        // Chop 2: Downward peak at 300ms (+32 m/s² Y, within 150ms..550ms window)
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(300)))

        // Chop 2: Upward recoil/settle at 350ms (0 m/s² Y)
        val triggered = detector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("Expected double-chop to trigger on completed second stroke recoil at 350ms", triggered)
    }

    @Test
    fun singleChop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Single peak at 0ms followed by recoil at 100ms
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(100)))

        // Followed by normal gravity rest up to 1000ms
        for (ms in 120L..1000L step 20L) {
            val triggered = detector.onSample(0f, 9.81f, 0f, msToNs(ms))
            assertFalse("Single chop without second stroke must never trigger", triggered)
        }
    }

    @Test
    fun sustainedHighAccelerationWithoutValley_doesNotTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Continuous +32 m/s² samples without upward recoil (never drops below -recoilThreshold)
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(100)))
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(250)))
        assertFalse(detector.onSample(0f, 32f, 0f, msToNs(350)))
    }

    @Test
    fun secondChopTooEarlyOrTooLate_doesNotTrigger() {
        // Case A: Too early (< 150ms)
        val earlyDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        earlyDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        earlyDetector.onSample(0f, 32f, 0f, msToNs(0))
        earlyDetector.onSample(0f, 0f, 0f, msToNs(50))
        earlyDetector.onSample(0f, 32f, 0f, msToNs(100))
        val earlyTrigger = earlyDetector.onSample(0f, 0f, 0f, msToNs(130))
        assertFalse("Second stroke at 100ms (< 150ms) must not trigger", earlyTrigger)

        // Case B: Too late (> 550ms)
        val lateDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        lateDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        lateDetector.onSample(0f, 32f, 0f, msToNs(0))
        lateDetector.onSample(0f, 0f, 0f, msToNs(100))
        lateDetector.onSample(0f, 32f, 0f, msToNs(700))
        val lateTrigger = lateDetector.onSample(0f, 0f, 0f, msToNs(750))
        assertFalse("Second stroke at 700ms (> 550ms) must not trigger", lateTrigger)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // First valid double chop: 0ms -> 100ms -> 300ms -> 350ms
        detector.onSample(0f, 32f, 0f, msToNs(0))
        detector.onSample(0f, 0f, 0f, msToNs(100))
        detector.onSample(0f, 32f, 0f, msToNs(300))
        val firstTrigger = detector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("First double-chop at 350ms must trigger", firstTrigger)

        // Second double chop attempted at 800ms..1150ms (within 1500ms cooldown: 350ms + 1500ms = 1850ms)
        detector.onSample(0f, 32f, 0f, msToNs(800))
        detector.onSample(0f, 0f, 0f, msToNs(900))
        detector.onSample(0f, 32f, 0f, msToNs(1100))
        val secondTrigger = detector.onSample(0f, 0f, 0f, msToNs(1150))
        assertFalse("Second double-chop within cooldown must be suppressed", secondTrigger)

        // Third double chop attempted at 1900ms..2250ms (after cooldown expiration)
        detector.onSample(0f, 32f, 0f, msToNs(1900))
        detector.onSample(0f, 0f, 0f, msToNs(2000))
        detector.onSample(0f, 32f, 0f, msToNs(2200))
        val thirdTrigger = detector.onSample(0f, 0f, 0f, msToNs(2250))
        assertTrue("Third double-chop after cooldown expiration must trigger", thirdTrigger)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveThresholdsAndWindows() {
        // High sensitivity (14.4 m/s² linear threshold) triggers with +26 m/s² Y (linY = 16.19 m/s²)
        val highDetector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        highDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        highDetector.onSample(0f, 26f, 0f, msToNs(0))
        highDetector.onSample(0f, 0f, 0f, msToNs(100))
        highDetector.onSample(0f, 26f, 0f, msToNs(300))
        val highTrigger = highDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("HIGH sensitivity must trigger at 26 m/s²", highTrigger)

        // Medium sensitivity (19.8 m/s² linear threshold) fails with +26 m/s² Y
        val mediumDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        mediumDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        mediumDetector.onSample(0f, 26f, 0f, msToNs(0))
        mediumDetector.onSample(0f, 0f, 0f, msToNs(100))
        mediumDetector.onSample(0f, 26f, 0f, msToNs(300))
        val mediumFail = mediumDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertFalse("MEDIUM sensitivity must fail at 26 m/s²", mediumFail)

        // Medium sensitivity triggers with +32 m/s² Y (linY = 22.19 m/s²)
        val mediumDetector2 = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        mediumDetector2.onSample(0f, 9.81f, 0f, msToNs(-100))
        mediumDetector2.onSample(0f, 32f, 0f, msToNs(0))
        mediumDetector2.onSample(0f, 0f, 0f, msToNs(100))
        mediumDetector2.onSample(0f, 32f, 0f, msToNs(300))
        val mediumTrigger = mediumDetector2.onSample(0f, 0f, 0f, msToNs(350))
        assertTrue("MEDIUM sensitivity must trigger at 32 m/s²", mediumTrigger)

        // Low sensitivity (25.2 m/s² linear threshold) fails with +32 m/s² Y
        val lowDetector = DoubleChopDetector(sensitivity = GestureSensitivity.LOW)
        lowDetector.onSample(0f, 9.81f, 0f, msToNs(-100))
        lowDetector.onSample(0f, 32f, 0f, msToNs(0))
        lowDetector.onSample(0f, 0f, 0f, msToNs(100))
        lowDetector.onSample(0f, 32f, 0f, msToNs(300))
        val lowFail = lowDetector.onSample(0f, 0f, 0f, msToNs(350))
        assertFalse("LOW sensitivity must fail at 32 m/s²", lowFail)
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

        assertFalse("Z-axis perpendicular impacts must be rejected by chop-plane filter", triggered)
    }

    @Test
    fun wristTwistGravityRotation_doesNotFalseTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        detector.onSample(0f, 9.81f, 0f, msToNs(-100))

        // Twist 1: rotate from Y to X (rawMag = sqrt(11.5^2 + 4.0^2) ≈ 12.18 m/s²)
        assertFalse(detector.onSample(11.5f, 4.0f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 9.81f, 0f, msToNs(100)))

        // Twist 2: rotate again
        assertFalse(detector.onSample(11.5f, 4.0f, 0f, msToNs(300)))
        val triggered = detector.onSample(0f, 9.81f, 0f, msToNs(350))

        assertFalse("Wrist twists without true inertial dynamic excursion must not trigger", triggered)
    }
}
