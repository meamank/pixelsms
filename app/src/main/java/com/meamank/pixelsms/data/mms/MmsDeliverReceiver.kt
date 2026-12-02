package com.meamank.pixelsms.data.mms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import com.meamank.pixelsms.data.sms.DefaultSmsAppChecker
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Stages the push before handing it to durable work; never waits for carrier IO here. */
class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION ||
            intent.type != MmsPush.MIME_TYPE
        ) return
        val receivedAt = System.currentTimeMillis()
        val applicationContext = context.applicationContext
        val pendingResult = goAsync()
        receiveScope.launch {
            try {
                check(
                    DefaultSmsAppChecker.isDefault(applicationContext) &&
                        ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.RECEIVE_MMS) ==
                        PackageManager.PERMISSION_GRANTED
                ) { "MMS receive access is unavailable" }
                // Keep periodic recovery even if the process dies between staging and enqueueing.
                MmsWork.scheduleRecovery(applicationContext).result.get()
                val push = requireNotNull(MmsPushParser.parse(intent, receivedAt)) {
                    "Invalid MMS broadcast envelope"
                }
                MmsPushStore(applicationContext).enqueue(push)
                MmsWork.enqueue(applicationContext)
                // Means the envelope is durably staged, not that an MMS has been downloaded.
                pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_HANDLED)
            } catch (exception: Exception) {
                pendingResult.setResultCode(Telephony.Sms.Intents.RESULT_SMS_GENERIC_ERROR)
                Log.e("MmsDeliverReceiver", "MMS intake failed (${exception.javaClass.simpleName})")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val receiveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
