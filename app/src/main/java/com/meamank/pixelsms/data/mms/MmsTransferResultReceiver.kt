package com.meamank.pixelsms.data.mms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

/** Only explicit, immutable transfer PendingIntents can reach this non-exported receiver. */
class MmsTransferResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESULT) return
        val uri = intent.data ?: return
        if (uri.scheme != "pixelsms-mms" || uri.authority != "result" || uri.pathSegments.size != 1) return
        val token = uri.pathSegments.single()
        if (!runCatching { UUID.fromString(token).toString() == token }.getOrDefault(false)) return
        val id = runCatching { intent.getStringExtra("id") }.getOrNull() ?: return
        if (!id.matches(Regex("[0-9a-f]{64}"))) return
        val result = resultCode
        val pending = goAsync()
        val applicationContext = context.applicationContext
        scope.launch {
            try {
                // Retain receipts even if the user changed default apps during the transfer.
                if (MmsReceiveStateStore(applicationContext).recordResult(id, token, result)) {
                    MmsWork.enqueue(applicationContext)
                }
            } catch (exception: Exception) {
                Log.e("MmsTransferResult", "MMS receipt failed (${exception.javaClass.simpleName})")
            } finally { pending.finish() }
        }
    }

    internal companion object {
        const val ACTION_RESULT = "com.meamank.pixelsms.MMS_TRANSFER_RESULT"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
