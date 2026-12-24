package dev.chopchop.search.settings

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.theme.ChopChopTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsScreenUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun engineToggleAndSensitivitySelection_emitExpectedActions() {
        val actions = mutableListOf<SettingsAction>()

        composeTestRule.setContent {
            ChopChopTheme {
                SettingsScreen(
                    uiState =
                        SettingsUiState(
                            userSettings = UserSettings(),
                            permissionStatus = PermissionStatus(hasOverlayPermission = true),
                            isServiceRunning = true,
                            isSensorListening = true,
                            isLoading = false,
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithTag("motion_engine_hero_tile").performClick()
        assertTrue(actions.contains(SettingsAction.ToggleService(false)))

        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToKey("gesture_sensitivity_bento")
        composeTestRule.onNodeWithTag("sensitivity_chip_high").performClick()
        assertTrue(actions.contains(SettingsAction.ChangeSensitivity(GestureSensitivity.HIGH)))
    }

    @Test
    fun hideAppsDialog_opensFiltersAndHandlesMultiActivitySamePackageItems() {
        val actions = mutableListOf<SettingsAction>()
        val multiActivityApps =
            listOf(
                AppItem("Work Dialer", "com.example.dialer", "WorkActivity"),
                AppItem("Personal Dialer", "com.example.dialer", "PersonalActivity"),
                AppItem("Chrome", "com.android.chrome", "MainActivity"),
            )

        composeTestRule.setContent {
            ChopChopTheme {
                SettingsScreen(
                    uiState =
                        SettingsUiState(
                            userSettings = UserSettings(),
                            permissionStatus = PermissionStatus(hasOverlayPermission = true),
                            isServiceRunning = true,
                            isSensorListening = true,
                            availableApps = multiActivityApps,
                            isLoading = false,
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToKey("search_index_bento")
        composeTestRule.onNodeWithTag("hide_apps_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hide_apps_search_field").assertExists()
        composeTestRule.onNodeWithText("Work Dialer").assertExists()
        composeTestRule.onNodeWithText("Personal Dialer").assertExists()
        composeTestRule.onNodeWithText("Chrome").assertExists()

        composeTestRule.onNodeWithTag("hide_apps_search_field").performTextInput("Personal")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Personal Dialer").assertExists()
        composeTestRule.onNodeWithText("Chrome").assertDoesNotExist()
        composeTestRule.onNodeWithText("Work Dialer").assertDoesNotExist()

        composeTestRule.onNodeWithText("Personal Dialer").performClick()
        assertTrue(actions.contains(SettingsAction.ToggleAppHidden("com.example.dialer", true)))
    }

    @Test
    fun practiceMeter_rendersLiveReadingAndTriggerState() {
        composeTestRule.setContent {
            ChopChopTheme {
                GesturePracticePanel(
                    gestureType = GestureType.DOUBLE_CHOP,
                    sensitivity = GestureSensitivity.MEDIUM,
                    isPracticeMode = true,
                    isSensorReady = true,
                    livePracticeReading = { 5.75f },
                    lastPracticeTrigger =
                        PracticeTriggerEvent(
                            gesture = GestureType.DOUBLE_CHOP,
                            peakValue = 14.0f,
                            unit = "m/s²",
                            triggerCount = 1,
                            timestampMs = 1_000L,
                        ),
                    onTogglePracticeMode = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("gesture_practice_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dot_matrix_visualizer").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sensor_reading_readout").assertIsDisplayed()
        composeTestRule.onNodeWithTag("practice_trigger_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("50%").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_scrollsToPracticePanelWhenPracticeModeEnabled() {
        composeTestRule.setContent {
            ChopChopTheme {
                SettingsScreen(
                    uiState =
                        SettingsUiState(
                            userSettings = UserSettings(),
                            permissionStatus = PermissionStatus(hasOverlayPermission = true),
                            isServiceRunning = true,
                            isSensorListening = true,
                            isPracticeMode = true,
                            isLoading = false,
                        ),
                    onAction = {},
                    livePracticeReading = { 5.75f },
                )
            }
        }

        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToKey("gesture_sensitivity_bento")
        composeTestRule.onNode(hasTestTag("gesture_and_sensitivity_bento")).assertIsDisplayed()
        composeTestRule.onNodeWithTag("gesture_practice_panel").assertIsDisplayed()
    }
}
