package com.meamank.pixelsms.data.sms

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.UUID

class SmsSender internal constructor(
    private val context: Context,
    private val outbox: OutgoingSmsStore,
    private val transport: SmsTransport,
    private val attempts: SmsSendAttemptStore,
    private val checkAccess: () -> SmsAccessState
) {
    constructor(context: Context) : this(
        context.applicationContext,
        TelephonyOutgoingSmsStore(context.applicationContext.contentResolver),
        AndroidSmsTransport(context.applicationContext),
        SmsSendAttemptStore(context.applicationContext),
        { SmsAccessChecker(context.applicationContext).checkAccess() }
    )

    /**
     * Accepts one recipient and an explicit SIM subscription. A return value means submitted,
     * not sent or delivered. Never automatically retry this operation after interruption.
     */
    suspend fun sendMessage(address: String, body: String, subscriptionId: Int): Uri =
        withContext(Dispatchers.IO) {
            requireSendAccess()
            require(subscriptionId in 0 until Int.MAX_VALUE) { "Select a valid SMS subscription" }
            val destination = address.filterNot { it in " ()-." }
            val digits = destination.removePrefix("+")
            require(digits.isNotEmpty() && digits.all { it in '0'..'9' }) {
                "SMS sending requires one numeric recipient"
            }
            require(body.isNotBlank()) { "SMS body cannot be blank" }

            val parts = transport.divideMessage(body, subscriptionId)
            check(parts.isNotEmpty()) { "SMS could not be divided into message parts" }
            ensureActive()
            requireSendAccess()

            val messageUri = outbox.insertOutbox(destination, body, subscriptionId)
            unarchiveThread(messageUri)
            val attempt = SmsSendAttempt(
                token = UUID.randomUUID().toString(),
                messageId = ContentUris.parseId(messageUri),
                partCount = parts.size,
                deliveryRequested = transport.supportsDeliveryReports
            )
            try {
                attempts.create(attempt)
                val sentIntents = parts.indices.map { partIndex ->
                    sentIntent(attempt.token, partIndex)
                }
                requireSendAccess()
                transport.submit(destination, parts, subscriptionId, sentIntents,
                    if (attempt.deliveryRequested) parts.indices.map { SmsDeliveredReceiver.pendingIntent(context, attempt.token, it) } else emptyList())
            } catch (exception: Exception) {
                try {
                    requireSendAccess()
                    outbox.markFailed(attempt.messageId, SmsManager.RESULT_ERROR_GENERIC_FAILURE)
                    attempts.remove(attempt.token)
                } catch (cleanupException: Exception) {
                    exception.addSuppressed(cleanupException)
                }
                throw exception
            }
            messageUri
        }

    /** Sending into an archived conversation revives it immediately. */
    private fun unarchiveThread(messageUri: Uri) {
        runCatching {
            context.contentResolver.query(
                messageUri,
                arrayOf(android.provider.Telephony.Sms.THREAD_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    com.meamank.pixelsms.data.messages.ArchiveStore.get(context)
                        .unarchive(cursor.getLong(0))
                }
            }
        }
    }

    internal suspend fun handleSentResult(token: String, partIndex: Int, resultCode: Int) =
        withContext(Dispatchers.IO) {
            // Save known receipts even if the SMS role was revoked after submission.
            val attempt = attempts.recordResult(token, partIndex, resultCode)
                ?: return@withContext
            applyProgress(attempt)
        }

    internal suspend fun handleDeliveryResult(token: String, partIndex: Int, status: Int) = withContext(Dispatchers.IO) {
        val attempt = attempts.recordDelivery(token, partIndex, status) ?: return@withContext
        applyProgress(attempt)
    }

    /** Recovers saved callback outcomes only. It never submits or resends an SMS. */
    suspend fun reconcileSendResults() = withContext(Dispatchers.IO) {
        requireSendAccess()
        for (attempt in attempts.all()) {
            ensureActive()
            if (System.currentTimeMillis() - attempt.createdAtMillis > 30L * 24 * 60 * 60 * 1000 && attempt.isComplete) {
                SmsDeliveredReceiver.cancel(context, attempt.token, attempt.partCount)
                attempts.remove(attempt.token)
            } else applyProgress(attempt)
        }
    }

    private fun applyProgress(attempt: SmsSendAttempt) {
        requireSendAccess()
        val failure = attempt.failureCode
        when {
            failure != null -> outbox.markFailed(attempt.messageId, failure)
            attempt.isComplete -> outbox.markSent(attempt.messageId)
            else -> return
        }
        if (!attempt.isComplete) return
        if (failure == null && attempt.deliveryRequested) {
            outbox.markDeliveryPending(attempt.messageId)
            when {
                attempt.deliveryFailed -> outbox.markDelivery(attempt.messageId, android.provider.Telephony.Sms.STATUS_FAILED)
                attempt.deliveryComplete -> outbox.markDelivery(attempt.messageId, android.provider.Telephony.Sms.STATUS_COMPLETE)
                attempt.deliveryFinal -> outbox.markDelivery(attempt.messageId, android.provider.Telephony.Sms.STATUS_NONE)
                else -> return
            }
        }
        SmsDeliveredReceiver.cancel(context, attempt.token, attempt.partCount)
        attempts.remove(attempt.token)
    }

    private fun requireSendAccess() {
        if (!checkAccess().canSendMessages) {
            throw SecurityException("Default SMS role and send permission are required")
        }
    }

    private fun sentIntent(token: String, partIndex: Int): PendingIntent {
        val intent = Intent(context, SmsSentReceiver::class.java).apply {
            action = SmsSentReceiver.ACTION_SMS_SENT
            data = Uri.Builder().scheme(SmsSentReceiver.CALLBACK_SCHEME)
                .authority("sent").appendPath(token).appendPath(partIndex.toString()).build()
        }
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
