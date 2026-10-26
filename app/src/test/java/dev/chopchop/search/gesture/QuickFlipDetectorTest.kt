package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [QuickFlipDetector] verifying 3D face-down cone alignment,
 * gravity envelope filtering, multi-sample turnover, tilt angle rejection,
 * desk placement timeout, and cooldown guards.
 */
class QuickFlipDetectorTest {
    private fun msToNs(ms: Long): Long = ms * 1_000_000L

    @Test
    fun validQuickFlip_faceUpToFaceDownToFaceUp_triggersOnReturn() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Baseline: Phone face-up at 0ms (accelZ = 9.5 m/s², in-plane = 1.5 m/s²)
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(0)))

        // Multi-sample flip face-down between 100ms and 160ms (almost flat face-down: accelZ = -9.5 m/s²)
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(100)))
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(120)))
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(140))) // Enters FLIPPED_FACE_DOWN
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(160)))

        // Multi-sample return back face-up between 240ms and 280ms
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(240)))
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(260)))
        val triggered = detector.onSample(0f, 1.5f, 9.5f, msToNs(280))
        assertTrue("Quick flip face-down and immediately back face-up must trigger", triggered)
    }

    @Test
    fun partialTiltOrSingleWristTwist_rejectedByFaceDownConeAndZDominance() {
        // Even on HIGH sensitivity, angling the phone sideways (90°–120° wrist twist) must NEVER trigger
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH)

        // Start face-up
        assertFalse(highDetector.onSample(0f, 1.5f, 9.5f, msToNs(0)))

        // 90°–120° side tilt: inPlaneMag = ~8.25 m/s² dominates accelZ (-5.0 m/s²)
        for (ms in 100L..180L step 20L) {
            val flipped = highDetector.onSample(8.0f, 2.0f, -5.0f, msToNs(ms))
            assertFalse("Side tilt or twist must be rejected by face-down cone", flipped)
        }

        // Return back to face-up
        for (ms in 240L..280L step 20L) {
            val triggered = highDetector.onSample(0f, 1.5f, 9.5f, msToNs(ms))
            assertFalse("Return from partial side tilt must never trigger flip launch", triggered)
        }
    }

    @Test
    fun placingPhoneFaceDownOnDeskAndPickingUpLater_neverTriggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Face-up initially at 0ms
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(0)))

        // Placed face-down at 100ms..140ms
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(100)))
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(120)))
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(140)))

        // Sits on desk for 1.2s (> 750ms maxFlipReturnNs): sample at 1200ms times out
        assertFalse(detector.onSample(0f, 1.5f, -9.5f, msToNs(1200)))

        // User picks up phone later at 1400ms..1440ms
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(1400)))
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(1420)))
        val triggeredOnPickup = detector.onSample(0f, 1.5f, 9.5f, msToNs(1440))
        assertFalse("Picking up phone after leaving it face-down on desk must never trigger", triggeredOnPickup)
    }

    @Test
    fun violentZAxisImpactSlap_ignoredByMagnitudeFilter() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Face-up initially at 0ms
        assertFalse(detector.onSample(0f, 1.5f, 9.5f, msToNs(0)))

        // Violent slap / table drop impact at 100ms (rawMag = 35.0 m/s² > 15.5 MAX_GRAVITY_MAGNITUDE)
        assertFalse(detector.onSample(0f, 0f, -35.0f, msToNs(100)))

        // Return immediately to face-up at 140ms
        val triggered = detector.onSample(0f, 1.5f, 9.5f, msToNs(140))
        assertFalse("High-G impact slap must be filtered out by gravity envelope", triggered)
    }

    @Test
    fun sensitivityLevels_enforceRespectiveTiltThresholds() {
        val lowDetector = QuickFlipDetector(sensitivity = GestureSensitivity.LOW) // faceDown <= -8.2
        val medDetector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM) // faceDown <= -7.5
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH) // faceDown <= -6.7

        lowDetector.onSample(0f, 1.5f, 9.5f, msToNs(0))
        medDetector.onSample(0f, 1.5f, 9.5f, msToNs(0))
        highDetector.onSample(0f, 1.5f, 9.5f, msToNs(0))

        // Shallow face-down tilt with accelZ = -7.2 m/s², inPlane = 6.5 m/s²:
        // - Ignored by LOW (needs <= -8.2)
        // - Ignored by MEDIUM (needs <= -7.5)
        // - Accepted by HIGH (needs <= -6.7 and 7.2 >= 6.5 * 1.05 = 6.825)
        for (ms in 100L..180L step 20L) {
            assertFalse(lowDetector.onSample(0f, 6.5f, -7.2f, msToNs(ms)))
            assertFalse(medDetector.onSample(0f, 6.5f, -7.2f, msToNs(ms)))
            assertFalse(highDetector.onSample(0f, 6.5f, -7.2f, msToNs(ms)))
        }

        // Return to face-up (accelZ = 9.5 m/s²):
        for (ms in 260L..300L step 20L) {
            lowDetector.onSample(0f, 1.5f, 9.5f, msToNs(ms))
            medDetector.onSample(0f, 1.5f, 9.5f, msToNs(ms))
        }
        highDetector.onSample(0f, 1.5f, 9.5f, msToNs(260))
        val highTriggered = highDetector.onSample(0f, 1.5f, 9.5f, msToNs(280))

        assertTrue("HIGH sensitivity must trigger on shallow -7.2 m/s² turnover flip", highTriggered)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Complete 1st quick flip: 0ms -> 100..160ms face-down -> 240..280ms face-up
        detector.onSample(0f, 1.5f, 9.5f, msToNs(0))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(100))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(120))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(140))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(240))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(260))
        val firstTrigger = detector.onSample(0f, 1.5f, 9.5f, msToNs(280))
        assertTrue("First flip at 280ms must trigger", firstTrigger)

        // Immediate 2nd quick flip at 600ms..880ms (within 1500ms cooldown)
        detector.onSample(0f, 1.5f, 9.5f, msToNs(600))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(700))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(720))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(740))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(840))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(860))
        val secondTrigger = detector.onSample(0f, 1.5f, 9.5f, msToNs(880))
        assertFalse("Second trigger within 1500ms cooldown must be suppressed", secondTrigger)

        // 3rd quick flip after cooldown expires (at 2000ms > 280ms + 1500ms)
        detector.onSample(0f, 1.5f, 9.5f, msToNs(2000))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(2100))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(2120))
        detector.onSample(0f, 1.5f, -9.5f, msToNs(2140))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(2240))
        detector.onSample(0f, 1.5f, 9.5f, msToNs(2260))
        val thirdTrigger = detector.onSample(0f, 1.5f, 9.5f, msToNs(2280))
        assertTrue("Trigger after cooldown expiration must succeed", thirdTrigger)
    }
}
