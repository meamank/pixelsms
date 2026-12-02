package com.meamank.pixelsms.data.sms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

internal interface SmsTransport {
    val supportsDeliveryReports: Boolean get() = false
    fun submit(address: String, parts: List<String>, subscriptionId: Int,
        sentIntents: List<PendingIntent>, deliveryIntents: List<PendingIntent>) = submit(address, parts, subscriptionId, sentIntents)
    fun divideMessage(body: String, subscriptionId: Int): List<String>
    fun submit(
        address: String,
        parts: List<String>,
        subscriptionId: Int,
        sentIntents: List<PendingIntent>
    )
}

internal class AndroidSmsTransport(context: Context) : SmsTransport {
    private val applicationContext = context.applicationContext
    override val supportsDeliveryReports = true

    override fun divideMessage(body: String, subscriptionId: Int): List<String> =
        manager(subscriptionId).divideMessage(body)

    override fun submit(
        address: String,
        parts: List<String>,
        subscriptionId: Int,
        sentIntents: List<PendingIntent>
    ) = submit(address, parts, subscriptionId, sentIntents, emptyList())

    override fun submit(address: String, parts: List<String>, subscriptionId: Int,
        sentIntents: List<PendingIntent>, deliveryIntents: List<PendingIntent>) {
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("SMS send permission is unavailable")
        }
        val manager = manager(subscriptionId)
        if (parts.size == 1) {
            manager.sendTextMessage(address, null, parts.single(), sentIntents.single(), deliveryIntents.singleOrNull())
        } else {
            manager.sendMultipartTextMessage(
                address, null, ArrayList(parts), ArrayList(sentIntents), ArrayList(deliveryIntents).takeIf { it.isNotEmpty() }
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun manager(subscriptionId: Int): SmsManager =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applicationContext.getSystemService(SmsManager::class.java)
                .createForSubscriptionId(subscriptionId)
        } else {
            SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
        }
}
