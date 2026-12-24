package dev.chopchop.search.service

import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.appContainer
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.testing.ShadowEnvironmentCompat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowEnvironmentCompat::class])
class ChopChopMotionServiceTest {
    private lateinit var app: Application
    private lateinit var controller: ServiceController<ChopChopMotionService>

    @Before
    fun setUp() {
        DiagnosticsLogger.resetForTesting()
        app = ApplicationProvider.getApplicationContext()
        val powerManager = app.getSystemService(PowerManager::class.java)
        val keyguardManager = app.getSystemService(KeyguardManager::class.java)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        controller = Robolectric.buildService(ChopChopMotionService::class.java).create()
    }

    @After
    fun tearDown() {
        controller.destroy()
        app.appContainer().motionSession.resume()
        DiagnosticsLogger.resetForTesting()
    }

    @Test
    fun startCommand_pauseAndResumeActions_updateMotionSessionState() {
        val motionSession = app.appContainer().motionSession

        controller
            .withIntent(
                Intent(app, ChopChopMotionService::class.java).apply {
                    action = ChopChopMotionService.ACTION_PAUSE_1H
                },
            ).startCommand(0, 1)

        assertTrue(motionSession.isPaused())
        assertTrue(motionSession.pausedUntilEpochMs.value > 0L)
        assertFalse(motionSession.state.value.sensorListenersActive)

        controller
            .withIntent(
                Intent(app, ChopChopMotionService::class.java).apply {
                    action = ChopChopMotionService.ACTION_RESUME
                },
            ).startCommand(0, 2)

        assertFalse(motionSession.isPaused())
        assertEquals(0L, motionSession.pausedUntilEpochMs.value)
    }

    @Test
    fun screenOffAndScreenOnBroadcasts_syncInteractiveStateAndLogReceivers() {
        val powerManager = app.getSystemService(PowerManager::class.java)
        val keyguardManager = app.getSystemService(KeyguardManager::class.java)

        controller.startCommand(0, 1)
        val motionSession = app.appContainer().motionSession
        motionSession.resume()

        // Screen off -> non-interactive & locked
        Shadows.shadowOf(powerManager).setIsInteractive(false)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(true)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        Shadows.shadowOf(app.mainLooper).idle()

        assertTrue(
            DiagnosticsLogger.entries.value.any {
                it.message.contains("Broadcast received: action=${Intent.ACTION_SCREEN_OFF}")
            },
        )

        // Screen on -> interactive & unlocked
        Shadows.shadowOf(powerManager).setIsInteractive(true)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        app.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
        Shadows.shadowOf(app.mainLooper).idle()

        assertTrue(
            DiagnosticsLogger.entries.value.any {
                it.message.contains("Broadcast received: action=${Intent.ACTION_SCREEN_ON}")
            },
        )
    }
}
