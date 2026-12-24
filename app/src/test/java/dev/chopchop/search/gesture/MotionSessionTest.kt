package dev.chopchop.search.gesture

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class MotionSessionTest {
    private class FakeMotionHardwareAdapter : MotionHardwareAdapter {
        var lastRequestedAccel: Boolean = false
        var lastRequestedGyro: Boolean = false
        var subscriptionCallCount: Int = 0

        var accelSupported: Boolean = true
        var gyroSupported: Boolean = true

        var callAudioState: CallAudioState = CallAudioState.NORMAL
        var hapticCount: Int = 0
        var overlayLaunchCount: Int = 0

        override fun updateSensorSubscriptions(
            needAccelerometer: Boolean,
            needGyroscope: Boolean,
        ): SensorSubscriptionState {
            lastRequestedAccel = needAccelerometer
            lastRequestedGyro = needGyroscope
            subscriptionCallCount++
            return SensorSubscriptionState(
                accelerometerActive = needAccelerometer && accelSupported,
                gyroscopeActive = needGyroscope && gyroSupported,
            )
        }

        override fun currentCallAudioState(): CallAudioState = callAudioState

        override fun performTriggerHaptic() {
            hapticCount++
        }

        override fun launchOverlay() {
            overlayLaunchCount++
        }
    }

    private fun performValidDoubleChop(
        session: MotionSession,
        baseTimestampNs: Long = 1_000_000_000L,
    ) {
        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        session.onAccelerometerSample(0f, 9.81f, 0f, baseTimestampNs - 100_000_000L)
        // Chop 1: Downward peak at 0ms (+24 m/s² Y)
        session.onAccelerometerSample(0f, 24f, 0f, baseTimestampNs)
        // Chop 1: Upward recoil at 80ms (0 m/s² Y)
        session.onAccelerometerSample(0f, 0f, 0f, baseTimestampNs + 80_000_000L)
        // Chop 2: Downward peak at 260ms (+24 m/s² Y)
        session.onAccelerometerSample(0f, 24f, 0f, baseTimestampNs + 260_000_000L)
        // Chop 2: Upward recoil at 340ms (0 m/s² Y)
        session.onAccelerometerSample(0f, 0f, 0f, baseTimestampNs + 340_000_000L)
    }

    private fun performValidDoubleWristTwist(
        session: MotionSession,
        baseTimestampNs: Long = 2_000_000_000L,
    ) {
        var timeNs = baseTimestampNs
        val dtNs = 40_000_000L

        // Stroke 1: Positive roll (~0.70 rad)
        session.onGyroscopeSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        session.onGyroscopeSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs
        session.onGyroscopeSample(0.1f, 7.0f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 1: Negative roll
        session.onGyroscopeSample(0.1f, -4.5f, 0.1f, timeNs)
        timeNs += 130_000_000L // Min gap between peaks

        // Stroke 2: Positive roll (~0.52 rad)
        session.onGyroscopeSample(0.1f, 6.5f, 0.1f, timeNs)
        timeNs += dtNs
        session.onGyroscopeSample(0.1f, 6.5f, 0.1f, timeNs)
        timeNs += dtNs

        // Return 2: Negative roll
        session.onGyroscopeSample(0.1f, -4.5f, 0.1f, timeNs)
    }

    @Test
    fun sensorSubscriptions_doubleChopUnlocked_subscribesBothAccelAndGyro() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        assertTrue("Double chop must request accelerometer", adapter.lastRequestedAccel)
        assertTrue("Double chop must request gyroscope for axial wrist-twist lockout", adapter.lastRequestedGyro)
        assertTrue("Sensor listeners should be active", session.state.value.sensorListenersActive)
        assertTrue("Service should be running", session.state.value.isServiceRunning)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sensorSubscriptions_wristTwistUnlocked_subscribesOnlyGyro_untilCsvRecordingStarts() =
        runTest {
            val adapter = FakeMotionHardwareAdapter()
            val session =
                MotionSession(
                    hardware = adapter,
                    ioDispatcher = UnconfinedTestDispatcher(testScheduler),
                )
            session.configure(gesture = GestureType.DOUBLE_WRIST_TWIST, sensitivity = GestureSensitivity.MEDIUM)

            assertFalse("Wrist twist only does not require accelerometer", adapter.lastRequestedAccel)
            assertTrue("Wrist twist requires gyroscope", adapter.lastRequestedGyro)
            assertTrue("Sensor listeners should be active", session.state.value.sensorListenersActive)

            session.startCsvRecording()
            assertTrue("CSV recording captures full 6-axis trace, requiring accelerometer", adapter.lastRequestedAccel)
            assertTrue("CSV recording requires gyroscope", adapter.lastRequestedGyro)
            assertTrue("Session state must reflect recording", session.state.value.isRecordingCsv)

            val tempDir = Files.createTempDirectory("csv_stop_test").toFile()
            try {
                val exported = session.stopAndExportCsv(tempDir)
                assertNotNull(exported)
                assertEquals("exports", exported?.parentFile?.name)
                assertFalse("Accelerometer should be unsubscribed after CSV stop for wrist twist", adapter.lastRequestedAccel)
                assertTrue("Gyroscope must remain subscribed for wrist twist", adapter.lastRequestedGyro)
                assertFalse("Recording state must be false", session.state.value.isRecordingCsv)
            } finally {
                tempDir.deleteRecursively()
            }
        }

    @Test
    fun deviceLockedOrScreenOff_unsubscribesSensorsAndResetsInFlightStroke() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        session.onAccelerometerSample(0f, 9.81f, 0f, 900_000_000L)
        // Chop Stroke 1 at 0ms
        session.onAccelerometerSample(0f, 24f, 0f, 1_000_000_000L)
        // Chop Recoil 1 at 80ms
        session.onAccelerometerSample(0f, 0f, 0f, 1_080_000_000L)

        // Lock device
        session.updateDeviceInteractiveState(isInteractive = true, isKeyguardLocked = true)
        assertFalse("Sensors must unsubscribe when keyguard is locked", adapter.lastRequestedAccel)
        assertFalse("Sensors must unsubscribe when keyguard is locked", adapter.lastRequestedGyro)
        assertFalse("Sensor listeners must report inactive", session.state.value.sensorListenersActive)

        // Unlock device
        session.updateDeviceInteractiveState(isInteractive = true, isKeyguardLocked = false)
        assertTrue("Sensors resubscribe after unlock", adapter.lastRequestedAccel)
        assertTrue("Sensors resubscribe after unlock", adapter.lastRequestedGyro)
        assertTrue("Sensor listeners report active", session.state.value.sensorListenersActive)

        // Single Stroke 2 + Recoil 2 must not complete double chop because lock reset armed detector
        session.onAccelerometerSample(0f, 24f, 0f, 1_260_000_000L)
        session.onAccelerometerSample(0f, 0f, 0f, 1_340_000_000L)

        assertEquals("No haptic must fire for reset stroke", 0, adapter.hapticCount)
        assertEquals("No overlay launch for reset stroke", 0, adapter.overlayLaunchCount)
    }

    @Test
    fun validDoubleChop_triggersHapticAndLaunchesOverlay() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        performValidDoubleChop(session)

        assertEquals("Expected trigger haptic for valid double chop", 1, adapter.hapticCount)
        assertEquals("Expected overlay launch for valid double chop", 1, adapter.overlayLaunchCount)
    }

    @Test
    fun axialWristTwistGyroSample_suppressesDoubleChopInSession() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        // Baseline gravity sample
        session.onAccelerometerSample(0f, 9.81f, 0f, 900_000_000L)

        // Send axial wrist-twist roll sample to lock out double chop
        session.onGyroscopeSample(1.0f, 5.0f, 1.0f, 1_000_000_000L)

        // Double chop waveform within the 180ms lockout window
        session.onAccelerometerSample(0f, 24f, 0f, 1_060_000_000L)
        session.onAccelerometerSample(0f, 0f, 0f, 1_120_000_000L)
        session.onAccelerometerSample(0f, 24f, 0f, 1_300_000_000L)
        session.onAccelerometerSample(0f, 0f, 0f, 1_380_000_000L)

        assertEquals("Axial roll must suppress double chop haptic", 0, adapter.hapticCount)
        assertEquals("Axial roll must suppress double chop overlay launch", 0, adapter.overlayLaunchCount)
    }

    @Test
    fun validDoubleWristTwist_whenSelected_triggersHapticAndLaunchesOverlay() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)
        session.configure(gesture = GestureType.DOUBLE_WRIST_TWIST, sensitivity = GestureSensitivity.MEDIUM)

        performValidDoubleWristTwist(session)

        assertEquals("Expected trigger haptic for valid double wrist twist", 1, adapter.hapticCount)
        assertEquals("Expected overlay launch for valid double wrist twist", 1, adapter.overlayLaunchCount)
    }

    @Test
    fun cooldownGate_blocksRetriggerWithin1000ms_andAllowsAfter1000ms() {
        var currentElapsedMs = 1_000L
        val adapter = FakeMotionHardwareAdapter()
        val session =
            MotionSession(
                hardware = adapter,
                elapsedRealtimeMs = { currentElapsedMs },
            )

        // First trigger at 1000ms
        performValidDoubleChop(session, baseTimestampNs = 1_000_000_000L)
        assertEquals(1, adapter.overlayLaunchCount)
        assertEquals(1, adapter.hapticCount)

        // Retrigger within 1000ms (at 1500ms -> 500ms elapsed) must be blocked
        currentElapsedMs = 1_500L
        performValidDoubleChop(session, baseTimestampNs = 2_000_000_000L)
        assertEquals("Retrigger within 1000ms must be blocked", 1, adapter.overlayLaunchCount)
        assertEquals("Retrigger within 1000ms must not fire haptic", 1, adapter.hapticCount)

        // Retrigger after 1000ms cooldown (at 2100ms -> 1100ms elapsed) must succeed
        currentElapsedMs = 2_100L
        performValidDoubleChop(session, baseTimestampNs = 3_000_000_000L)
        assertEquals("Trigger after cooldown must launch overlay", 2, adapter.overlayLaunchCount)
        assertEquals("Trigger after cooldown must fire haptic", 2, adapter.hapticCount)
    }

    @Test
    fun manualOverlayLaunch_armsCooldownGate() {
        var currentElapsedMs = 1_000L
        val adapter = FakeMotionHardwareAdapter()
        val session =
            MotionSession(
                hardware = adapter,
                elapsedRealtimeMs = { currentElapsedMs },
            )

        session.recordManualOverlayLaunch()

        // Immediate gesture at 1500ms (500ms since manual launch) must be suppressed
        currentElapsedMs = 1_500L
        performValidDoubleChop(session, baseTimestampNs = 1_500_000_000L)
        assertEquals("Gesture within 1000ms of manual launch must be blocked", 0, adapter.overlayLaunchCount)
        assertEquals(0, adapter.hapticCount)

        // Gesture after cooldown (2100ms -> 1100ms since manual launch) must succeed
        currentElapsedMs = 2_100L
        performValidDoubleChop(session, baseTimestampNs = 2_500_000_000L)
        assertEquals("Gesture after manual launch cooldown must succeed", 1, adapter.overlayLaunchCount)
        assertEquals(1, adapter.hapticCount)
    }

    @Test
    fun overlayVisibleGate_blocksTriggerWithoutArmingCooldown_andAllowsWhenHidden() {
        var currentElapsedMs = 1_000L
        val adapter = FakeMotionHardwareAdapter()
        val session =
            MotionSession(
                hardware = adapter,
                elapsedRealtimeMs = { currentElapsedMs },
            )

        session.setOverlayVisible(true)
        assertTrue(session.state.value.isOverlayVisible)

        // Gesture while overlay is visible must be blocked
        performValidDoubleChop(session, baseTimestampNs = 1_000_000_000L)
        assertEquals(0, adapter.overlayLaunchCount)
        assertEquals(0, adapter.hapticCount)

        // Hide overlay: next gesture should be allowed immediately without waiting for cooldown
        session.setOverlayVisible(false)
        assertFalse(session.state.value.isOverlayVisible)

        performValidDoubleChop(session, baseTimestampNs = 1_500_000_000L)
        assertEquals("Gesture immediately after overlay hide must succeed", 1, adapter.overlayLaunchCount)
        assertEquals(1, adapter.hapticCount)
    }

    @Test
    fun activePhoneCall_blocksTriggerWithoutHapticOrOverlayLaunch() {
        val adapter = FakeMotionHardwareAdapter()
        adapter.callAudioState = CallAudioState.IN_CALL_OR_RINGING
        val session = MotionSession(hardware = adapter)

        performValidDoubleChop(session, baseTimestampNs = 1_000_000_000L)
        assertEquals("Gesture during active call must not launch overlay", 0, adapter.overlayLaunchCount)
        assertEquals("Gesture during active call must not fire haptic", 0, adapter.hapticCount)

        // Call ends: normal audio state
        adapter.callAudioState = CallAudioState.NORMAL
        performValidDoubleChop(session, baseTimestampNs = 1_500_000_000L)
        assertEquals("Gesture after call ends must launch overlay", 1, adapter.overlayLaunchCount)
        assertEquals(1, adapter.hapticCount)
    }

    @Test
    fun practiceMode_emitsUnifiedLinearMagnitudeAndTriggerEvent_withoutLaunchingOverlay() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        session.setPracticeMode(true)
        assertTrue(session.state.value.isPracticeMode)

        // Baseline gravity sample at -100ms (9.81 m/s² Y)
        session.onAccelerometerSample(0f, 9.81f, 0f, 900_000_000L)

        // Chop 1 peak (24 m/s² Y) -> livePracticeReading must equal ~14.19 m/s² (frozen gravity baseline)
        session.onAccelerometerSample(0f, 24f, 0f, 1_000_000_000L)
        assertEquals(14.19f, session.livePracticeReading.value, 0.05f)

        // Complete double chop sequence
        session.onAccelerometerSample(0f, 0f, 0f, 1_080_000_000L)
        session.onAccelerometerSample(0f, 24f, 0f, 1_260_000_000L)
        session.onAccelerometerSample(0f, 0f, 0f, 1_340_000_000L)

        assertEquals("Practice trigger fires haptic confirmation", 1, adapter.hapticCount)
        assertEquals("Practice trigger must NOT launch overlay", 0, adapter.overlayLaunchCount)

        val trigger = session.state.value.lastPracticeTrigger
        assertNotNull("Practice mode should emit trigger event", trigger)
        assertEquals(GestureType.DOUBLE_CHOP, trigger?.gesture)
        assertEquals("m/s²", trigger?.unit)
        assertEquals(1, trigger?.triggerCount)
        assertEquals(9.81f, trigger?.peakValue ?: 0f, 0.05f)

        // Disabling practice mode resets live reading and last trigger event
        session.setPracticeMode(false)
        assertFalse(session.state.value.isPracticeMode)
        assertEquals(0f, session.livePracticeReading.value, 0.001f)
        assertNull(session.state.value.lastPracticeTrigger)
    }

    @Test
    fun practiceMode_wristTwist_emitsAbsGyroYAndRadPerSecTriggerEvent() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)
        session.configure(gesture = GestureType.DOUBLE_WRIST_TWIST, sensitivity = GestureSensitivity.MEDIUM)
        session.setPracticeMode(true)

        // Ingest sample with negative roll: reading reflects absolute value
        session.onGyroscopeSample(0.1f, -7.5f, 0.1f, 1_000_000_000L)
        assertEquals(7.5f, session.livePracticeReading.value, 0.01f)

        // Expire the armed single-twist state before starting a fresh double wrist-twist sequence
        session.onGyroscopeSample(0.1f, 0f, 0.1f, 1_400_000_000L)

        // Complete valid wrist twist sequence
        performValidDoubleWristTwist(session, baseTimestampNs = 1_500_000_000L)

        assertEquals("Practice trigger fires haptic confirmation", 1, adapter.hapticCount)
        assertEquals("Practice trigger must NOT launch overlay", 0, adapter.overlayLaunchCount)

        val trigger = session.state.value.lastPracticeTrigger
        assertNotNull("Practice trigger event should be emitted", trigger)
        assertEquals(GestureType.DOUBLE_WRIST_TWIST, trigger?.gesture)
        assertEquals("rad/s", trigger?.unit)
        assertEquals(1, trigger?.triggerCount)
        assertEquals(4.5f, trigger?.peakValue ?: 0f, 0.01f)
    }

    @Test
    fun simulatePracticeTrigger_incrementsCounterAndFormatsThresholdBoost() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)

        // Default: DOUBLE_CHOP, MEDIUM sensitivity (thresholdMS2 = 11.5f -> peak = 14.0f)
        session.simulatePracticeTrigger()
        val trigger1 = session.state.value.lastPracticeTrigger
        assertNotNull(trigger1)
        assertEquals(GestureType.DOUBLE_CHOP, trigger1?.gesture)
        assertEquals(14.0f, trigger1?.peakValue ?: 0f, 0.01f)
        assertEquals("m/s²", trigger1?.unit)
        assertEquals(1, trigger1?.triggerCount)

        // Custom: DOUBLE_WRIST_TWIST, HIGH sensitivity (thresholdRadS = 4.8f -> peak = 6.0f)
        session.simulatePracticeTrigger(
            gesture = GestureType.DOUBLE_WRIST_TWIST,
            sensitivity = GestureSensitivity.HIGH,
        )
        val trigger2 = session.state.value.lastPracticeTrigger
        assertNotNull(trigger2)
        assertEquals(GestureType.DOUBLE_WRIST_TWIST, trigger2?.gesture)
        assertEquals(6.0f, trigger2?.peakValue ?: 0f, 0.01f)
        assertEquals("rad/s", trigger2?.unit)
        assertEquals(2, trigger2?.triggerCount)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun csvRecording_capturesInterleavedSamples_exportsValidCsv_andReplaysThroughSession() =
        runTest {
            val tempDir = Files.createTempDirectory("motion_csv_replay_test").toFile()
            try {
                val adapter1 = FakeMotionHardwareAdapter()
                val session1 =
                    MotionSession(
                        hardware = adapter1,
                        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
                    )

                session1.startCsvRecording()
                assertTrue(session1.state.value.isRecordingCsv)

                // Feed 6 samples: gravity baseline, resting gyro, chop 1 peak/recoil, chop 2 peak/recoil
                session1.onAccelerometerSample(0f, 9.81f, 0f, 1_000_000_000L)
                session1.onGyroscopeSample(0f, 0f, 0f, 1_050_000_000L)
                session1.onAccelerometerSample(0f, 24f, 0f, 1_100_000_000L)
                session1.onAccelerometerSample(0f, 0f, 0f, 1_180_000_000L)
                session1.onAccelerometerSample(0f, 24f, 0f, 1_360_000_000L)
                session1.onAccelerometerSample(0f, 0f, 0f, 1_440_000_000L)

                assertEquals(6, session1.state.value.recordedSampleCount)
                assertEquals(1, adapter1.overlayLaunchCount)

                val exportedFile = session1.stopAndExportCsv(tempDir)
                assertNotNull(exportedFile)
                assertEquals("exports", exportedFile?.parentFile?.name)
                assertTrue(exportedFile!!.exists())
                assertFalse(session1.state.value.isRecordingCsv)
                assertEquals(0, session1.state.value.recordedSampleCount)

                val parsedSamples = SensorTraceRecorder.parseCsv(exportedFile.readText())
                assertEquals(6, parsedSamples.size)

                // Replay parsed trace through fresh session
                val adapter2 = FakeMotionHardwareAdapter()
                val session2 = MotionSession(hardware = adapter2)

                for (sample in parsedSamples) {
                    session2.onAccelerometerSample(
                        sample.accelX,
                        sample.accelY,
                        sample.accelZ,
                        sample.timestampNs,
                    )
                    session2.onGyroscopeSample(
                        sample.gyroX,
                        sample.gyroY,
                        sample.gyroZ,
                        sample.timestampNs,
                    )
                }

                assertEquals("Replaying recorded CSV through session must trigger overlay", 1, adapter2.overlayLaunchCount)
                assertEquals(1, adapter2.hapticCount)
            } finally {
                tempDir.deleteRecursively()
            }
        }

    @Test
    fun csvRecording_transitionsIsRecordingFalseWhenMaxSamplesReached() {
        val adapter = FakeMotionHardwareAdapter()
        val session = MotionSession(hardware = adapter)
        session.configure(gesture = GestureType.DOUBLE_WRIST_TWIST, sensitivity = GestureSensitivity.MEDIUM)

        session.startCsvRecording()
        assertTrue(session.state.value.isRecordingCsv)
        assertTrue(adapter.lastRequestedAccel)

        for (i in 1..SensorTraceRecorder.MAX_SAMPLES) {
            session.onAccelerometerSample(0f, 9.81f, 0f, i * 1_000_000L)
        }

        assertEquals(SensorTraceRecorder.MAX_SAMPLES, session.state.value.recordedSampleCount)
        assertFalse(session.state.value.isRecordingCsv)
        assertFalse("Accelerometer should unsubscribe when MAX_SAMPLES stops recording", adapter.lastRequestedAccel)
    }

    @Test
    fun detachHardware_ignoresStaleAdapter_andResetsUptimeWhenActiveAdapterDetaches() {
        var currentWallMs = 1_000L
        val session = MotionSession(currentTimeMillis = { currentWallMs })

        val adapter1 = FakeMotionHardwareAdapter()
        val adapter2 = FakeMotionHardwareAdapter()

        // Attach adapter1 at 1000ms
        session.attachHardware(adapter1, isInteractive = true, isKeyguardLocked = false)
        assertTrue(session.state.value.isServiceRunning)
        assertEquals(1_000L, session.state.value.serviceStartTimeMs)
        assertEquals(0L, session.state.value.uptimeMillis(nowWallMs = 1_000L))
        assertEquals(500L, session.state.value.uptimeMillis(nowWallMs = 1_500L))

        // Attach adapter2 at 2000ms
        currentWallMs = 2_000L
        session.attachHardware(adapter2, isInteractive = true, isKeyguardLocked = false)
        assertTrue(session.state.value.isServiceRunning)
        assertEquals(2_000L, session.state.value.serviceStartTimeMs)

        // Detach adapter1 (stale) at 3500ms -> ignored
        currentWallMs = 3_500L
        session.detachHardware(adapter1)
        assertTrue("Active session must ignore detach for stale adapter", session.state.value.isServiceRunning)
        assertEquals(1_500L, session.state.value.uptimeMillis(nowWallMs = 3_500L))

        // Detach adapter2 (active) at 4000ms -> tears down service
        currentWallMs = 4_000L
        session.detachHardware(adapter2)
        assertFalse("Session service must stop after active adapter detaches", session.state.value.isServiceRunning)
        assertEquals(0L, session.state.value.serviceStartTimeMs)
        assertEquals(0L, session.state.value.uptimeMillis(nowWallMs = 4_000L))
        assertFalse(adapter2.lastRequestedAccel)
        assertFalse(adapter2.lastRequestedGyro)
    }

    @Test
    fun pauseUntil_unregistersSensorsImmediately_andSuppressesGestureTriggers() =
        runTest {
            var currentWallMs = 1_000_000L
            val adapter = FakeMotionHardwareAdapter()
            val session =
                MotionSession(
                    hardware = adapter,
                    currentTimeMillis = { currentWallMs },
                    nowEpochMsProvider = { currentWallMs },
                    coroutineScope = this,
                )

            assertTrue(session.state.value.sensorListenersActive)
            assertTrue(adapter.lastRequestedAccel)
            assertTrue(adapter.lastRequestedGyro)

            // Pause for 1 hour (3_600_000 ms)
            val pauseUntilMs = currentWallMs + 3_600_000L
            session.pauseUntil(pauseUntilMs)

            assertTrue(session.isPaused())
            assertEquals(pauseUntilMs, session.pausedUntilEpochMs.value)
            assertFalse("Sensors must unregister immediately upon pause", adapter.lastRequestedAccel)
            assertFalse("Sensors must unregister immediately upon pause", adapter.lastRequestedGyro)
            assertFalse("Sensor listeners must report inactive", session.state.value.sensorListenersActive)

            // Gesture while paused must not trigger haptic or overlay
            performValidDoubleChop(session)
            assertEquals(0, adapter.hapticCount)
            assertEquals(0, adapter.overlayLaunchCount)
        }

    @Test
    fun resume_restoresSensorsAndEnablesGestures() =
        runTest {
            var currentWallMs = 1_000_000L
            val adapter = FakeMotionHardwareAdapter()
            val session =
                MotionSession(
                    hardware = adapter,
                    currentTimeMillis = { currentWallMs },
                    nowEpochMsProvider = { currentWallMs },
                    coroutineScope = this,
                )

            session.pauseUntil(currentWallMs + 3_600_000L)
            assertTrue(session.isPaused())
            assertFalse(session.state.value.sensorListenersActive)

            // Resume explicitly
            session.resume()

            assertFalse(session.isPaused())
            assertEquals(0L, session.pausedUntilEpochMs.value)
            assertTrue("Sensors must re-register on resume", adapter.lastRequestedAccel)
            assertTrue("Sensors must re-register on resume", adapter.lastRequestedGyro)
            assertTrue("Sensor listeners must report active", session.state.value.sensorListenersActive)

            // Gesture after resume must succeed
            performValidDoubleChop(session)
            assertEquals(1, adapter.hapticCount)
            assertEquals(1, adapter.overlayLaunchCount)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun autoResume_afterScheduledDelay_restoresSensorsAndEnablesGestures() =
        runTest {
            var currentWallMs = 1_000_000L
            val adapter = FakeMotionHardwareAdapter()
            val session =
                MotionSession(
                    hardware = adapter,
                    currentTimeMillis = { currentWallMs },
                    nowEpochMsProvider = { currentWallMs },
                    coroutineScope = this,
                )

            val pauseDurationMs = 10_000L
            session.pauseUntil(currentWallMs + pauseDurationMs)
            assertTrue(session.isPaused())
            assertFalse(session.state.value.sensorListenersActive)

            // Advance virtual time by 5s (halfway) -> still paused
            currentWallMs += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()
            assertTrue(session.isPaused())
            assertFalse(session.state.value.sensorListenersActive)

            // Advance virtual time past remaining 5s -> auto-resumes
            currentWallMs += 5_000L
            advanceTimeBy(5_000L)
            runCurrent()

            assertFalse(session.isPaused())
            assertEquals(0L, session.pausedUntilEpochMs.value)
            assertTrue("Sensors must auto-resume after delay", adapter.lastRequestedAccel)
            assertTrue("Sensors must auto-resume after delay", adapter.lastRequestedGyro)
            assertTrue(session.state.value.sensorListenersActive)

            // Gesture after auto-resume must succeed
            performValidDoubleChop(session)
            assertEquals(1, adapter.hapticCount)
            assertEquals(1, adapter.overlayLaunchCount)
        }

    @Test
    fun pauseUntil_withPastOrCurrentTimestamp_resumesImmediately() =
        runTest {
            var currentWallMs = 1_000_000L
            val adapter = FakeMotionHardwareAdapter()
            val session =
                MotionSession(
                    hardware = adapter,
                    currentTimeMillis = { currentWallMs },
                    nowEpochMsProvider = { currentWallMs },
                    coroutineScope = this,
                )

            // First pause
            session.pauseUntil(currentWallMs + 5_000L)
            assertTrue(session.isPaused())

            // Pause with past timestamp -> immediately resumes
            session.pauseUntil(currentWallMs - 1_000L)
            assertFalse(session.isPaused())
            assertEquals(0L, session.pausedUntilEpochMs.value)
            assertTrue(session.state.value.sensorListenersActive)
        }
}
