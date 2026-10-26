package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickFlipDetectorTest {
    private fun simulateFlatFlip(
        detector: QuickFlipDetector,
        startNs: Long = 1_000_000_000L,
        peakSpeed: Float = 8.0f,
        downSteps: Int = 16,
        upSteps: Int = 16,
        stepDtNs: Long = 20_000_000L,
    ): Pair<Boolean, Long> {
        detector.onAccelSample(0f, 0f, 9.81f, startNs)
        var currentNs = startNs
        for (i in 0 until downSteps) {
            currentNs += stepDtNs
            detector.onGyroSample(peakSpeed, 0f, 0f, currentNs)
        }

        for (i in 0 until upSteps) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(-peakSpeed, 0f, 0f, currentNs)
            if (triggered) {
                return Pair(true, currentNs)
            }
        }
        return Pair(false, currentNs)
    }

    private fun simulateSidewaysFlip(
        detector: QuickFlipDetector,
        startNs: Long = 1_000_000_000L,
        peakSpeed: Float = 7.0f,
        downSteps: Int = 12,
        upSteps: Int = 12,
        stepDtNs: Long = 20_000_000L,
    ): Pair<Boolean, Long> {
        detector.onAccelSample(9.81f, 0f, 0f, startNs)
        var currentNs = startNs
        for (i in 0 until downSteps) {
            currentNs += stepDtNs
            detector.onGyroSample(0f, -peakSpeed, 0f, currentNs)
        }

        for (i in 0 until upSteps) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(0f, peakSpeed, 0f, currentNs)
            if (triggered) {
                return Pair(true, currentNs)
            }
        }
        return Pair(false, currentNs)
    }

    @Test
    fun validFlipFromFlatFaceUp_toAlmostFaceDownAndBack_triggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)
        val (triggered, _) = simulateFlatFlip(detector)
        assertTrue(triggered)
    }

    @Test
    fun validFlipFromSideways90Degrees_toAlmostFaceDownAndBack_triggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)
        val (triggered, _) = simulateSidewaysFlip(detector)
        assertTrue(triggered)
    }

    @Test
    fun sidewaysTwistStayingSideways_neverReachesFaceDown_rejected() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)
        var currentNs = 1_000_000_000L
        val stepDtNs = 20_000_000L

        detector.onAccelSample(0f, 0f, 9.81f, currentNs)

        // Rotate around Z axis (spinning on table)
        for (i in 0 until 15) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(0f, 0f, 8.0f, currentNs)
            assertFalse(triggered)
        }

        // Accelerometer linear spike during twist (rawMag = 18.0)
        currentNs += stepDtNs
        val accelSpikeTrigger = detector.onAccelSample(15.5f, 0f, -9.1f, currentNs)
        assertFalse(accelSpikeTrigger)

        // Rotate opposite direction around Z
        for (i in 0 until 15) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(0f, 0f, -8.0f, currentNs)
            assertFalse(triggered)
        }

        // Fused gZ was never fooled into face-down territory
        assertTrue(detector.fusedGz > -5.0f)
    }

    @Test
    fun slowFlip_rejectedBySpeedConstraint() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)

        // Extremely slow rotation below START_ROTATION_MIN_RAD_S (2.5 rad/s)
        val (verySlowTriggered, _) = simulateFlatFlip(detector, peakSpeed = 1.8f)
        assertFalse(verySlowTriggered)

        // Moderate rotation above start (2.5) but below MEDIUM min peak speed (5.4 rad/s)
        val (moderateSlowTriggered, _) = simulateFlatFlip(detector, peakSpeed = 3.5f)
        assertFalse(moderateSlowTriggered)
    }

    @Test
    fun placingPhoneFaceDownOnDeskAndPickingUpLater_neverTriggers() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)
        var currentNs = 1_000_000_000L
        val stepDtNs = 50_000_000L

        detector.onAccelSample(0f, 0f, 9.81f, currentNs)

        // Slowly place phone face down over 600ms (exceeding MAX_PHASE_DURATION_NS 550ms)
        for (i in 0 until 14) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(2.8f, 0f, 0f, currentNs)
            assertFalse(triggered)
        }

        // Phone rests face down for 2 seconds
        currentNs += 2_000_000_000L
        detector.onAccelSample(0f, 0f, -9.81f, currentNs)

        // Pick phone back up
        for (i in 0 until 14) {
            currentNs += stepDtNs
            val triggered = detector.onGyroSample(-2.8f, 0f, 0f, currentNs)
            assertFalse(triggered)
        }
    }

    @Test
    fun sensitivityLevels_enforceRespectiveThresholds() {
        val detector = QuickFlipDetector()

        // Check face down cone thresholds
        assertEquals(-7.8f, detector.getFaceDownMaxGz(GestureSensitivity.LOW), 0.001f)
        assertEquals(-7.2f, detector.getFaceDownMaxGz(GestureSensitivity.MEDIUM), 0.001f)
        assertEquals(-6.4f, detector.getFaceDownMaxGz(GestureSensitivity.HIGH), 0.001f)

        // Check min flip angle
        assertEquals(1.35f, detector.getMinFlipAngleRad(GestureSensitivity.LOW), 0.001f)
        assertEquals(1.15f, detector.getMinFlipAngleRad(GestureSensitivity.MEDIUM), 0.001f)
        assertEquals(0.95f, detector.getMinFlipAngleRad(GestureSensitivity.HIGH), 0.001f)

        // Check min peak speed
        assertEquals(7.0f, detector.getMinPeakSpeedRadS(GestureSensitivity.LOW), 0.001f)
        assertEquals(5.4f, detector.getMinPeakSpeedRadS(GestureSensitivity.MEDIUM), 0.001f)
        assertEquals(4.2f, detector.getMinPeakSpeedRadS(GestureSensitivity.HIGH), 0.001f)

        // A gentler flip (peak speed 4.8 rad/s) triggers on HIGH (threshold 4.2) but not on LOW (threshold 7.0)
        val highDetector = QuickFlipDetector(sensitivity = GestureSensitivity.HIGH)
        val (highTriggered, _) =
            simulateFlatFlip(
                highDetector,
                peakSpeed = 4.8f,
                downSteps = 24,
                upSteps = 24,
            )
        assertTrue(highTriggered)

        val lowDetector = QuickFlipDetector(sensitivity = GestureSensitivity.LOW)
        val (lowTriggered, _) =
            simulateFlatFlip(
                lowDetector,
                peakSpeed = 4.8f,
                downSteps = 24,
                upSteps = 24,
            )
        assertFalse(lowTriggered)
    }

    @Test
    fun cooldownGuard_suppressesRetriggerWithin1500ms() {
        val detector = QuickFlipDetector(sensitivity = GestureSensitivity.MEDIUM)
        val (firstTriggered, firstTriggerNs) = simulateFlatFlip(detector, startNs = 1_000_000_000L)
        assertTrue(firstTriggered)

        // Retrigger within 1500ms (e.g. 500ms later) -> must be suppressed
        val (cooldownTriggered, _) =
            simulateFlatFlip(
                detector,
                startNs = firstTriggerNs + 500_000_000L,
            )
        assertFalse(cooldownTriggered)

        // Retrigger after 1500ms (e.g. 1600ms later) -> must succeed
        val (afterCooldownTriggered, _) =
            simulateFlatFlip(
                detector,
                startNs = firstTriggerNs + 1_600_000_000L,
            )
        assertTrue(afterCooldownTriggered)
    }
}
