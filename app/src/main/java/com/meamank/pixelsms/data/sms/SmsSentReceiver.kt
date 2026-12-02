package com.meamank.pixelsms.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Explicit, non-exported PendingIntent target for platform send results. */
class SmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SMS_SENT) return
        val uri = intent.data ?: return
        if (uri.scheme != CALLBACK_SCHEME || uri.authority != "sent") return
        val segments = uri.pathSegments
        if (segments.size != 2) return
        val token = segments[0]
        val partIndex = segments[1].toIntOrNull() ?: return
        val sendResultCode = resultCode
        val applicationContext = context.applicationContext
        val pendingResult = goAsync()

        receiveScope.launch {
            try {
                SmsSender(applicationContext).handleSentResult(token, partIndex, sendResultCode)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                // Retained receipt files can be reconciled when access is available again.
                Log.e(TAG, "SMS result update failed (${exception.javaClass.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_SMS_SENT = "com.meamank.pixelsms.action.SMS_SENT"
        const val CALLBACK_SCHEME = "pixelsms-send"
        private const val TAG = "SmsSentReceiver"
        private val receiveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
