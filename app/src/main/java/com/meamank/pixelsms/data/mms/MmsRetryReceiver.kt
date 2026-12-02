package com.meamank.pixelsms.data.mms

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** A user-tapped notification action retries only an already-stored failed envelope. */
class MmsRetryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RETRY) return
        val uri = intent.data ?: return
        if (uri.scheme != "pixelsms-mms" || uri.authority != "retry" || uri.pathSegments.size != 1) return
        val id = uri.pathSegments.single()
        if (!id.matches(Regex("[0-9a-f]{64}"))) return
        val pending = goAsync()
        val applicationContext = context.applicationContext
        scope.launch {
            try {
                if (MmsAccess.canReceive(applicationContext) &&
                    MmsPushStore(applicationContext).read(id) != null &&
                    MmsReceiveStateStore(applicationContext).read(id).phase == MmsPhase.FAILED
                ) MmsWork.retryFailed(applicationContext, id)
            } catch (exception: Exception) {
                Log.e("MmsRetryReceiver", "MMS retry failed (${exception.javaClass.simpleName})")
            } finally { pending.finish() }
        }
    }

    internal companion object {
        private const val ACTION_RETRY = "com.meamank.pixelsms.MMS_RETRY"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        fun pendingIntent(context: Context, id: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, MmsRetryReceiver::class.java).apply {
                action = ACTION_RETRY
                data = Uri.Builder().scheme("pixelsms-mms").authority("retry").appendPath(id).build()
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
