package com.meamank.pixelsms.data.sms

import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.telephony.SubscriptionManager
import android.util.Log
import android.widget.Toast
import androidx.core.content.IntentSanitizer
import com.meamank.pixelsms.R
import com.meamank.pixelsms.ui.compose.ComposeSmsActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Started by the phone app after the user chooses a quick reply to a call. */
class RespondViaMessageService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeRequests = 0
    private var latestStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val request = intent?.let(SmsReplyRequestParser::parse)
        if (request == null) {
            if (activeRequests == 0) stopSelfResult(latestStartId)
            return START_NOT_STICKY
        }

        activeRequests++
        serviceScope.launch {
            try {
                val sender = SmsSender(applicationContext)
                val outcome = withContext(Dispatchers.IO) {
                    SmsReplyProcessor(
                        defaultSubscriptionId = { SubscriptionManager.getDefaultSmsSubscriptionId() },
                        sendMessage = sender::sendMessage
                    ).process(request)
                }
                when (outcome) {
                    is SmsReplyOutcome.OpenDraft -> openDraft(outcome.request)
                    is SmsReplyOutcome.Submitted -> Toast.makeText(
                        applicationContext, R.string.sms_reply_submitted, Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Quick reply failed (${exception.javaClass.simpleName})")
                Toast.makeText(applicationContext, R.string.sms_reply_failed, Toast.LENGTH_LONG).show()
            } finally {
                // Main-dispatcher accounting keeps one finished request from stopping another.
                activeRequests--
                if (activeRequests == 0) stopSelfResult(latestStartId)
            }
        }
        // Redelivering a request could send the same paid SMS twice.
        return START_NOT_STICKY
    }

    private fun openDraft(request: SmsComposeRequest) {
        val draftIntent = Intent(this, ComposeSmsActivity::class.java).apply {
            action = Intent.ACTION_SENDTO
            data = Uri.fromParts("smsto", request.recipient, null)
            putExtra("sms_body", request.body)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val sanitizer = IntentSanitizer.Builder()
            .allowComponent(ComponentName(this, ComposeSmsActivity::class.java))
            .allowAction(Intent.ACTION_SENDTO)
            .allowData { it.scheme == "smsto" }
            .allowExtra("sms_body", String::class.java)
            .allowFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .build()
        startActivity(sanitizer.sanitizeByThrowing(draftIntent))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "RespondViaMessage"
    }
}
