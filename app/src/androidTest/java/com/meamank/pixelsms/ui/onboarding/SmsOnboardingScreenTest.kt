package com.meamank.pixelsms.ui.onboarding

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meamank.pixelsms.ui.theme.PixelSmsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Stateless screens and fake callbacks only; never launches real role or permission requests. */
@RunWith(AndroidJUnit4::class)
class SmsOnboardingScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun defaultStepRequiresExplicitTapAndDoesNotOfferNotificationSkip() {
        var requests = 0
        show(SmsOnboardingState(SmsSetupStep.DEFAULT_APP), onPrimary = { requests++ })
        compose.onNodeWithText("Make PixelSMS your messaging app").assertIsDisplayed()
        compose.onNodeWithText("Not now").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, requests) }
        compose.onNodeWithText("Choose default app").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun blockedMessageAccessOffersSettings() {
        var settingsRequests = 0
        show(SmsOnboardingState(SmsSetupStep.MESSAGE_ACCESS, needsSettings = true),
            onPrimary = { settingsRequests++ })
        compose.onNodeWithText("Open Settings").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, settingsRequests) }
        compose.onNodeWithText("Not now").assertDoesNotExist()
    }

    @Test fun notificationsCanBeSkippedWithoutRequestingPermission() {
        var requests = 0
        var skips = 0
        show(SmsOnboardingState(SmsSetupStep.NOTIFICATIONS), { requests++ }, { skips++ })
        compose.onNodeWithText("Not now").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, requests); assertEquals(1, skips) }
    }

    @Test fun pendingAndroidRequestDisablesFurtherTaps() {
        show(SmsOnboardingState(SmsSetupStep.DEFAULT_APP, busy = true))
        compose.onNodeWithText("Waiting for Android…").performScrollTo().assertIsNotEnabled()
    }

    @Test fun cancelledDefaultPickerKeepsRecoveryActionVisible() {
        show(SmsOnboardingState(SmsSetupStep.DEFAULT_APP, roleDeclined = true))
        compose.onNodeWithText("Setup is paused. Choose PixelSMS in the Android picker when you’re ready to continue.")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Choose default app").performScrollTo().assertIsEnabled()
    }

    private fun show(state: SmsOnboardingState, onPrimary: () -> Unit = {}, onSkip: () -> Unit = {}) {
        compose.setContent { PixelSmsTheme { SmsOnboardingScreen(state, onPrimary, onSkip) } }
        compose.waitForIdle()
    }
}
