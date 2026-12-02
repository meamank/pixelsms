package com.meamank.pixelsms.data.sms

/** Position of the last message in a page ordered by date and ID descending. */
data class SmsPageKey(
    val timestampMillis: Long,
    val id: Long
)
