package com.meamank.pixelsms.data.mms

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.telephony.TelephonyManager
import com.meamank.pixelsms.mmslib.pdu.*
import java.io.IOException
import java.nio.charset.Charset

internal interface MmsInboxStore {
    fun ensureNotification(notice: MmsNotice): Uri
    fun isRetrieved(uri: Uri): Boolean
    fun saveRetrieved(uri: Uri, notice: MmsNotice, message: RetrieveConf)
    fun markDownloadFailed(uri: Uri)
    fun saveReport(pdu: GenericPdu, subscriptionId: Int)
}

/** A row remains M-Notification.ind until every attachment and address has been written.
 * Reprocessing an interrupted write replaces its partial parts in the same row.
 */
internal class IncomingMmsStore(
    private val resolver: ContentResolver,
    private val threadId: (Set<String>) -> Long,
    private val ownNumber: (Int) -> String? = { null },
    private val onThreadTouched: (Long) -> Unit = {},
) : MmsInboxStore {
    constructor(context: Context) : this(
        context.contentResolver,
        { Telephony.Threads.getOrCreateThreadId(context, it) },
        { subscriptionId -> ownNumber(context, subscriptionId) },
        { thread ->
            try {
                com.meamank.pixelsms.data.messages.ArchiveStore.get(context).unarchive(thread)
            } catch (_: Exception) {
                // Archive bookkeeping must never fail an incoming message.
            }
        },
    )

    override fun ensureNotification(notice: MmsNotice): Uri {
        query(Telephony.Mms.CONTENT_URI, arrayOf("_id"), "ct_l = ? AND sub_id = ?",
            arrayOf(notice.location, notice.subscriptionId.toString()), "_id ASC").use { cursor ->
            if (cursor.moveToFirst()) {
                val uri = ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, cursor.getLong(0))
                if (!isRetrieved(uri) && readAddresses(uri).isEmpty()) {
                    replaceAddresses(uri, listOfNotNull(notice.sender?.let { PduHeaders.FROM to it }))
                }
                return uri
            }
        }
        val senderThread = notice.sender?.let { threadId(setOf(it)) }
        val values = ContentValues().apply {
            put("m_type", PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
            put("ct_l", notice.location); put("tr_id", MmsCodec.wireString(notice.transactionId))
            put("v", notice.version); put("exp", notice.expiresAtSeconds)
            put("m_size", notice.messageSize); put("sub_id", notice.subscriptionId)
            put("date", notice.receivedAt / 1000); put("read", 0); put("seen", 0)
            put("st", PduHeaders.STATUS_DEFERRED)
            putSubject(this, notice.subject)
            senderThread?.let { put("thread_id", it) }
        }
        val uri = resolver.insert(Telephony.Mms.Inbox.CONTENT_URI, values)
            ?: throw IOException("Unable to store MMS notification")
        replaceAddresses(uri, listOfNotNull(notice.sender?.let { PduHeaders.FROM to it }))
        senderThread?.let(onThreadTouched)
        return uri
    }

    override fun isRetrieved(uri: Uri): Boolean =
        query(uri, arrayOf("m_type"), null, null).use {
            if (!it.moveToFirst()) throw IOException("MMS was removed")
            it.getInt(0) == PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF
        }

    override fun saveRetrieved(uri: Uri, notice: MmsNotice, message: RetrieveConf) {
        if (isRetrieved(uri)) return
        val body = message.body ?: throw IOException("Missing MMS body")
        require(body.partsNum in 0..128)
        val sender = MmsCodec.address(message.from) ?: notice.sender
        val addresses = buildList {
            sender?.let { add(PduHeaders.FROM to it) }
            message.to.orEmpty().forEach { value -> MmsCodec.address(value)?.let { add(PduHeaders.TO to it) } }
            message.cc.orEmpty().forEach { value -> MmsCodec.address(value)?.let { add(PduHeaders.CC to it) } }
        }.distinct()
        val self = ownNumber(notice.subscriptionId)
        val recipients = addresses.map { it.second }.filterNot { sameNumber(it, self) }.toSet()
            .ifEmpty { setOfNotNull(sender) }
        if (recipients.isEmpty()) throw IOException("Missing MMS participants")
        val id = ContentUris.parseId(uri)
        val thread = threadId(recipients)
        val partUri = Uri.parse("content://mms/$id/part")
        resolver.delete(partUri, null, null)
        for (index in 0 until body.partsNum) {
            val part = body.getPart(index)
            val type = MmsCodec.wireString(part.contentType)?.lowercase()
                ?: throw IOException("Missing MMS part type")
            val bytes = part.data ?: byteArrayOf()
            if (bytes.size > MmsCodec.MAX_DOWNLOAD_BYTES) throw IOException("Oversized MMS part")
            val text = type in setOf("text/plain", "text/html", "application/smil")
            val values = ContentValues().apply {
                put("ct", if (type == "image/jpg") "image/jpeg" else type)
                put("chset", part.charset); put("seq", if (type == "application/smil") -1 else index)
                put("cid", MmsCodec.wireString(part.contentId))
                put("cl", MmsCodec.wireString(part.contentLocation))
                put("fn", MmsCodec.wireString(part.filename)); put("name", MmsCodec.wireString(part.name))
                put("cd", MmsCodec.wireString(part.contentDisposition))
                if (text) put("text", decodeText(bytes, part.charset))
            }
            val savedPart = resolver.insert(partUri, values) ?: throw IOException("Unable to store MMS part")
            if (!text) {
                (resolver.openOutputStream(savedPart, "w") ?: throw IOException("Cannot write MMS part"))
                    .use { it.write(bytes) }
            }
        }
        replaceAddresses(uri, addresses)
        val values = ContentValues().apply {
            put("m_type", PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
            put("ct_t", MmsCodec.wireString(message.contentType))
            put("m_id", MmsCodec.wireString(message.messageId))
            put("date_sent", message.date.coerceAtLeast(0)); put("thread_id", thread)
            put("retr_st", PduHeaders.RETRIEVE_STATUS_OK); put("st", PduHeaders.STATUS_RETRIEVED)
            put("d_rpt", message.deliveryReport); put("rr", message.readReport)
            put("text_only", if ((0 until body.partsNum).all {
                MmsCodec.wireString(body.getPart(it).contentType) in setOf("text/plain", "application/smil")
            }) 1 else 0)
            putSubject(this, message.subject ?: notice.subject)
        }
        if (resolver.update(uri, values, "m_type = ?", arrayOf(PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND.toString())) != 1) {
            throw IOException("Unable to commit downloaded MMS")
        }
        onThreadTouched(thread)
    }

    override fun markDownloadFailed(uri: Uri) {
        resolver.update(uri, ContentValues().apply { put("st", PduHeaders.STATUS_UNRECOGNIZED) },
            "m_type = ?", arrayOf(PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND.toString()))
    }

    override fun saveReport(pdu: GenericPdu, subscriptionId: Int) {
        val messageId: ByteArray
        val date: Long
        val status: Int
        val addresses: List<Pair<Int, String>>
        when (pdu) {
            is DeliveryInd -> {
                messageId = pdu.messageId; date = pdu.date; status = pdu.status
                addresses = pdu.to.orEmpty().mapNotNull { MmsCodec.address(it)?.let { address -> PduHeaders.TO to address } }
            }
            is ReadOrigInd -> {
                messageId = pdu.messageId; date = pdu.date; status = pdu.readStatus
                addresses = listOfNotNull(MmsCodec.address(pdu.from)?.let { PduHeaders.FROM to it }) +
                    pdu.to.orEmpty().mapNotNull { MmsCodec.address(it)?.let { address -> PduHeaders.TO to address } }
            }
            else -> throw IOException("Unsupported MMS report")
        }
        val wireId = MmsCodec.wireString(messageId) ?: throw IOException("Missing report message ID")
        var associatedThread: Long? = null
        query(Telephony.Mms.CONTENT_URI, arrayOf("thread_id"), "m_id = ? AND sub_id = ? AND m_type = ?",
            arrayOf(wireId, subscriptionId.toString(), PduHeaders.MESSAGE_TYPE_SEND_REQ.toString())).use {
            if (it.moveToFirst()) associatedThread = it.getLong(0)
        }
        val statusColumn = if (pdu is DeliveryInd) "st" else "read_status"
        query(Telephony.Mms.CONTENT_URI, arrayOf("_id"),
            "m_id = ? AND m_type = ? AND sub_id = ? AND date = ? AND $statusColumn = ?",
            arrayOf(wireId, pdu.messageType.toString(), subscriptionId.toString(), date.toString(), status.toString())).use {
            while (it.moveToNext()) {
                val candidate = ContentUris.withAppendedId(Telephony.Mms.CONTENT_URI, it.getLong(0))
                if (readAddresses(candidate).toSet() == addresses.toSet()) return
            }
        }
        val uri = resolver.insert(Telephony.Mms.Inbox.CONTENT_URI, ContentValues().apply {
            put("m_id", wireId); put("m_type", pdu.messageType); put("date", date)
            put("sub_id", subscriptionId); put(statusColumn, status)
            put("read", 1); put("seen", 1)
            associatedThread?.let { put("thread_id", it) }
        }) ?: throw IOException("Unable to store MMS report")
        replaceAddresses(uri, addresses)
    }

    private fun replaceAddresses(uri: Uri, addresses: List<Pair<Int, String>>) {
        val addressUri = Uri.parse("content://mms/${ContentUris.parseId(uri)}/addr")
        resolver.delete(addressUri, null, null)
        for ((type, address) in addresses) {
            if (resolver.insert(addressUri, ContentValues().apply {
                put("address", address); put("type", type); put("charset", CharacterSets.UTF_8)
            }) == null) throw IOException("Unable to store MMS address")
        }
    }

    private fun readAddresses(uri: Uri): List<Pair<Int, String>> =
        query(Uri.parse("content://mms/${ContentUris.parseId(uri)}/addr"), arrayOf("type", "address"), null, null).use {
            buildList { while (it.moveToNext()) add(it.getInt(0) to it.getString(1)) }
        }

    private fun query(uri: Uri, projection: Array<String>, selection: String?, args: Array<String>?, order: String? = null) =
        resolver.query(uri, projection, selection, args, order) ?: throw IOException("MMS query failed")

    private fun putSubject(values: ContentValues, subject: EncodedStringValue?) {
        values.put("sub", MmsCodec.wireString(subject?.textString))
        if (subject != null) values.put("sub_cs", subject.characterSet)
    }

    private fun decodeText(bytes: ByteArray, charset: Int): String =
        bytes.toString(runCatching { Charset.forName(CharacterSets.getMimeName(charset)) }.getOrDefault(Charsets.UTF_8))

    private fun sameNumber(left: String, right: String?): Boolean = right != null &&
        android.telephony.PhoneNumberUtils.compare(left, right)

    companion object {
        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        private fun ownNumber(context: Context, subscriptionId: Int): String? = try {
            // READ_SMS, held by the default app, is an accepted permission for this legacy API.
            context.getSystemService(TelephonyManager::class.java)
                .createForSubscriptionId(subscriptionId).line1Number?.takeIf { it.isNotBlank() }
        } catch (_: SecurityException) { null }
    }
}
