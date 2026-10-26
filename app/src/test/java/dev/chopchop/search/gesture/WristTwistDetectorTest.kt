package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [WristTwistDetector] verifying axial Y-roll state transitions,
 * bidirectional twist sign handling, 4-phase return gating, timing windows,
 * pitch/yaw rejection, cooldown guards, and 90ms stillness rest resets.
 */
class WristTwistDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validDoubleWristTwist_mediumSensitivity_positiveInitial_triggersOnSecondReturn() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Twist 1 Outward at 0ms (+6.0 rad/s Y >= 5.0 rad/s threshold)
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(0)))

        // Return 1 Inward at 80ms (-3.0 rad/s Y <= -2.25 rad/s return threshold)
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(80)))

        // Twist 2 Outward at 220ms (+5.0 rad/s Y >= 4.25 rad/s, 140ms since return 1 <= 260ms)
        assertFalse(detector.onSample(0f, 5.0f, 0f, msToNs(220)))

        // Return 2 Inward at 300ms (-3.0 rad/s Y <= -2.25 rad/s within 260ms of peak 2)
        val triggered = detector.onSample(0f, -3.0f, 0f, msToNs(300))
        assertTrue("Expected double wrist twist to trigger on second inward return at 300ms", triggered)
    }

    @Test
    fun validDoubleWristTwist_mediumSensitivity_negativeInitial_triggersOnSecondReturn() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Twist 1 Outward in negative direction at 0ms (-6.0 rad/s Y)
        assertFalse(detector.onSample(0f, -6.0f, 0f, msToNs(0)))

        // Return 1 Inward in positive direction at 80ms (+3.0 rad/s Y)
        assertFalse(detector.onSample(0f, 3.0f, 0f, msToNs(80)))

        // Twist 2 Outward in negative direction at 220ms (-5.0 rad/s Y)
        assertFalse(detector.onSample(0f, -5.0f, 0f, msToNs(220)))

        // Return 2 Inward in positive direction at 300ms (+3.0 rad/s Y)
        val triggered = detector.onSample(0f, 3.0f, 0f, msToNs(300))
        assertTrue("Expected double wrist twist to trigger for negative starting flick direction", triggered)
    }

    @Test
    fun twoSeparateSingleTwistsWithPauseBetween_neverTriggers() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Single Twist 1: Outward at 0ms and Inward at 80ms
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(80)))

        // Wrist pauses rotation / comes to stillness (abs(gyroY) < 1.0 rad/s for >= 90ms)
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(120))) // Stillness starts
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(180)))
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(230))) // 110ms stillness -> reset to IDLE!

        // Much later at 380ms, user executes another single twist
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(380)))
        val secondStrokeReturn = detector.onSample(0f, -3.0f, 0f, msToNs(460))
        assertFalse("Second twist after rest pause must act as Twist 1, never completing double-twist", secondStrokeReturn)
    }

    @Test
    fun singleWristTwist_outAndBack_neverTriggers() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Twist 1 Outward at 0ms
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(0)))

        // Return 1 Inward at 80ms
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(80)))

        // Rest and settle at 200ms
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(200)))

        // Timeout expires after 800ms
        assertFalse(detector.onSample(0f, 0f, 0f, msToNs(900)))

        // Even another flick much later at 1200ms only starts Phase 1 again
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(1200)))
    }

    @Test
    fun pitchOrYawChopRotation_rejectedByAxialRollFilter() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Strong rotational motion around pitch (X) and yaw (Z) with moderate Y
        // gyroX = 8.0, gyroZ = 4.0 => pitchYawMag = ~8.94 rad/s
        // gyroY = 5.0 rad/s => 5.0 < 8.94 * 0.90 = ~8.05 rad/s
        assertFalse(detector.onSample(8.0f, 5.0f, 4.0f, msToNs(0)))
        assertFalse(detector.onSample(8.0f, -3.0f, 4.0f, msToNs(80)))
        assertFalse(detector.onSample(8.0f, 5.0f, 4.0f, msToNs(220)))
        assertFalse(detector.onSample(8.0f, -3.0f, 4.0f, msToNs(300)))
    }

    @Test
    fun sensitivityLevels_enforceRespectiveAngularVelocityThresholds() {
        val lowDetector = WristTwistDetector(sensitivity = GestureSensitivity.LOW) // 7.0 rad/s
        val medDetector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM) // 5.0 rad/s
        val highDetector = WristTwistDetector(sensitivity = GestureSensitivity.HIGH) // 3.5 rad/s

        // 4.0 rad/s flick:
        // - Ignored by LOW (needs 7.0)
        // - Ignored by MEDIUM (needs 5.0)
        // - Accepted by HIGH (needs 3.5)
        assertFalse(lowDetector.onSample(0f, 4.0f, 0f, msToNs(0)))
        assertFalse(medDetector.onSample(0f, 4.0f, 0f, msToNs(0)))
        assertFalse(highDetector.onSample(0f, 4.0f, 0f, msToNs(0)))

        // High proceeds through remaining phases with 4.0 / -2.0 / 3.5 / -2.0
        assertFalse(highDetector.onSample(0f, -2.0f, 0f, msToNs(80)))
        assertFalse(highDetector.onSample(0f, 3.5f, 0f, msToNs(200)))
        val highTriggered = highDetector.onSample(0f, -2.0f, 0f, msToNs(270))
        assertTrue("HIGH sensitivity should trigger on 4.0/3.5 rad/s twist sequence", highTriggered)

        // On MEDIUM, 4.0 rad/s didn't even enter Phase 1, so follow-up sequence will not trigger
        assertFalse(medDetector.onSample(0f, -2.0f, 0f, msToNs(80)))
        assertFalse(medDetector.onSample(0f, 3.5f, 0f, msToNs(200)))
        assertFalse(medDetector.onSample(0f, -2.0f, 0f, msToNs(270)))
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Complete 1st double wrist twist
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(80)))
        assertFalse(detector.onSample(0f, 5.0f, 0f, msToNs(220)))
        assertTrue(detector.onSample(0f, -3.0f, 0f, msToNs(300)))

        // Immediate 2nd double wrist twist starting at 600ms (within 1500ms cooldown)
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(600)))
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(680)))
        assertFalse(detector.onSample(0f, 5.0f, 0f, msToNs(800)))
        assertFalse("Second trigger within 1500ms cooldown must be suppressed", detector.onSample(0f, -3.0f, 0f, msToNs(880)))

        // 3rd double wrist twist after cooldown expires (at 2000ms > 300ms + 1500ms)
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(2000)))
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(2080)))
        assertFalse(detector.onSample(0f, 5.0f, 0f, msToNs(2220)))
        assertTrue("Trigger after cooldown expiration must succeed", detector.onSample(0f, -3.0f, 0f, msToNs(2300)))
    }

    @Test
    fun secondReturnTimeout_resetsState() {
        val detector = WristTwistDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Twist 1 and Return 1
        assertFalse(detector.onSample(0f, 6.0f, 0f, msToNs(0)))
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(80)))

        // Twist 2 at 200ms
        assertFalse(detector.onSample(0f, 5.0f, 0f, msToNs(200)))

        // Return 2 delayed until 500ms (300ms after twist 2 > 260ms MAX_RETURN_WAIT_NS)
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(500)))

        // State should have reset to IDLE, so returning inward at 520ms produces false
        assertFalse(detector.onSample(0f, -3.0f, 0f, msToNs(520)))
    }
}
