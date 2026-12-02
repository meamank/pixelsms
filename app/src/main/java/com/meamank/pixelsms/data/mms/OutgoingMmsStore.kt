package com.meamank.pixelsms.data.mms

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.provider.Telephony
import com.meamank.pixelsms.mmslib.pdu.CharacterSets
import com.meamank.pixelsms.mmslib.pdu.PduHeaders
import java.io.IOException

/** Provider writes for an outgoing MMS, mirroring what the platform expects. */
internal interface OutgoingMmsStore {
    fun insert(
        recipients: List<String>,
        body: String,
        attachments: List<OutgoingMmsPart>,
        subscriptionId: Int,
        threadId: Long,
        messageSize: Int,
        sentAtMillis: Long,
    ): Uri

    fun markSent(messageId: Long, sentAtMillis: Long)
    fun markFailed(messageId: Long, errorCode: Int)
}

internal class TelephonyOutgoingMmsStore(
    private val resolver: ContentResolver,
) : OutgoingMmsStore {
    override fun insert(
        recipients: List<String>,
        body: String,
        attachments: List<OutgoingMmsPart>,
        subscriptionId: Int,
        threadId: Long,
        messageSize: Int,
        sentAtMillis: Long,
    ): Uri {
        val values = ContentValues().apply {
            put("m_type", PduHeaders.MESSAGE_TYPE_SEND_REQ)
            put("ct_t", MMS_CONTENT_TYPE)
            put("thread_id", threadId)
            put("date", sentAtMillis / 1000L)
            put("read", 1)
            put("seen", 1)
            put("sub_id", subscriptionId)
            put("m_size", messageSize)
            put("v", PduHeaders.CURRENT_MMS_VERSION)
            put("d_rpt", 0)
            put("rr", 0)
            put("text_only", if (attachments.isEmpty()) 1 else 0)
        }
        val uri = resolver.insert(Telephony.Mms.Outbox.CONTENT_URI, values)
            ?: throw IOException("The MMS provider did not create an outbox message")
        val id = ContentUris.parseId(uri)
        try {
            writeAddresses(id, recipients)
            writeParts(id, body, attachments)
        } catch (exception: Exception) {
            // A half-written bubble must not remain on screen.
            runCatching { resolver.delete(uri, null, null) }
            throw exception
        }
        return uri
    }

    override fun markSent(messageId: Long, sentAtMillis: Long) {
        resolver.update(
            ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, messageId),
            ContentValues().apply {
                put("msg_box", 2)
                put("date_sent", sentAtMillis / 1000L)
                put("st", 0)
                put("resp_st", 0)
            },
            "msg_box = 4",
            null,
        )
    }

    override fun markFailed(messageId: Long, errorCode: Int) {
        resolver.update(
            ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, messageId),
            ContentValues().apply {
                put("msg_box", 5)
                put("resp_st", errorCode.coerceAtLeast(1))
            },
            "msg_box = 4",
            null,
        )
    }

    private fun writeAddresses(messageId: Long, recipients: List<String>) {
        val uri = Uri.parse("content://mms/$messageId/addr")
        for (recipient in recipients) {
            val values = ContentValues().apply {
                put("address", recipient)
                put("type", PduHeaders.TO)
                put("charset", CharacterSets.UTF_8)
            }
            if (resolver.insert(uri, values) == null) throw IOException("Unable to store MMS recipient")
        }
    }

    private fun writeParts(messageId: Long, body: String, attachments: List<OutgoingMmsPart>) {
        val partsUri = Uri.parse("content://mms/$messageId/part")
        var sequence = 0
        if (body.isNotBlank()) {
            val values = ContentValues().apply {
                put("ct", "text/plain")
                put("chset", CharacterSets.UTF_8)
                put("cid", "<text0>")
                put("cl", "text0.txt")
                put("seq", sequence++)
                put("text", body)
            }
            if (resolver.insert(partsUri, values) == null) throw IOException("Unable to store MMS text")
        }
        attachments.forEachIndexed { index, attachment ->
            val location = "attachment$index." + extensionFor(attachment.mimeType)
            val values = ContentValues().apply {
                put("ct", attachment.mimeType)
                put("cid", "<attachment$index>")
                put("cl", location)
                put("cd", "attachment")
                put("name", attachment.name)
                put("fn", attachment.name)
                put("seq", sequence++)
            }
            val part = resolver.insert(partsUri, values)
                ?: throw IOException("Unable to store an MMS attachment")
            resolver.openOutputStream(part, "w")?.use { it.write(attachment.bytes) }
                ?: throw IOException("Unable to write an MMS attachment")
        }
    }

    private fun extensionFor(mimeType: String): String = when (mimeType.lowercase()) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "video/mp4" -> "mp4"
        "video/3gpp" -> "3gp"
        "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/aac" -> "m4a"
        "audio/amr" -> "amr"
        "application/pdf" -> "pdf"
        "text/plain" -> "txt"
        else -> "bin"
    }

    private companion object {
        const val MMS_CONTENT_TYPE = "application/vnd.wap.multipart.related"
    }
}
