package com.meamank.pixelsms.ui.onboarding

import org.junit.Assert.*
import org.junit.Test

class SmsOnboardingPolicyTest {
    @Test fun unsupportedDeviceDoesNotOfferPermissionPrompts() {
        assertEquals(SmsSetupStep.UNAVAILABLE, evaluate(available = false).step)
    }

    @Test fun defaultRoleComesBeforeRuntimePermissionRequests() {
        val state = evaluate(isDefault = false, missing = listOf("read", "send"))
        assertEquals(SmsSetupStep.DEFAULT_APP, state.step)
        assertTrue(state.missingPermissions.isEmpty())
    }

    @Test fun holdingPermissionsDoesNotReplaceDefaultRole() {
        assertEquals(SmsSetupStep.DEFAULT_APP, evaluate(isDefault = false, missing = emptyList()).step)
    }

    @Test fun requestsOnlyMissingMessagePermissionsAfterRoleIsHeld() {
        val state = evaluate(missing = listOf("receive-mms"))
        assertEquals(SmsSetupStep.MESSAGE_ACCESS, state.step)
        assertEquals(listOf("receive-mms"), state.missingPermissions)
    }

    @Test fun firstRequestIsNotTreatedAsPermanentDenial() {
        assertFalse(evaluate(missing = listOf("read")).needsSettings)
    }

    @Test fun permanentDenialOffersSettingsInsteadOfAnotherPrompt() {
        assertTrue(evaluate(missing = listOf("send"), blocked = setOf("send")).needsSettings)
    }

    @Test fun unrelatedBlockedPermissionDoesNotBlockARequest() {
        assertFalse(evaluate(missing = listOf("read"), blocked = setOf("send")).needsSettings)
    }

    @Test fun recoverableDenialShowsRationaleWithoutForcingSettings() {
        val state = evaluate(missing = listOf("read"), rationale = setOf("read"))
        assertTrue(state.showRationale)
        assertFalse(state.needsSettings)
    }

    @Test fun notificationsAreOfferedOnlyAfterAllMessageAccess() {
        assertEquals(SmsSetupStep.NOTIFICATIONS, evaluate(missing = emptyList()).step)
        assertEquals(SmsSetupStep.MESSAGE_ACCESS, evaluate(missing = listOf("receive-mms")).step)
    }

    @Test fun declinedOrSkippedNotificationsDoNotBlockInbox() {
        assertEquals(SmsSetupStep.READY, evaluate(missing = emptyList(), choiceMade = true).step)
    }

    @Test fun enabledNotificationsDoNotNeedAnotherPrompt() {
        assertEquals(SmsSetupStep.READY, evaluate(missing = emptyList(), notificationsEnabled = true).step)
    }

    @Test fun settingsIsUsedWhenNotificationPermissionCannotBeRequested() {
        val state = evaluate(missing = emptyList(), notificationNeedsSettings = true)
        assertEquals(SmsSetupStep.NOTIFICATIONS, state.step)
        assertTrue(state.needsSettings)
    }

    @Test fun returningFromSettingsWithRoleLostGatesInboxAgain() {
        assertEquals(SmsSetupStep.READY, evaluate(missing = emptyList(), choiceMade = true).step)
        assertEquals(SmsSetupStep.DEFAULT_APP,
            evaluate(isDefault = false, missing = emptyList(), choiceMade = true).step)
    }

    @Test fun completedSetupUsesReadOnlyAppWhenDefaultRoleAndGrantsAreLost() {
        val state = evaluate(isDefault = false, missing = listOf("read", "send"), setupCompleted = true)
        assertEquals(SmsSetupStep.READ_ONLY, state.step)
        assertTrue(state.showApp)
    }

    @Test fun defaultRestorationReturnsToLiveApp() {
        assertEquals(SmsSetupStep.READY,
            evaluate(missing = emptyList(), choiceMade = true, setupCompleted = true).step)
    }

    @Test fun setupHistoryDoesNotAuthorizeMissingPermissionsWhileDefault() {
        val state = evaluate(missing = listOf("read"), setupCompleted = true)
        assertEquals(SmsSetupStep.MESSAGE_ACCESS, state.step)
        assertFalse(state.showApp)
    }

    private fun evaluate(
        available: Boolean = true,
        isDefault: Boolean = true,
        missing: List<String> = listOf("read"),
        blocked: Set<String> = emptySet(),
        rationale: Set<String> = emptySet(),
        notificationsEnabled: Boolean = false,
        choiceMade: Boolean = false,
        notificationNeedsSettings: Boolean = false,
        setupCompleted: Boolean = false
    ) = SmsOnboardingPolicy.evaluate(available, isDefault, missing, blocked, rationale,
        notificationsEnabled, choiceMade, notificationNeedsSettings, setupCompleted)
}
