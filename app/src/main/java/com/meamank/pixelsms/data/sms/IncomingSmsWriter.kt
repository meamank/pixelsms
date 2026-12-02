package com.meamank.pixelsms.data.sms

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony
import android.telephony.SubscriptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class IncomingSmsWriter(
    private val contentResolver: ContentResolver
) {
    /** Caller must hold the default SMS role; the provider enforces write access. */
    suspend fun insertMessage(
        address: String,
        body: String,
        receivedTimestampMillis: Long,
        sentTimestampMillis: Long,
        subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    ): Uri = withContext(Dispatchers.IO) {
        require(address.isNotBlank()) { "Incoming SMS requires a sender address" }

        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.DATE, receivedTimestampMillis)
            put(Telephony.Sms.DATE_SENT, sentTimestampMillis)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            if (subscriptionId >= 0) {
                put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            }
        }

        contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            ?: throw IOException("SMS provider did not insert the incoming message")
    }
}
