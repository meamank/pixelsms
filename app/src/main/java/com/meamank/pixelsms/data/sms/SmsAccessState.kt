package com.meamank.pixelsms.data.sms

/** Snapshot of SMS access; obtain a fresh snapshot before protected operations. */
data class SmsAccessState(
    val isDefaultSmsApp: Boolean,
    val hasReadSmsPermission: Boolean,
    val hasReceiveSmsPermission: Boolean,
    val hasSendSmsPermission: Boolean
) {
    val canReadMessages: Boolean
        get() = isDefaultSmsApp && hasReadSmsPermission

    val canReceiveMessages: Boolean
        get() = isDefaultSmsApp && hasReceiveSmsPermission

    val canSendMessages: Boolean
        get() = isDefaultSmsApp && hasSendSmsPermission
}
