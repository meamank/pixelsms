package com.meamank.pixelsms.data.mms

import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager

/** Raw carrier envelope, not a decoded or downloaded MMS message. */
internal data class MmsPush(
    val transactionId: Int,
    val pduType: Int,
    val header: ByteArray,
    val data: ByteArray,
    val subscriptionId: Int,
    val receivedTimestampMillis: Long
) {
    fun validate() {
        require(transactionId in 0..255 && pduType in 0..255)
        require(header.size <= MAX_HEADER_BYTES)
        require(data.isNotEmpty() && data.size <= MAX_DATA_BYTES)
        require(subscriptionId == -1 || subscriptionId in 0 until Int.MAX_VALUE)
        require(receivedTimestampMillis >= 0)
    }

    companion object {
        const val MIME_TYPE = "application/vnd.wap.mms-message"
        const val MAX_HEADER_BYTES = 64 * 1024
        const val MAX_DATA_BYTES = 256 * 1024
    }
}

internal object MmsPushParser {
    /** Only validates the broadcast envelope; MMS PDU decoding is a separate step. */
    @Suppress("DEPRECATION")
    fun parse(intent: Intent, receivedTimestampMillis: Long): MmsPush? = try {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION ||
            intent.type != MmsPush.MIME_TYPE
        ) null else {
            val extras = intent.extras
            val transactionId = extras?.get("transactionId") as? Int
            val pduType = extras?.get("pduType") as? Int
            val header = extras?.get("header") as? ByteArray
            val data = extras?.get("data") as? ByteArray
            if (transactionId == null || pduType == null || header == null || data == null) null
            else {
                val keys = mutableListOf("subscription")
                if (Build.VERSION.SDK_INT >= 26) keys += SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX
                val ids = keys.filter { extras.containsKey(it) }.map { key ->
                    val value = when (val raw = extras.get(key)) {
                        is Int -> raw.toLong()
                        is Long -> raw
                        else -> throw IllegalArgumentException("Invalid MMS subscription")
                    }
                    require(value == -1L || value in 0 until Int.MAX_VALUE.toLong())
                    value.toInt()
                }.filter { it >= 0 }.distinct()
                require(ids.size <= 1) { "Conflicting MMS subscriptions" }
                MmsPush(
                    transactionId, pduType, header.copyOf(), data.copyOf(),
                    ids.singleOrNull() ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    receivedTimestampMillis
                ).also { it.validate() }
            }
        }
    } catch (_: RuntimeException) {
        null
    }
}
