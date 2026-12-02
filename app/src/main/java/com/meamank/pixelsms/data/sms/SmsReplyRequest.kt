package com.meamank.pixelsms.data.sms

internal data class SmsReplyRequest(
    val recipient: String,
    val body: String,
    val subscriptionId: Int?,
    val showUi: Boolean
)
