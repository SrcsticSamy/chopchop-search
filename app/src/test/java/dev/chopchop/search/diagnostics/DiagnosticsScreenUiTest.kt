package dev.chopchop.search.diagnostics

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.R
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.testing.ShadowEnvironmentCompat
import dev.chopchop.search.theme.ChopChopTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [ShadowEnvironmentCompat::class])
class DiagnosticsScreenUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        DiagnosticsLogger.resetForTesting()
    }

    @After
    fun tearDown() {
        DiagnosticsLogger.resetForTesting()
    }

    @Test
    fun emptyState_rendersEventLogHeaderAndEmptyLogMessage() {
        composeTestRule.setContent {
            ChopChopTheme {
                DiagnosticsSheet(
                    onDismiss = {},
                    onShareLog = {},
                    onClearLog = {},
                    onTestBackgroundLaunch = {},
                    motionSession = MotionSession(),
                )
            }
        }

        val emptyTitle = context.getString(R.string.diagnostics_empty_log_title)
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToKey("event_log_header")
        composeTestRule.onNodeWithTag("event_log_header").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToKey("empty_log_state")
        composeTestRule.onNodeWithText(emptyTitle).assertIsDisplayed()
    }

    @Test
    fun populatedLogEntries_renderVirtualizedRowsInSheet() {
        DiagnosticsLogger.info("MotionService", "Sensors registered")
        DiagnosticsLogger.warn("SearchRepo", "Contacts permission missing")

        composeTestRule.setContent {
            ChopChopTheme {
                DiagnosticsSheet(
                    onDismiss = {},
                    onShareLog = {},
                    onClearLog = {},
                    onTestBackgroundLaunch = {},
                    motionSession = MotionSession(),
                )
            }
        }

        composeTestRule.onNode(hasScrollToKeyAction()).assertIsDisplayed()
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText("Sensors registered"))
        composeTestRule.onNodeWithText("Sensors registered").assertIsDisplayed()
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText("Contacts permission missing"))
        composeTestRule.onNodeWithText("Contacts permission missing").assertIsDisplayed()
    }
}
