package com.meamank.pixelsms.data.sms

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsMessage
import kotlinx.coroutines.*

/** Private delivery-report capability. Payload is supplied by telephony, never an exported broadcast. */
class SmsDeliveredReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION || intent.data?.scheme != "pixelsms-delivery" || intent.data?.authority != "report") return
        val path = intent.data?.pathSegments ?: return
        if (path.size != 2) return
        val index = path[1].toIntOrNull() ?: return
        val pdu = intent.getByteArrayExtra("pdu")?.takeIf { it.size in 1..4096 } ?: return
        val status = decodeStatus(pdu, intent.getStringExtra("format")) ?: return
        val pending = goAsync()
        scope.launch {
            try { SmsSender(context.applicationContext).handleDeliveryResult(path[0], index, status) }
            catch (exception: CancellationException) { throw exception }
            catch (_: Exception) { /* Saved outcomes reconcile when access is restored. */ }
            finally { pending.finish() }
        }
    }
    companion object {
        internal fun decodeStatus(pdu: ByteArray, format: String?): Int? = try {
            if (pdu.size !in 1..4096 || (format != null && format !in setOf("3gpp", "3gpp2"))) null
            else {
                @Suppress("DEPRECATION")
                val report = if (format != null) SmsMessage.createFromPdu(pdu, format) else SmsMessage.createFromPdu(pdu)
                val raw = report?.status
                if (report?.isStatusReportMessage != true || raw == null || raw < 0) null
                else if (format == "3gpp2" && raw != 0) {
                    if ((raw ushr 8) and 3 == 3) 64 else 32
                } else raw
            }
        } catch (_: RuntimeException) { null }
        private const val ACTION = "com.meamank.pixelsms.action.SMS_DELIVERED"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private fun intent(context: Context, token: String, part: Int) = Intent(context, SmsDeliveredReceiver::class.java)
            .setAction(ACTION).setData(Uri.parse("pixelsms-delivery://report/$token/$part"))
        internal fun pendingIntent(context: Context, token: String, part: Int): PendingIntent = PendingIntent.getBroadcast(
            context, 0, intent(context, token, part), PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        internal fun cancel(context: Context, token: String, count: Int) {
            for (part in 0 until count) PendingIntent.getBroadcast(context, 0, intent(context, token, part),
                PendingIntent.FLAG_NO_CREATE or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)?.cancel()
        }
    }
}
