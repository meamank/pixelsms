package com.meamank.pixelsms.data.mms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Explicit, non-exported result target for platform MMS sends. */
class MmsSentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SENT) return
        val uri = intent.data ?: return
        if (uri.scheme != "pixelsms-mms" || uri.authority != "sent" || uri.pathSegments.size != 1) return
        val messageId = uri.pathSegments.single().toLongOrNull()?.takeIf { it > 0 } ?: return
        val result = resultCode
        val applicationContext = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                val store = TelephonyOutgoingMmsStore(applicationContext.contentResolver)
                if (result == Activity.RESULT_OK) {
                    store.markSent(messageId, System.currentTimeMillis())
                } else {
                    Log.d(TAG, "MMS $messageId failed with result $result")
                    store.markFailed(messageId, if (result > 0) result else MmsSender.MMS_ERROR_UNSPECIFIED)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "MMS result update failed (${exception.javaClass.simpleName})")
            } finally {
                pending.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_SENT = "com.meamank.pixelsms.action.MMS_SENT"
        private const val TAG = "MmsSentReceiver"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
