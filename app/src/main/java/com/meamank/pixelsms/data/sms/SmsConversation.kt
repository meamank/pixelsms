package com.meamank.pixelsms.data.sms

/** SMS-only thread summary; unread state covers all received SMS in the thread. */
data class SmsConversation(
    val threadId: Long,
    val latestMessage: SmsMessage,
    val messageCount: Int,
    val hasUnreadMessages: Boolean
)
