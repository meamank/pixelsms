package com.meamank.pixelsms.data.mms

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import com.meamank.pixelsms.data.messages.MAX_MESSAGE_RECIPIENTS
import com.meamank.pixelsms.data.messages.OutgoingAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sends one MMS to one or more recipients.
 *
 * The message row and its parts live in the Telephony provider, exactly where
 * the platform's MMS service expects them. That service builds the outgoing
 * PDU, applies the carrier APN and reports the result through [MmsSentReceiver].
 */
class MmsSender internal constructor(
    private val context: Context,
    private val store: OutgoingMmsStore,
    private val transport: OutgoingMmsTransport,
    private val limitBytes: (Int) -> Int = { mmsLimit(context, it) },
    private val threadIdFor: (List<String>) -> Long = {
        Telephony.Threads.getOrCreateThreadId(context, it.toSet())
    },
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(context: Context) : this(
        context.applicationContext,
        TelephonyOutgoingMmsStore(context.applicationContext.contentResolver),
        AndroidOutgoingMmsTransport(context.applicationContext),
    )

    suspend fun sendMessage(
        recipients: List<String>,
        body: String,
        attachments: List<OutgoingAttachment>,
        subscriptionId: Int,
    ): Uri = withContext(Dispatchers.IO) {
        if (!MmsAccess.canSend(context)) {
            throw SecurityException("MMS sending needs the default SMS role and SMS permissions")
        }
        require(subscriptionId in 0 until Int.MAX_VALUE) { "Select a valid SMS subscription" }
        val addresses = recipients.mapNotNull(::normalizeAddress).distinct()
        if (addresses.isEmpty()) throw IllegalArgumentException("Enter at least one phone number.")
        if (addresses.size > MAX_MESSAGE_RECIPIENTS) {
            throw IllegalArgumentException("An MMS can have at most $MAX_MESSAGE_RECIPIENTS recipients.")
        }
        if (body.isBlank() && attachments.isEmpty()) {
            throw IllegalArgumentException("Write a message or attach something.")
        }

        val limit = limitBytes(subscriptionId)
        val parts = MmsAttachmentPreparer(context, limit).prepare(attachments)
        val sentAt = now()
        val estimate = body.toByteArray(Charsets.UTF_8).size + parts.sumOf { it.bytes.size } + 2048
        if (estimate > limit) {
            throw MmsAttachmentException(
                "This message is too large for MMS. Remove an attachment or choose a smaller one.",
            )
        }
        val thread = threadIdFor(addresses)
        val uri = store.insert(
            addresses, body, parts, subscriptionId, thread, estimate, sentAt,
        )
        kotlin.runCatching { com.meamank.pixelsms.data.messages.ArchiveStore.get(context).unarchive(thread) }
        try {
            transport.send(Uri.parse("content://mms/${ContentUris.parseId(uri)}"), subscriptionId)
        } catch (exception: Exception) {
            // The row is already visible as "Sending"; show it as failed instead
            // of leaving a stale bubble behind.
            runCatching { store.markFailed(ContentUris.parseId(uri), MMS_ERROR_UNSPECIFIED) }
            throw exception
        }
        uri
    }

    private fun normalizeAddress(raw: String): String? {
        val clean = raw.filterNot { it in " ()-." }
        val digits = clean.removePrefix("+")
        return clean.takeIf { digits.isNotEmpty() && digits.all { it in '0'..'9' } }
    }

    internal companion object {
        const val MMS_ERROR_UNSPECIFIED = SmsManager.MMS_ERROR_UNSPECIFIED

        fun mmsLimit(context: Context, subscriptionId: Int): Int {
            val manager = manager(context, subscriptionId)
            val configured = runCatching {
                manager.carrierConfigValues?.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE)
            }.getOrNull()
            return configured?.takeIf { it in 32_000..5_000_000 } ?: DEFAULT_MMS_BYTES
        }

        @Suppress("DEPRECATION")
        private fun manager(context: Context, subscriptionId: Int): SmsManager =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val service = context.getSystemService(SmsManager::class.java)
                if (subscriptionId >= 0) service.createForSubscriptionId(subscriptionId) else service
            } else {
                if (subscriptionId >= 0) SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
                else SmsManager.getDefault()
            }

        private const val DEFAULT_MMS_BYTES = 1_000_000
    }
}

internal interface OutgoingMmsTransport {
    fun send(messageUri: Uri, subscriptionId: Int)
}

internal class AndroidOutgoingMmsTransport(
    private val context: Context,
) : OutgoingMmsTransport {
    override fun send(messageUri: Uri, subscriptionId: Int) {
        val id = android.content.ContentUris.parseId(messageUri)
        val intent = Intent(context, MmsSentReceiver::class.java).apply {
            action = MmsSentReceiver.ACTION_SENT
            data = Uri.Builder().scheme(CALLBACK_SCHEME).authority("sent").appendPath(id.toString()).build()
        }
        val callback = PendingIntent.getBroadcast(
            context,
            (id % Int.MAX_VALUE).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager(subscriptionId).sendMultimediaMessage(context, messageUri, null, null, callback)
    }

    @Suppress("DEPRECATION")
    private fun manager(subscriptionId: Int): SmsManager {
        require(subscriptionId in 0 until Int.MAX_VALUE)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subscriptionId)
        } else {
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        }
    }

    private companion object {
        const val CALLBACK_SCHEME = "pixelsms-mms"
    }
}
