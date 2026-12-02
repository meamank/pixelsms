package com.meamank.pixelsms.data.sms

/** Position in an inbox ordered by latest SMS date and thread ID descending. */
data class SmsConversationPageKey(
    val timestampMillis: Long,
    val threadId: Long
)
