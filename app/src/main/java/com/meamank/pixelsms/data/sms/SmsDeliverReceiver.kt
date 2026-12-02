package com.meamank.pixelsms.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsMessage as PlatformSmsMessage
import android.telephony.SubscriptionManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Stores ordinary text SMS, then attempts a notification without affecting storage success. */
class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val receivedTimestampMillis = System.currentTimeMillis()
        val applicationContext = context.applicationContext
        val pendingResult = goAsync()

        receiveScope.launch {
            try {
                val accessChecker = SmsAccessChecker(applicationContext)
                check(accessChecker.checkAccess().canReceiveMessages) {
                    "SMS receive access is unavailable"
                }

                val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                require(!parts.isNullOrEmpty()) { "Incoming SMS contains no message parts" }

                // Flash SMS needs a dedicated presentation flow, not silent inbox storage.
                if (parts.any { it.messageClass == PlatformSmsMessage.MessageClass.CLASS_0 }) {
                    pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_UNSUPPORTED)
                    return@launch
                }

                val firstPart = parts.first()
                val address = firstPart.originatingAddress
                require(!address.isNullOrBlank()) { "Incoming SMS contains no sender address" }

                val body = buildString {
                    for (part in parts) {
                        require(part.originatingAddress == address) {
                            "Incoming SMS parts have inconsistent sender addresses"
                        }
                        append(requireNotNull(part.messageBody) {
                            "Incoming SMS contains a non-text message part"
                        })
                    }
                }

                if (com.meamank.pixelsms.data.messages.BlockedSenderStore.get(applicationContext)
                        .isBlocked(address)
                ) {
                    // A blocked sender is handled without storing or notifying.
                    pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_HANDLED)
                    return@launch
                }

                // The role or permission may have changed while decoding the broadcast.
                check(accessChecker.checkAccess().canReceiveMessages) {
                    "SMS receive access is unavailable"
                }

                val messageUri = IncomingSmsWriter(applicationContext.contentResolver).insertMessage(
                    address = address,
                    body = body,
                    receivedTimestampMillis = receivedTimestampMillis,
                    sentTimestampMillis = firstPart.timestampMillis,
                    subscriptionId = readSubscriptionId(intent)
                )
                unarchiveThread(applicationContext, messageUri)

                try { com.meamank.pixelsms.data.finance.FinanceSync.enqueue(applicationContext) } catch (_: Exception) { }
                pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_HANDLED)

                try {
                    IncomingSmsNotifier(applicationContext).showIncomingMessage(
                        messageUri = messageUri,
                        address = address,
                        body = body,
                        receivedTimestampMillis = receivedTimestampMillis
                    )
                } catch (exception: Exception) {
                    // A notification failure must not turn a successful insert into a retry.
                    Log.w(TAG, "SMS notification failed (${exception.javaClass.simpleName})")
                }
            } catch (exception: CancellationException) {
                pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR)
                throw exception
            } catch (exception: Exception) {
                pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR)
                // Do not log sender addresses, message bodies, PDUs, or exception details.
                Log.e(TAG, "Incoming SMS storage failed (${exception.javaClass.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readSubscriptionId(intent: Intent): Int {
        val extras = intent.extras ?: return SubscriptionManager.INVALID_SUBSCRIPTION_ID
        // SMS_DELIVER documents "subscription"; accept the standard extra as a fallback.
        val keys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            listOf("subscription", SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX)
        } else {
            listOf("subscription")
        }
        for (key in keys) {
            val value = (extras.get(key) as? Number)?.toLong() ?: continue
            if (value in 0..Int.MAX_VALUE.toLong()) return value.toInt()
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    /** A newly delivered message brings its conversation back from the archive. */
    private fun unarchiveThread(context: Context, messageUri: android.net.Uri) {
        runCatching {
            context.contentResolver.query(
                messageUri,
                arrayOf(Telephony.Sms.THREAD_ID),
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

    private companion object {
        const val TAG = "SmsDeliverReceiver"
        val receiveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
