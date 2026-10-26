package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [QuickFlipDetector] verifying gravitational Z-axis turnover state transitions,
 * tilt angles, desk placement timeout rejection, high-G impact filtering, and cooldown guards.
 */
class QuickFlipDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validQuickFlip_faceUpToFaceDownToFaceUp_triggersOnReturn() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline: Screen face-up at 0ms (accelZ = 9.81 m/s²)
        assertFalse(detector.onSample(0f, 0f, 9.81f, msToNs(0)))

        // Flip face-down: inverted Z acceleration at 100ms and 120ms
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(100)))
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(120)))

        // Hold face-down briefly at 180ms
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(180)))

        // Flip back face-up at 260ms and 280ms
        assertFalse(detector.onSample(0f, 0f, 9.81f, msToNs(260)))
        val triggered = detector.onSample(0f, 0f, 9.81f, msToNs(280))
        assertTrue("Quick flip face-down and immediately back face-up must trigger", triggered)
    }

    @Test
    fun tiltedReadingAngleFlip_triggersCleanly() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Reading angle: phone held tilted ~55° (accelY = 8.0 m/s², accelZ = 5.5 m/s² >= 3.8)
        assertFalse(detector.onSample(0f, 8.0f, 5.5f, msToNs(0)))

        // Quick flip face-down at 100ms and 120ms (accelZ = -5.5 m/s² <= -3.8)
        assertFalse(detector.onSample(0f, 8.0f, -5.5f, msToNs(100)))
        assertFalse(detector.onSample(0f, 8.0f, -5.5f, msToNs(120)))

        // Quick return back to reading tilt at 260ms and 280ms
        assertFalse(detector.onSample(0f, 8.0f, 5.5f, msToNs(260)))
        val triggered = detector.onSample(0f, 8.0f, 5.5f, msToNs(280))
        assertTrue("Flip starting and ending at reading tilt angle must trigger cleanly", triggered)
    }

    @Test
    fun placingPhoneFaceDownOnDeskAndPickingUpLater_neverTriggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Face-up initially at 0ms
        assertFalse(detector.onSample(0f, 0f, 9.81f, msToNs(0)))

        // Placed face-down at 100ms & 120ms
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(100)))
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(120)))

        // Sits on desk for 1.3s (> 850ms maxFlipReturnNs): sample at 1400ms times out
        assertFalse(detector.onSample(0f, 0f, -9.81f, msToNs(1400)))

        // User picks up phone 200ms later at 1600ms & 1620ms
        assertFalse(detector.onSample(0f, 0f, 9.81f, msToNs(1600)))
        val triggeredOnPickup = detector.onSample(0f, 0f, 9.81f, msToNs(1620))
        assertFalse("Picking up phone after leaving it face-down on desk must never trigger", triggeredOnPickup)
    }

    @Test
    fun violentZAxisImpactSlap_ignoredByMagnitudeFilter() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Face-up initially at 0ms
        assertFalse(detector.onSample(0f, 0f, 9.81f, msToNs(0)))

        // Violent slap / table drop impact at 100ms (rawMag = 35.0 m/s² > 24.0)
        assertFalse(detector.onSample(0f, 0f, -35.0f, msToNs(100)))

        // Return immediately to face-up at 140ms
        val triggered = detector.onSample(0f, 0f, 9.81f, msToNs(140))
        assertFalse("High-G impact slap must be filtered out and not register as a flip", triggered)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveTiltThresholds() {
        val lowDetector = QuickFlipDetector(sensitivity = GestureSensitivity.LOW) // faceDown <= -5.2
        val medDetector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM) // faceDown <= -3.8
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH) // faceDown <= -2.6

        lowDetector.onSample(0f, 0f, 9.81f, msToNs(0))
        medDetector.onSample(0f, 0f, 9.81f, msToNs(0))
        highDetector.onSample(0f, 0f, 9.81f, msToNs(0))

        // Shallow flip down with accelZ = -3.0 m/s²:
        // - Ignored by LOW (needs <= -5.2)
        // - Ignored by MEDIUM (needs <= -3.8)
        // - Accepted by HIGH (needs <= -2.6)
        for (ms in 100L..160L step 20L) {
            assertFalse(lowDetector.onSample(0f, 9.0f, -3.0f, msToNs(ms)))
            assertFalse(medDetector.onSample(0f, 9.0f, -3.0f, msToNs(ms)))
            assertFalse(highDetector.onSample(0f, 9.0f, -3.0f, msToNs(ms)))
        }

        // Return to face-up (accelZ = 5.0 m/s²):
        for (ms in 240L..280L step 20L) {
            lowDetector.onSample(0f, 0f, 9.81f, msToNs(ms))
            medDetector.onSample(0f, 0f, 9.81f, msToNs(ms))
        }
        val highTriggered = highDetector.onSample(0f, 0f, 9.81f, msToNs(240))
        assertTrue("HIGH sensitivity must trigger on shallow -3.0 m/s² turnover flip", highTriggered)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Complete 1st quick flip
        detector.onSample(0f, 0f, 9.81f, msToNs(0))
        detector.onSample(0f, 0f, -9.81f, msToNs(100))
        detector.onSample(0f, 0f, -9.81f, msToNs(120))
        detector.onSample(0f, 0f, 9.81f, msToNs(260))
        val firstTrigger = detector.onSample(0f, 0f, 9.81f, msToNs(280))
        assertTrue("First flip at 280ms must trigger", firstTrigger)

        // Immediate 2nd quick flip at 600ms..880ms (within 1500ms cooldown)
        detector.onSample(0f, 0f, 9.81f, msToNs(600))
        detector.onSample(0f, 0f, -9.81f, msToNs(700))
        detector.onSample(0f, 0f, -9.81f, msToNs(720))
        detector.onSample(0f, 0f, 9.81f, msToNs(860))
        val secondTrigger = detector.onSample(0f, 0f, 9.81f, msToNs(880))
        assertFalse("Second trigger within 1500ms cooldown must be suppressed", secondTrigger)

        // 3rd quick flip after cooldown expires (at 2000ms > 280ms + 1500ms)
        detector.onSample(0f, 0f, 9.81f, msToNs(2000))
        detector.onSample(0f, 0f, -9.81f, msToNs(2100))
        detector.onSample(0f, 0f, -9.81f, msToNs(2120))
        detector.onSample(0f, 0f, 9.81f, msToNs(2260))
        val thirdTrigger = detector.onSample(0f, 0f, 9.81f, msToNs(2280))
        assertTrue("Trigger after cooldown expiration must succeed", thirdTrigger)
    }
}
