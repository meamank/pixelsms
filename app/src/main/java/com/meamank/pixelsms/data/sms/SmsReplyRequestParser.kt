package com.meamank.pixelsms.data.sms

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import java.util.Locale

internal object SmsReplyRequestParser {
    @Suppress("DEPRECATION")
    fun parse(intent: Intent): SmsReplyRequest? = try {
        parseRequest(intent)
    } catch (_: RuntimeException) {
        null
    }

    @Suppress("DEPRECATION")
    private fun parseRequest(intent: Intent): SmsReplyRequest? {
        if (intent.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) return null
        val uri = intent.data ?: return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("sms", "smsto", "mms", "mmsto")) {
            return null
        }
        if (uri.fragment != null || intent.clipData != null || intent.hasExtra(Intent.EXTRA_STREAM)) {
            return null
        }
        if (intent.type != null && intent.type != "text/plain") return null

        val recipient = Uri.decode(uri.encodedSchemeSpecificPart?.substringBefore('?') ?: return null)
            .filterNot { it in " ()-." }
        val digits = recipient.removePrefix("+")
        if (recipient.length > 64 || digits.isEmpty() || digits.any { it !in '0'..'9' }) return null

        val extras = intent.extras ?: return null
        val body = (extras.get(Intent.EXTRA_TEXT) as? CharSequence)?.toString() ?: return null
        if (body.isBlank() || body.length > 16_000 || '\u0000' in body) return null
        if (extras.containsKey(Intent.EXTRA_SUBJECT)) {
            val subject = extras.get(Intent.EXTRA_SUBJECT) as? CharSequence ?: return null
            if (subject.isNotBlank()) return null // MMS subjects must not silently become SMS.
        }
        val showUi = if (extras.containsKey("showUI")) {
            extras.get("showUI") as? Boolean ?: return null
        } else {
            false
        }

        val keys = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            listOf(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, "subscription")
        } else {
            listOf("subscription")
        }
        var subscriptionId: Int? = null
        for (key in keys) {
            if (!extras.containsKey(key)) continue
            val value = when (val extra = extras.get(key)) {
                is Int -> extra.toLong()
                is Long -> extra
                else -> return null
            }
            if (value == SubscriptionManager.INVALID_SUBSCRIPTION_ID.toLong() ||
                value == Int.MAX_VALUE.toLong()
            ) continue
            if (value !in 0 until Int.MAX_VALUE.toLong()) return null
            if (subscriptionId != null && subscriptionId.toLong() != value) return null
            subscriptionId = value.toInt()
        }
        return SmsReplyRequest(recipient, body, subscriptionId, showUi)
    }
}
