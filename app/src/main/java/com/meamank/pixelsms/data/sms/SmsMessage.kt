package com.meamank.pixelsms.data.sms

data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String?,
    val body: String?,
    val timestampMillis: Long,
    val isRead: Boolean,
    val type: SmsMessageType,
    val subscriptionId: Int,
    val deliveryStatus: Int
)

enum class SmsMessageType{
    Inbox,
    Sent,
    Draft,
    Outbox,
    Failed,
    Queued,
    Unknown
}