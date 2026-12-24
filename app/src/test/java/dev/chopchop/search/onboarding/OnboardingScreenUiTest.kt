package dev.chopchop.search.onboarding

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import dev.chopchop.search.R
import dev.chopchop.search.theme.ChopChopTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OnboardingScreenUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun onboardingSteps_enforceRequiredOverlayAndEnableFinishWhenGranted() {
        val actions = mutableListOf<OnboardingAction>()

        composeTestRule.setContent {
            ChopChopTheme {
                OnboardingScreen(
                    uiState =
                        OnboardingUiState(
                            permissionStatus = PermissionStatus(hasOverlayPermission = false),
                            oemGuide = OemBatteryGuideResolver.forManufacturer("Nothing"),
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        composeTestRule.onNodeWithText(context.getString(R.string.onboarding_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.onboarding_overlay_title)).assertIsDisplayed()
        composeTestRule
            .onNodeWithText(context.getString(R.string.onboarding_finish_setup))
            .assertIsNotEnabled()

        composeTestRule
            .onNodeWithText(context.getString(R.string.onboarding_overlay_action))
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(actions.contains(OnboardingAction.RequestOverlayPermission))
    }

    @Test
    fun oemGuide_expandsStepsOnClick_andContinueEnabledWhenOverlayGranted() {
        val actions = mutableListOf<OnboardingAction>()
        val oemGuide = OemBatteryGuideResolver.forManufacturer("Nothing")
        val brandName = context.getString(oemGuide.brand.displayNameRes)

        composeTestRule.setContent {
            ChopChopTheme {
                OnboardingScreen(
                    uiState =
                        OnboardingUiState(
                            permissionStatus = PermissionStatus(hasOverlayPermission = true),
                            oemGuide = oemGuide,
                        ),
                    onAction = { actions.add(it) },
                )
            }
        }

        val guideButtonText = context.getString(R.string.onboarding_view_guide, brandName)
        val guideTitle = context.getString(oemGuide.titleRes)

        composeTestRule.onNodeWithText(guideTitle).assertDoesNotExist()
        composeTestRule.onNodeWithText(guideButtonText).performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(guideTitle).performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithText(context.getString(R.string.onboarding_continue))
            .assertIsEnabled()
            .performClick()
        assertTrue(actions.contains(OnboardingAction.FinishOnboarding))
    }
}
