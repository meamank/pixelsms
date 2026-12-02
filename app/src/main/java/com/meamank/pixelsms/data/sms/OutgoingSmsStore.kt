package com.meamank.pixelsms.data.sms

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony
import java.io.IOException

/** Provider operations run on the sender's IO dispatcher. */
internal interface OutgoingSmsStore {
    fun insertOutbox(address: String, body: String, subscriptionId: Int): Uri
    fun markSent(messageId: Long)
    fun markDeliveryPending(messageId: Long) {}
    fun markDelivery(messageId: Long, status: Int) {}
    fun markFailed(messageId: Long, errorCode: Int)
}

internal class TelephonyOutgoingSmsStore(
    private val contentResolver: ContentResolver
) : OutgoingSmsStore {
    override fun insertOutbox(address: String, body: String, subscriptionId: Int): Uri {
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, address)
            put(Telephony.Sms.BODY, body)
            put(Telephony.Sms.SUBSCRIPTION_ID, subscriptionId)
            put(Telephony.Sms.DATE, System.currentTimeMillis())
            put(Telephony.Sms.DATE_SENT, 0L)
            put(Telephony.Sms.READ, 1)
            put(Telephony.Sms.SEEN, 1)
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_NONE)
        }
        return contentResolver.insert(Telephony.Sms.Outbox.CONTENT_URI, values)
            ?: throw IOException("SMS provider did not create an outbox message")
    }

    override fun markSent(messageId: Long) {
        updateOutbox(messageId, ContentValues().apply {
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_SENT)
            put(Telephony.Sms.DATE_SENT, System.currentTimeMillis())
            // Sent callbacks do not establish delivery to the recipient.
            put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_NONE)
            put(Telephony.Sms.ERROR_CODE, 0)
        })
    }

    override fun markFailed(messageId: Long, errorCode: Int) {
        updateOutbox(messageId, ContentValues().apply {
            put(Telephony.Sms.TYPE, Telephony.Sms.MESSAGE_TYPE_FAILED)
            put(Telephony.Sms.ERROR_CODE, errorCode)
        })
    }

    override fun markDeliveryPending(messageId: Long) {
        contentResolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
            ContentValues().apply { put(Telephony.Sms.STATUS, Telephony.Sms.STATUS_PENDING) },
            "type = 2 AND status = ?", arrayOf(Telephony.Sms.STATUS_NONE.toString()))
    }
    override fun markDelivery(messageId: Long, status: Int) {
        contentResolver.update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
            ContentValues().apply { put(Telephony.Sms.STATUS, status) },
            "type = 2 AND status != 0", null)
    }

    private fun updateOutbox(messageId: Long, values: ContentValues) {
        // Never let late callbacks overwrite a deleted, failed, or already-sent message.
        contentResolver.update(
            ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, messageId),
            values,
            "${Telephony.Sms.TYPE} = ?",
            arrayOf(Telephony.Sms.MESSAGE_TYPE_OUTBOX.toString())
        )
    }
}
