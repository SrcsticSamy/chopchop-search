package dev.chopchop.search.overlay

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SearchSnapshot
import dev.chopchop.search.search.SettingItem
import dev.chopchop.search.theme.ChopChopTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OverlayScreenUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleApps =
        listOf(
            AppItem("Camera", "com.android.camera", "CameraActivity"),
            AppItem("Chrome", "com.android.chrome", "MainActivity"),
        )

    @Test
    fun zeroState_rendersAppsAndHidesClearButton() {
        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "",
                                isZeroState = true,
                                zeroStateApps = sampleApps,
                            ),
                        ),
                )
            }
        }

        composeTestRule.onNodeWithTag("overlay_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Camera").assertIsDisplayed()
        composeTestRule.onNodeWithText("Chrome").assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_query_button").assertDoesNotExist()
    }

    @Test
    fun queryInputAndClearButton_emitQueryChangedAndClearQueryActions() {
        val actions = mutableListOf<OverlayAction>()
        var state by mutableStateOf(
            OverlayUiState(
                SearchSnapshot(
                    query = "",
                    isZeroState = true,
                    zeroStateApps = sampleApps,
                ),
            ),
        )

        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState = state,
                    onAction = { action ->
                        actions.add(action)
                        when (action) {
                            is OverlayAction.QueryChanged -> {
                                state =
                                    OverlayUiState(
                                        SearchSnapshot(
                                            query = action.query,
                                            isZeroState = action.query.isBlank(),
                                            appResults = sampleApps.filter { it.label.contains(action.query, ignoreCase = true) },
                                        ),
                                    )
                            }
                            OverlayAction.ClearQuery -> {
                                state =
                                    OverlayUiState(
                                        SearchSnapshot(
                                            query = "",
                                            isZeroState = true,
                                            zeroStateApps = sampleApps,
                                        ),
                                    )
                            }
                            else -> Unit
                        }
                    },
                )
            }
        }

        composeTestRule.onNodeWithTag("search_input").performTextInput("chr")
        composeTestRule.waitForIdle()

        assertTrue(actions.any { it == OverlayAction.QueryChanged("chr") })
        composeTestRule.onNodeWithTag("clear_query_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("clear_query_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(actions.contains(OverlayAction.ClearQuery))
        composeTestRule.onNodeWithTag("clear_query_button").assertDoesNotExist()
    }

    @Test
    fun categoryTabSwitch_emitsCategorySelectedAction() {
        val actions = mutableListOf<OverlayAction>()
        val wifiSetting = SettingItem("wifi", "Wi-Fi", intentAction = "android.settings.WIFI_SETTINGS")

        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "w",
                                isZeroState = false,
                                settingResults = listOf(wifiSetting),
                            ),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithTag("category_pill_settings").performClick()
        composeTestRule.waitForIdle()

        assertTrue(actions.contains(OverlayAction.CategorySelected(SearchCategory.SETTINGS)))
    }

    @Test
    fun scrimClick_invokesBeginDismissAndEmitsDismissRequested() {
        var beginDismissCount = 0
        val actions = mutableListOf<OverlayAction>()

        var exitFadeCompleted = false
        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "",
                                isZeroState = true,
                                zeroStateApps = sampleApps,
                            ),
                        ),
                    onAction = { actions.add(it) },
                    onBeginDismiss = { beginDismissCount++ },
                    onExitFadeComplete = { exitFadeCompleted = true },
                )
            }
        }

        composeTestRule.onNodeWithTag("overlay_scrim").performTouchInput {
            click(Offset(centerX, 16f))
        }
        composeTestRule.mainClock.advanceTimeBy(300)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        composeTestRule.waitForIdle()

        assertTrue("beginDismissCount=$beginDismissCount, exitFade=$exitFadeCompleted, actions=$actions", beginDismissCount == 1)
        assertTrue("exitFade=$exitFadeCompleted, actions=$actions", exitFadeCompleted)
        assertTrue("actions=$actions", actions.contains(OverlayAction.DismissRequested))
    }

    @Test
    fun dragHandle_isDisplayed_andUpwardSwipeDismisses() {
        var beginDismissCount = 0
        var exitFadeCompleted = false
        val actions = mutableListOf<OverlayAction>()

        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "",
                                isZeroState = true,
                                zeroStateApps = sampleApps,
                            ),
                        ),
                    onAction = { actions.add(it) },
                    onBeginDismiss = { beginDismissCount++ },
                    onExitFadeComplete = { exitFadeCompleted = true },
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(350)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("overlay_drag_handle", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("overlay_drag_handle", useUnmergedTree = true).performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 420f, durationMillis = 120)
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        composeTestRule.waitForIdle()

        assertEquals(1, beginDismissCount)
        assertTrue(exitFadeCompleted)
        assertTrue(actions.contains(OverlayAction.DismissRequested))
    }

    @Test
    fun shortSlowUpwardDrag_andDownwardSwipe_doNotDismiss() {
        var beginDismissCount = 0
        val actions = mutableListOf<OverlayAction>()

        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "",
                                isZeroState = true,
                                zeroStateApps = sampleApps,
                            ),
                        ),
                    onAction = { actions.add(it) },
                    onBeginDismiss = { beginDismissCount++ },
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(350)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("overlay_drag_handle", useUnmergedTree = true).performTouchInput {
            swipeUp(startY = centerY, endY = centerY - 45f, durationMillis = 600)
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("overlay_drag_handle", useUnmergedTree = true).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 420f, durationMillis = 120)
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        assertEquals(0, beginDismissCount)
        assertFalse(actions.contains(OverlayAction.DismissRequested))
    }

    @Test
    fun appClick_emitsAppClickedAction() {
        val actions = mutableListOf<OverlayAction>()

        composeTestRule.setContent {
            ChopChopTheme {
                OverlayScreen(
                    uiState =
                        OverlayUiState(
                            SearchSnapshot(
                                query = "",
                                isZeroState = true,
                                zeroStateApps = sampleApps,
                            ),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithText("Camera").performClick()
        composeTestRule.waitForIdle()

        val clicked = actions.filterIsInstance<OverlayAction.AppClicked>().firstOrNull()
        assertEquals(sampleApps[0], clicked?.app)
    }
}
