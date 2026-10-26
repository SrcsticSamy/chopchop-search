package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/**
 * Unit tests for [DoubleChopDetector] verifying DSP state transitions, timing gates,
 * sensitivity thresholds, and false-positive immunity.
 */
class DoubleChopDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validDoubleChop_mediumSensitivity_triggersOnSecondPeak() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Peak 1 at 0ms (24 m/s² exceeds MEDIUM threshold of 22 m/s²)
        assertFalse(detector.onSample(0f, 24f, 0f, msToNs(0)))

        // Valley at 100ms (9.8 m/s² is well below valley threshold of 22 * 0.6 = 13.2 m/s²)
        assertFalse(detector.onSample(0f, 9.8f, 0f, msToNs(100)))

        // Peak 2 at 300ms (within 200ms..550ms window)
        val triggered = detector.onSample(0f, 24f, 0f, msToNs(300))
        assertTrue("Expected double-chop to trigger on second peak at 300ms", triggered)
    }

    @Test
    fun singleChop_neverTriggers() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Peak at 0ms
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(0)))

        // Followed by normal gravity up to 1000ms
        for (ms in 20L..1000L step 20L) {
            val triggered = detector.onSample(0f, 9.8f, 0f, msToNs(ms))
            assertFalse("Single chop must never trigger", triggered)
        }
    }

    @Test
    fun sustainedHighAccelerationWithoutValley_doesNotTrigger() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Continuous 25 m/s² samples without dropping below valley threshold (13.2 m/s²)
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(100)))
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(250)))
        assertFalse(detector.onSample(0f, 25f, 0f, msToNs(350)))
    }

    @Test
    fun secondChopTooEarlyOrTooLate_doesNotTrigger() {
        // Case A: Too early (< 200ms)
        val earlyDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        earlyDetector.onSample(0f, 24f, 0f, msToNs(0))
        earlyDetector.onSample(0f, 8f, 0f, msToNs(50))
        val earlyTrigger = earlyDetector.onSample(0f, 24f, 0f, msToNs(100))
        assertFalse("Second peak at 100ms (< 200ms) must not trigger", earlyTrigger)

        // Case B: Too late (> 550ms)
        val lateDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        lateDetector.onSample(0f, 24f, 0f, msToNs(0))
        lateDetector.onSample(0f, 8f, 0f, msToNs(100))
        val lateTrigger = lateDetector.onSample(0f, 24f, 0f, msToNs(700))
        assertFalse("Second peak at 700ms (> 550ms) must not trigger", lateTrigger)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // First valid double chop: 0ms -> 100ms (valley) -> 300ms (peak 2)
        detector.onSample(0f, 24f, 0f, msToNs(0))
        detector.onSample(0f, 9.8f, 0f, msToNs(100))
        val firstTrigger = detector.onSample(0f, 24f, 0f, msToNs(300))
        assertTrue("First double-chop at 300ms must trigger", firstTrigger)

        // Second double chop attempted at 800ms..1100ms (within 1500ms cooldown)
        detector.onSample(0f, 24f, 0f, msToNs(800))
        detector.onSample(0f, 9.8f, 0f, msToNs(900))
        val secondTrigger = detector.onSample(0f, 24f, 0f, msToNs(1100))
        assertFalse("Second double-chop within 1500ms cooldown must be suppressed", secondTrigger)

        // Third double chop attempted at 1900ms..2200ms (after 1500ms cooldown: 300ms + 1500ms = 1800ms)
        detector.onSample(0f, 24f, 0f, msToNs(1900))
        detector.onSample(0f, 9.8f, 0f, msToNs(2000))
        val thirdTrigger = detector.onSample(0f, 24f, 0f, msToNs(2200))
        assertTrue("Third double-chop after cooldown expiration must trigger", thirdTrigger)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveThresholdsAndWindows() {
        // High sensitivity (16 m/s² threshold) triggers at 18 m/s²
        val highDetector = DoubleChopDetector(sensitivity = GestureSensitivity.HIGH)
        highDetector.onSample(0f, 18f, 0f, msToNs(0))
        highDetector.onSample(0f, 8.0f, 0f, msToNs(100))
        val highTrigger = highDetector.onSample(0f, 18f, 0f, msToNs(300))
        assertTrue("HIGH sensitivity must trigger at 18 m/s²", highTrigger)

        // Medium sensitivity (22 m/s² threshold) fails at 18 m/s²
        val mediumDetector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)
        mediumDetector.onSample(0f, 18f, 0f, msToNs(0))
        mediumDetector.onSample(0f, 8.0f, 0f, msToNs(100))
        val mediumFail = mediumDetector.onSample(0f, 18f, 0f, msToNs(300))
        assertFalse("MEDIUM sensitivity must fail at 18 m/s²", mediumFail)

        // Medium triggers at 25 m/s²
        mediumDetector.reset()
        mediumDetector.onSample(0f, 25f, 0f, msToNs(0))
        mediumDetector.onSample(0f, 8.0f, 0f, msToNs(100))
        val mediumTrigger = mediumDetector.onSample(0f, 25f, 0f, msToNs(300))
        assertTrue("MEDIUM sensitivity must trigger at 25 m/s²", mediumTrigger)

        // Low sensitivity (28 m/s² threshold) fails at 25 m/s²
        val lowDetector = DoubleChopDetector(sensitivity = GestureSensitivity.LOW)
        lowDetector.onSample(0f, 25f, 0f, msToNs(0))
        lowDetector.onSample(0f, 8.0f, 0f, msToNs(100))
        val lowFail = lowDetector.onSample(0f, 25f, 0f, msToNs(300))
        assertFalse("LOW sensitivity must fail at 25 m/s²", lowFail)
    }

    @Test
    fun walkingAndDeskPlacementTrace_producesZeroFalsePositives() {
        val detector = DoubleChopDetector(sensitivity = GestureSensitivity.MEDIUM)

        // 60 seconds of walking & desk oscillations: 50Hz = sample every 20ms = 3000 samples
        // Walking acceleration oscillation typically between 9.8f - 4.0f and 9.8f + 4.5f (5.8m/s² to 14.3m/s²)
        var triggerCount = 0
        for (i in 0 until 3000) {
            val tMs = i * 20L
            val tSec = tMs / 1000.0
            // Simulated walking rhythm (~2Hz vertical bounce)
            val walkingBounce = 9.8f + 3.5f * sin(2.0 * Math.PI * 2.0 * tSec).toFloat()
            val lateralSway = 1.2f * sin(2.0 * Math.PI * 1.0 * tSec).toFloat()

            if (detector.onSample(lateralSway, walkingBounce, 0f, msToNs(tMs))) {
                triggerCount++
            }
        }

        assertTrue("Simulated walking trace must produce 0 false triggers, got $triggerCount", triggerCount == 0)
    }
}
