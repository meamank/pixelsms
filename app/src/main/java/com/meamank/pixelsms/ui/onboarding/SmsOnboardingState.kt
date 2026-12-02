package com.meamank.pixelsms.ui.onboarding

internal enum class SmsSetupStep { UNAVAILABLE, DEFAULT_APP, MESSAGE_ACCESS, NOTIFICATIONS, READY, READ_ONLY }

/** UI snapshot only; protected operations continue to check Android's current grants. */
internal data class SmsOnboardingState(
    val step: SmsSetupStep,
    val missingPermissions: List<String> = emptyList(),
    val needsSettings: Boolean = false,
    val showRationale: Boolean = false,
    val busy: Boolean = false,
    val roleDeclined: Boolean = false,
    val errorRes: Int? = null
) {
    val showApp: Boolean get() = step == SmsSetupStep.READY || step == SmsSetupStep.READ_ONLY
}

internal object SmsOnboardingPolicy {
    fun evaluate(
        available: Boolean,
        isDefault: Boolean,
        missingPermissions: List<String>,
        blockedPermissions: Set<String>,
        rationalePermissions: Set<String>,
        notificationsEnabled: Boolean,
        notificationChoiceMade: Boolean,
        notificationNeedsSettings: Boolean,
        setupCompleted: Boolean = false
    ): SmsOnboardingState = when {
        !available -> SmsOnboardingState(SmsSetupStep.UNAVAILABLE)
        !isDefault && setupCompleted -> SmsOnboardingState(SmsSetupStep.READ_ONLY)
        !isDefault -> SmsOnboardingState(SmsSetupStep.DEFAULT_APP)
        missingPermissions.isNotEmpty() -> SmsOnboardingState(
            SmsSetupStep.MESSAGE_ACCESS, missingPermissions,
            needsSettings = missingPermissions.any { it in blockedPermissions },
            showRationale = missingPermissions.any { it in rationalePermissions }
        )
        !notificationsEnabled && !notificationChoiceMade -> SmsOnboardingState(
            SmsSetupStep.NOTIFICATIONS, needsSettings = notificationNeedsSettings
        )
        else -> SmsOnboardingState(SmsSetupStep.READY)
    }
}
