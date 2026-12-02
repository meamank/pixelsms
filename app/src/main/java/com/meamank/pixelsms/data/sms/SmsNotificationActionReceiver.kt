package com.meamank.pixelsms.data.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Private immutable notification actions: mark the tapped incoming message
 * read, or delete it. Only the row carried by the notification URI is
 * touched; a role loss leaves every message as it was.
 */
class SmsNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action != SmsNotificationActions.MARK_READ && action != SmsNotificationActions.DELETE) return
        val uri = intent.data ?: return
        val pending = goAsync()
        scope.launch {
            try {
                val checker = SmsAccessChecker(context.applicationContext)
                val canWrite = { checker.checkAccess().canReadMessages }
                val handled =
                    if (action == SmsNotificationActions.MARK_READ) {
                        SmsNotificationActions.markRead(context.contentResolver, uri, canWrite)
                    } else {
                        SmsNotificationActions.delete(context.contentResolver, uri, canWrite)
                    }
                if (handled) IncomingSmsNotifier(context).dismissMessage(uri)
            } catch (_: Exception) {
                // Provider/role failure: leave the row and notification alone.
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
