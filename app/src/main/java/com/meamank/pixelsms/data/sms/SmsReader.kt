package com.meamank.pixelsms.data.sms

import android.content.ContentResolver
import android.provider.Telephony
import android.telephony.SubscriptionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

class SmsReader(
    private val contentResolver: ContentResolver
) {
    suspend fun readMessages(
        threadId: Long? = null,
        pageSize: Int = 100,
        before: SmsPageKey? = null
    ): List<SmsMessage> = withContext(Dispatchers.IO) {
        require(pageSize in 1..500) { "pageSize must be between 1 and 500" }

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.READ,
            Telephony.Sms.TYPE,
            Telephony.Sms.SUBSCRIPTION_ID,
            Telephony.Sms.STATUS
        )

        val conditions = mutableListOf<String>()
        val arguments = mutableListOf<String>()

        if (threadId != null) {
            conditions.add("${Telephony.Sms.THREAD_ID} = ?")
            arguments.add(threadId.toString())
        }

        if (before != null) {
            conditions.add(
                "(${Telephony.Sms.DATE} < ? OR " +
                    "(${Telephony.Sms.DATE} = ? AND ${Telephony.Sms._ID} < ?))"
            )
            arguments.add(before.timestampMillis.toString())
            arguments.add(before.timestampMillis.toString())
            arguments.add(before.id.toString())
        }

        val selection = conditions.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
        val selectionArgs = arguments.takeIf { it.isNotEmpty() }?.toTypedArray()

        val cursor = contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms._ID} DESC"
        ) ?: throw IOException("SMS provider returned a null cursor")

        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(Telephony.Sms._ID)
            val threadIdIndex =
                it.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val addressIndex =
                it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIndex = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIndex = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
            val readIndex = it.getColumnIndexOrThrow(Telephony.Sms.READ)
            val typeIndex = it.getColumnIndexOrThrow(Telephony.Sms.TYPE)
            val subscriptionIndex =
                it.getColumnIndexOrThrow(Telephony.Sms.SUBSCRIPTION_ID)
            val statusIndex =
                it.getColumnIndexOrThrow(Telephony.Sms.STATUS)

            val messages = mutableListOf<SmsMessage>()

            while (messages.size < pageSize && it.moveToNext()) {
                ensureActive()

                messages.add(
                    SmsMessage(
                        id = it.getLong(idIndex),
                        threadId = it.getLong(threadIdIndex),
                        address = if (it.isNull(addressIndex)) {
                            null
                        } else {
                            it.getString(addressIndex)
                        },
                        body = if (it.isNull(bodyIndex)) {
                            null
                        } else {
                            it.getString(bodyIndex)
                        },
                        timestampMillis = it.getLong(dateIndex),
                        isRead = it.getInt(readIndex) != 0,
                        type = mapMessageType(it.getInt(typeIndex)),
                        subscriptionId = if (it.isNull(subscriptionIndex)) {
                            SubscriptionManager.INVALID_SUBSCRIPTION_ID
                        } else {
                            it.getInt(subscriptionIndex)
                        },
                        deliveryStatus = if (it.isNull(statusIndex)) {
                            Telephony.Sms.STATUS_NONE
                        } else {
                            it.getInt(statusIndex)
                        }
                    )
                )
            }

            messages
        }
    }

    private fun mapMessageType(value: Int): SmsMessageType =
        when (value) {
            Telephony.Sms.MESSAGE_TYPE_INBOX -> SmsMessageType.Inbox
            Telephony.Sms.MESSAGE_TYPE_SENT -> SmsMessageType.Sent
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> SmsMessageType.Draft
            Telephony.Sms.MESSAGE_TYPE_OUTBOX -> SmsMessageType.Outbox
            Telephony.Sms.MESSAGE_TYPE_FAILED -> SmsMessageType.Failed
            Telephony.Sms.MESSAGE_TYPE_QUEUED -> SmsMessageType.Queued
            else -> SmsMessageType.Unknown
        }
}
