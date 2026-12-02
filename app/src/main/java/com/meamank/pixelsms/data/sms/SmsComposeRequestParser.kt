package com.meamank.pixelsms.data.sms

import android.content.Intent
import android.net.Uri
import java.util.Locale

object SmsComposeRequestParser {
    private const val MAX_RECIPIENT_LENGTH = 512
    private const val MAX_BODY_LENGTH = 16_000

    /** Only reads supported text values. Never forwards caller-supplied intents or URI grants. */
    @Suppress("DEPRECATION")
    fun parse(intent: Intent): SmsComposeRequest? {
        return try {
            if (intent.action != Intent.ACTION_SENDTO) return null
            val uri = intent.data ?: return null
            if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("sms", "smsto", "mms", "mmsto")) return null
            if (uri.fragment != null) return null
            if (intent.clipData != null || intent.hasExtra(Intent.EXTRA_STREAM)) return null
            // Text drafts cannot silently discard an MMS subject.
            if (intent.hasExtra(Intent.EXTRA_SUBJECT)) return null
            if (intent.type != null && intent.type != "text/plain") return null

            // SMS URIs are commonly opaque, so queryParameters cannot be read on them directly.
            val encodedParts = uri.encodedSchemeSpecificPart ?: return null
            val recipient = Uri.decode(encodedParts.substringBefore('?')).trim()
            if (!isSupportedRecipient(recipient)) return null

            val body = if (intent.hasExtra("sms_body")) {
                intent.extras?.get("sms_body") as? String ?: return null
            } else {
                val query = encodedParts.substringAfter('?', "")
                Uri.parse("https://local.invalid/?$query").getQueryParameter("body").orEmpty()
            }
            if (body.length > MAX_BODY_LENGTH || '\u0000' in body) return null

            SmsComposeRequest(recipient = recipient, body = body)
        } catch (_: RuntimeException) {
            // Malformed URIs or unparcelable extras must not crash an exported activity.
            null
        }
    }

    private fun isSupportedRecipient(recipient: String): Boolean {
        if (recipient.length > MAX_RECIPIENT_LENGTH) return false
        if (recipient.isEmpty()) return true
        if (recipient.any { it.isISOControl() }) return false

        return recipient.split(',', ';').all { address ->
            val number = address.filterNot { it in " ()-." }
            val digits = number.removePrefix("+")
            digits.isNotEmpty() && digits.all { it in '0'..'9' || it == '*' || it == '#' }
        }
    }
}
