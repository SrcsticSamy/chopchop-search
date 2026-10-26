package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [QuickFlipDetector] verifying gyroscope integrated ~180° rotation angle,
 * minimum angular velocity speed thresholds, accelerometer face-up/down verification,
 * slow turn rejection, 90° wrist-twist rejection, and cooldown guards.
 */
class QuickFlipDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun valid180DegreeQuickFlip_withAdequateSpeed_triggersOnReturn() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline: Phone face-up at 0ms (accelZ = 9.81 m/s²)
        assertFalse(detector.onAccelSample(0f, 0f, 9.81f, msToNs(0)))

        // Flip-Down stroke: 10 samples of 40ms at 8.0 rad/s = ~3.2 rad (~183° rotation >= 2.40 rad)
        var timeMs = 40L
        for (i in 0 until 10) {
            assertFalse(detector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        // Accelerometer verifies screen reached face-down (accelZ = -9.5 m/s² <= -5.0)
        assertFalse(detector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs)))

        // Reversal sample: hand reverses rotation direction (gyroX <= -2.0 rad/s)
        assertFalse(detector.onGyroSample(-7.0f, 0f, 0f, msToNs(timeMs)))
        timeMs += 40L

        // Return Flip-Up stroke: 10 samples of 40ms at -8.0 rad/s = ~3.2 rad back
        for (i in 0 until 10) {
            assertFalse(detector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }

        // Screen returned to face-up orientation (accelZ = 9.81 m/s² >= 4.5) triggers gesture!
        val triggered = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertTrue("Quick flip completing genuine 180° out and 180° back must trigger", triggered)
    }

    @Test
    fun ninetyDegreeSimpleTwist_rejectedBy180DegreeAngleRequirement() {
        // Even on HIGH sensitivity (needs 2.15 rad / 123°), a 90° wrist twist (~1.28 rad / 73°) must NEVER trigger
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH)

        highDetector.onAccelSample(0f, 0f, 9.81f, msToNs(0))

        // Rotate only 90°: 4 samples of 40ms at 8.0 rad/s = 1.28 rad
        var timeMs = 40L
        for (i in 0 until 4) {
            assertFalse(highDetector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        // Even if linear accel spike drove accelZ down
        highDetector.onAccelSample(0f, 0f, -8.0f, msToNs(timeMs))

        // Reversal: hand reverses back
        assertFalse(highDetector.onGyroSample(-7.0f, 0f, 0f, msToNs(timeMs)))
        timeMs += 40L

        // Return stroke back
        for (i in 0 until 4) {
            assertFalse(highDetector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        val triggered = highDetector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertFalse("90° partial twist without full 180° rotation must be rejected", triggered)
    }

    @Test
    fun slow180DegreeFlip_rejectedBySpeedAndDurationConstraints() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM) // needs >= 5.8 rad/s

        detector.onAccelSample(0f, 0f, 9.81f, msToNs(0))

        // Slow rotation at only 3.5 rad/s
        var timeMs = 40L
        for (i in 0 until 18) {
            assertFalse(detector.onGyroSample(3.5f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        detector.onAccelSample(0f, 0f, -9.0f, msToNs(timeMs))

        // Reversal
        assertFalse(detector.onGyroSample(-3.0f, 0f, 0f, msToNs(timeMs)))
        timeMs += 40L

        for (i in 0 until 18) {
            assertFalse(detector.onGyroSample(-3.5f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        val triggered = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertFalse("Slow flip failing minimum angular speed gate must be rejected", triggered)
    }

    @Test
    fun placingPhoneFaceDownOnDeskAndPickingUpLater_neverTriggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        detector.onAccelSample(0f, 0f, 9.81f, msToNs(0))

        // Flip down
        var timeMs = 40L
        for (i in 0 until 10) {
            assertFalse(detector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        detector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))

        // Sits on desk for 1.2s (> 550ms maxPhaseDurationNs without reversal): times out
        timeMs += 1200L
        assertFalse(detector.onGyroSample(0f, 0f, 0f, msToNs(timeMs)))

        // User picks up phone later and flips it back up
        timeMs += 40L
        for (i in 0 until 10) {
            assertFalse(detector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }
        val triggered = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertFalse("Picking up phone after leaving it face-down on desk must never trigger", triggered)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveAngleAndSpeedThresholds() {
        val lowDetector = QuickFlipDetector(sensitivity = GestureSensitivity.LOW) // angle >= 2.65, speed >= 7.5
        val medDetector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM) // angle >= 2.40, speed >= 5.8
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH) // angle >= 2.15, speed >= 4.5

        lowDetector.onAccelSample(0f, 0f, 9.81f, msToNs(0))
        medDetector.onAccelSample(0f, 0f, 9.81f, msToNs(0))
        highDetector.onAccelSample(0f, 0f, 9.81f, msToNs(0))

        // Flip stroke of 11 samples * 40ms at 5.2 rad/s = 2.288 rad (~131°):
        // - Ignored by LOW (needs angle >= 2.65, speed >= 7.5)
        // - Ignored by MEDIUM (needs angle >= 2.40, speed >= 5.8)
        // - Accepted by HIGH (needs angle >= 2.15, speed >= 4.5)
        var timeMs = 40L
        for (i in 0 until 11) {
            assertFalse(lowDetector.onGyroSample(5.2f, 0f, 0f, msToNs(timeMs)))
            assertFalse(medDetector.onGyroSample(5.2f, 0f, 0f, msToNs(timeMs)))
            assertFalse(highDetector.onGyroSample(5.2f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }

        lowDetector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))
        medDetector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))
        highDetector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))

        // Reversal
        assertFalse(lowDetector.onGyroSample(-5.0f, 0f, 0f, msToNs(timeMs)))
        assertFalse(medDetector.onGyroSample(-5.0f, 0f, 0f, msToNs(timeMs)))
        assertFalse(highDetector.onGyroSample(-5.0f, 0f, 0f, msToNs(timeMs)))
        timeMs += 40L

        // Return stroke: 11 samples of 40ms at -5.2 rad/s
        for (i in 0 until 11) {
            assertFalse(lowDetector.onGyroSample(-5.2f, 0f, 0f, msToNs(timeMs)))
            assertFalse(medDetector.onGyroSample(-5.2f, 0f, 0f, msToNs(timeMs)))
            assertFalse(highDetector.onGyroSample(-5.2f, 0f, 0f, msToNs(timeMs)))
            timeMs += 40L
        }

        assertFalse("LOW must reject 2.28 rad / 5.2 rad/s flip", lowDetector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs)))
        assertFalse("MEDIUM must reject 2.28 rad / 5.2 rad/s flip", medDetector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs)))
        assertTrue("HIGH must trigger on 2.28 rad / 5.2 rad/s flip", highDetector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs)))
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Valid flip 1
        detector.onAccelSample(0f, 0f, 9.81f, msToNs(0))
        var timeMs = 40L
        for (i in 0 until 10) {
            detector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        detector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))
        detector.onGyroSample(-7.0f, 0f, 0f, msToNs(timeMs))
        timeMs += 40L

        for (i in 0 until 10) {
            detector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        val firstTrigger = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertTrue("First flip must trigger", firstTrigger)

        // Attempt 2nd flip within 1500ms cooldown (timeMs ~900ms)
        timeMs += 100L
        detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        timeMs += 40L
        for (i in 0 until 10) {
            detector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        detector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))
        detector.onGyroSample(-7.0f, 0f, 0f, msToNs(timeMs))
        timeMs += 40L
        for (i in 0 until 10) {
            detector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        val secondTrigger = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertFalse("Second trigger within 1500ms cooldown must be suppressed", secondTrigger)

        // 3rd flip after cooldown expires (> 900ms + 1500ms = 2400ms)
        timeMs = 2600L
        detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        timeMs += 40L
        for (i in 0 until 10) {
            detector.onGyroSample(8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        detector.onAccelSample(0f, 0f, -9.5f, msToNs(timeMs))
        detector.onGyroSample(-7.0f, 0f, 0f, msToNs(timeMs))
        timeMs += 40L
        for (i in 0 until 10) {
            detector.onGyroSample(-8.0f, 0f, 0f, msToNs(timeMs))
            timeMs += 40L
        }
        val thirdTrigger = detector.onAccelSample(0f, 0f, 9.81f, msToNs(timeMs))
        assertTrue("Trigger after cooldown expiration must succeed", thirdTrigger)
    }
}
