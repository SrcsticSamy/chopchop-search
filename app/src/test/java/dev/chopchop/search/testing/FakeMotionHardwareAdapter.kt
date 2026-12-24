package dev.chopchop.search.testing

import dev.chopchop.search.gesture.CallAudioState
import dev.chopchop.search.gesture.MotionHardwareAdapter
import dev.chopchop.search.gesture.SensorSubscriptionState

/**
 * Shared fake [MotionHardwareAdapter] for unit tests.
 */
class FakeMotionHardwareAdapter : MotionHardwareAdapter {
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
