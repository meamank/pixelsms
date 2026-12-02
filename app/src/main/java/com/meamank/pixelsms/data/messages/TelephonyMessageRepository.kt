package com.meamank.pixelsms.data.messages

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.Telephony
import androidx.core.text.HtmlCompat
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import com.meamank.pixelsms.mmslib.pdu.CharacterSets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.charset.Charset

/** Reads Android's combined thread index; message bodies/parts stay in the Telephony providers. */
class TelephonyMessageRepository internal constructor(
    private val resolver: ContentResolver,
    private val simNames: () -> Map<Int, String> = { emptyMap() },
    private val checkAccess: () -> Boolean
) : MessageRepository {
    constructor(context: Context) : this(context.applicationContext.contentResolver,
        simNames = { com.meamank.pixelsms.data.sms.SimNames.read(context.applicationContext) },
        checkAccess = { SmsAccessChecker(context.applicationContext).checkAccess().canReadMessages })


    override val changes: Flow<Unit> = callbackFlow {
        requireAccess()
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        val registered = mutableListOf<Uri>()
        try {
            for (uri in listOf(Telephony.Sms.CONTENT_URI, Telephony.Mms.CONTENT_URI, COMBINED)) {
                resolver.registerContentObserver(uri, true, observer)
                registered += uri
            }
            trySend(Unit)
            awaitClose { resolver.unregisterContentObserver(observer) }
        } catch (exception: Exception) {
            if (registered.isNotEmpty()) resolver.unregisterContentObserver(observer)
            throw exception
        }
    }.conflate().flowOn(Dispatchers.IO)

    override suspend fun threads(before: ThreadKey?, pageSize: Int): MessagePage<StoredThread, ThreadKey> =
        withContext(Dispatchers.IO) {
            require(pageSize in 1..100)
            val rows = mutableListOf<ThreadRow>()
            val selection = "message_count > 0" + if (before != null) " AND (date < ? OR (date = ? AND _id < ?))" else ""
            val args = before?.let { arrayOf(it.timestampMillis.toString(), it.timestampMillis.toString(), it.id.toString()) }
            query(THREADS, THREAD_PROJECTION, selection, args, "date DESC, _id DESC").use { cursor ->
                while (cursor.moveToNext()) {
                    ensureActive()
                    val row = threadRow(cursor)
                    // AOSP's simple-thread query ignores the requested tie-break sort. Scan a
                    // whole boundary-date group, retaining only the best pageSize + 1 rows.
                    if (rows.size > pageSize && row.date < rows.last().date) break
                    rows += row
                    rows.sortWith(compareByDescending<ThreadRow> { it.date }.thenByDescending { it.id })
                    if (rows.size > pageSize + 1) rows.removeAt(rows.lastIndex)
                }
            }
            val visible = rows.take(pageSize)
            val mapped = mapThreads(visible)
            MessagePage(mapped, if (rows.size > pageSize) visible.last().let { ThreadKey(it.date, it.id) } else null)
        }

    override suspend fun thread(id: Long): StoredThread? = withContext(Dispatchers.IO) {
        require(id > 0)
        val rows = query(THREADS, THREAD_PROJECTION, "_id = ? AND message_count > 0", arrayOf(id.toString())).use {
            if (it.moveToFirst()) listOf(threadRow(it)) else emptyList()
        }
        mapThreads(rows).firstOrNull()
    }

    override suspend fun messages(threadId: Long, before: MessageKey?, pageSize: Int): MessagePage<StoredMessage, MessageKey> =
        withContext(Dispatchers.IO) {
            require(threadId > 0 && pageSize in 1..200)
            val merged = (readSms(threadId, before, pageSize + 1) + readMms(threadId, before, pageSize + 1))
                .sortedWith(MESSAGE_ORDER)
            val visible = merged.take(pageSize)
            MessagePage(visible, if (merged.size > pageSize) visible.last().key else null)
        }

    override suspend fun markRead(threadId: Long, messages: List<StoredMessage>) = withContext(Dispatchers.IO) {
        requireAccess()
        // Only mark loaded incoming messages, and never touch a message from another thread.
        for (transport in MessageTransport.entries) {
            val ids = messages.filter { it.threadId == threadId && it.transport == transport && !it.isOutgoing && !it.isRead }
                .map { it.id }.distinct()
            for (chunk in ids.chunked(200)) {
                requireAccess()
                ensureActive()
                val uri = if (transport == MessageTransport.SMS) Telephony.Sms.CONTENT_URI else Telephony.Mms.CONTENT_URI
                val inbox = if (transport == MessageTransport.SMS) "type = 1" else "msg_box = 1 AND m_type IN (130,132)"
                resolver.update(uri, ContentValues().apply { put("read", 1); put("seen", 1) },
                    "thread_id = ? AND read = 0 AND $inbox AND _id IN (${chunk.joinToString(",") { "?" }})",
                    (listOf(threadId.toString()) + chunk.map(Long::toString)).toTypedArray())
            }
        }
    }

    override suspend fun markAllRead() = withContext(Dispatchers.IO) {
        requireAccess()
        for ((uri, inbox) in listOf(
            Telephony.Sms.CONTENT_URI to "type = 1",
            Telephony.Mms.CONTENT_URI to "msg_box = 1 AND m_type IN (130,132)",
        )) {
            requireAccess()
            resolver.update(
                uri,
                ContentValues().apply {
                    put("read", 1)
                    put("seen", 1)
                },
                "read = 0 AND $inbox",
                null,
            )
        }
        Unit
    }

    override fun searchMessages(query: String, limit: Int): Flow<List<StoredThread>> = flow {
        val term = query.trim()
        require(term.isNotEmpty() && limit in 1..100)
        // Parameterized literal substring matching. SQL wildcard characters are ordinary text.
        val like = "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        data class Match(val date: Long, val preview: String?)
        val matches = linkedMapOf<Long, Match>()
        fun add(id: Long, date: Long, body: String?) {
            if (id <= 0 || (matches[id]?.date ?: Long.MIN_VALUE) >= date) return
            matches[id] = Match(date, body)
            if (matches.size > limit) matches.remove(matches.minBy { it.value.date }.key)
        }
        fun result(): List<StoredThread> {
            if (matches.isEmpty()) return emptyList()
            val args = matches.keys.map(Long::toString).toTypedArray()
            val rows = query(THREADS, THREAD_PROJECTION,
                "message_count > 0 AND _id IN (${args.joinToString(",") { "?" }})", args).use {
                buildList { while (it.moveToNext()) add(threadRow(it)) }
            }
            return mapThreads(rows).map { it.copy(snippet = matches[it.id]?.preview ?: it.snippet) }
                .sortedWith(compareByDescending<StoredThread> { it.timestampMillis }.thenByDescending { it.id })
        }
        query(Telephony.Sms.CONTENT_URI, arrayOf("thread_id", "date", "body"),
            "type IN (1,2,4,5,6) AND (body LIKE ? ESCAPE '\\' OR address LIKE ? ESCAPE '\\')",
            arrayOf(like, like), "date DESC, _id DESC").use {
            while (it.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                add(it.getLong(0), it.getLong(1), it.stringOrNull(2))
                if (matches.size >= limit) break // SMS rows already descend by time.
            }
        }
        emit(result())
        // Global part queries search MMS text without opening images or loading each history.
        val pending = linkedMapOf<Long, String?>()
        fun mmsBatch() {
            if (pending.isEmpty()) return
            val args = pending.keys.map(Long::toString).toTypedArray()
            query(Telephony.Mms.CONTENT_URI, arrayOf("_id", "thread_id", "date"),
                "msg_box IN (1,2,4,5) AND m_type IN (128,130,132) AND _id IN (${args.joinToString(",") { "?" }})", args).use {
                while (it.moveToNext()) add(it.getLong(1), it.getLong(2) * 1000L, pending[it.getLong(0)])
            }
            pending.clear()
        }
        query(Uri.parse("content://mms/part"), arrayOf("mid", "text", "ct"),
            "ct IN ('text/plain','text/html') AND text LIKE ? ESCAPE '\\'", arrayOf(like)).use {
            while (it.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                pending[it.getLong(0)] = it.stringOrNull(1)?.let { text ->
                    if (it.getString(2) == "text/html") HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_LEGACY).toString() else text
                }
                if (pending.size >= 100) mmsBatch()
            }
        }
        mmsBatch()
        query(Telephony.Mms.CONTENT_URI, arrayOf("thread_id", "date", "sub", "sub_cs"),
            "msg_box IN (1,2,4,5) AND m_type IN (128,130,132) AND sub LIKE ? ESCAPE '\\'", arrayOf(like)).use {
            while (it.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                add(it.getLong(0), it.getLong(1) * 1000L, decodeHeader(it.stringOrNull(2), it.getInt(3)))
            }
        }
        emit(result())
        // Resolve recipient IDs in batches, rather than searching every thread's message history.
        val rows = mutableListOf<ThreadRow>()
        fun addressBatch() {
            if (rows.isEmpty()) return
            val addresses = mutableMapOf<Long, String>()
            for (chunk in rows.flatMap { it.recipients }.distinct().chunked(200)) {
                query(CANONICAL, arrayOf("_id", "address"),
                    "_id IN (${chunk.joinToString(",") { "?" }})", chunk.map(Long::toString).toTypedArray()).use {
                    while (it.moveToNext()) it.stringOrNull(1)?.let { address -> addresses[it.getLong(0)] = address }
                }
            }
            rows.filter { row -> row.recipients.any { addresses[it]?.contains(term, true) == true } }.forEach {
                add(it.id, it.date, decodeHeader(it.snippet, it.charset))
            }
            rows.clear()
        }
        query(THREADS, THREAD_PROJECTION, "message_count > 0", null).use {
            while (it.moveToNext()) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                rows += threadRow(it)
                if (rows.size >= 100) addressBatch()
            }
        }
        addressBatch()
        emit(result())
    }.flowOn(Dispatchers.IO)

    override suspend fun deleteThread(threadId: Long) = withContext(Dispatchers.IO) {
        require(threadId > 0); requireAccess()
        resolver.delete(android.content.ContentUris.withAppendedId(Telephony.Threads.CONTENT_URI, threadId), null, null)
        Unit
    }

    override suspend fun deleteMessage(message: StoredMessage) = withContext(Dispatchers.IO) {
        require(message.id > 0 && message.threadId > 0); requireAccess()
        val base = if (message.transport == MessageTransport.SMS) Telephony.Sms.CONTENT_URI else Telephony.Mms.CONTENT_URI
        resolver.delete(android.content.ContentUris.withAppendedId(base, message.id),
            "thread_id = ?", arrayOf(message.threadId.toString()))
        Unit
    }

    override suspend fun markUnread(threadId: Long) = withContext(Dispatchers.IO) {
        require(threadId > 0)
        for ((uri, inbox) in listOf(Telephony.Sms.CONTENT_URI to "type = 1",
            Telephony.Mms.CONTENT_URI to "msg_box = 1 AND m_type IN (130,132)")) {
            requireAccess()
            resolver.update(uri, ContentValues().apply { put("read", 0); put("seen", 0) },
                "thread_id = ? AND $inbox", arrayOf(threadId.toString()))
        }
        Unit
    }

    override suspend fun markThreadRead(threadId: Long) = withContext(Dispatchers.IO) {
        require(threadId > 0)
        for ((uri, inbox) in listOf(Telephony.Sms.CONTENT_URI to "type = 1",
            Telephony.Mms.CONTENT_URI to "msg_box = 1 AND m_type IN (130,132)")) {
            requireAccess()
            resolver.update(uri, ContentValues().apply { put("read", 1); put("seen", 1) },
                "thread_id = ? AND read = 0 AND $inbox", arrayOf(threadId.toString()))
        }
        Unit
    }

    override suspend fun threadForMessage(uri: Uri): Long? = withContext(Dispatchers.IO) {
        if (!isMessageUri(uri)) return@withContext null
        query(uri, arrayOf("thread_id"), null, null).use {
            if (it.moveToFirst()) it.getLong(0).takeIf { id -> id > 0 } else null
        }
    }

    private suspend fun readSms(threadId: Long, before: MessageKey?, limit: Int): List<StoredMessage> {
        val names = simNames()
        val (boundary, args) = boundary(before, MessageTransport.SMS)
        return query(Telephony.Sms.CONTENT_URI,
            arrayOf("_id", "thread_id", "body", "date", "read", "type", "status", "sub_id", "date_sent", "address", "error_code"),
            "thread_id = ? AND type IN (1,2,4,5,6)$boundary", arrayOf(threadId.toString(), *args), "date DESC, _id DESC").use {
            buildList {
                while (size < limit && it.moveToNext()) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val type = it.getInt(5)
                    val status = if (it.isNull(6)) Telephony.Sms.STATUS_NONE else it.getInt(6)
                    val subscription = if (it.isNull(7)) -1 else it.getInt(7)
                    add(StoredMessage(it.getLong(0), it.getLong(1), MessageTransport.SMS, it.stringOrNull(2),
                        it.getLong(3), it.getInt(4) != 0, type != 1, when (type) {
                            1 -> MessageDelivery.RECEIVED
                            2 -> when {
                                status >= Telephony.Sms.STATUS_FAILED -> MessageDelivery.DELIVERY_FAILED
                                status >= Telephony.Sms.STATUS_PENDING -> MessageDelivery.DELIVERY_PENDING
                                status == Telephony.Sms.STATUS_COMPLETE -> MessageDelivery.DELIVERED
                                else -> MessageDelivery.SENT
                            }
                            4 -> MessageDelivery.SENDING
                            5 -> MessageDelivery.FAILED; 6 -> MessageDelivery.QUEUED; else -> MessageDelivery.UNKNOWN
                        }, subscriptionId = subscription,
                        simName = com.meamank.pixelsms.data.sms.SimNames.label(subscription, names),
                        sentTimestampMillis = it.getLong(8).takeIf { time -> time > 0 },
                        address = it.stringOrNull(9), rawStatus = status, errorCode = it.getInt(10)))
                }
            }
        }
    }

    private suspend fun readMms(threadId: Long, before: MessageKey?, limit: Int): List<StoredMessage> {
        val names = simNames()
        val (boundary, args) = boundary(before, MessageTransport.MMS)
        val rows = query(Telephony.Mms.CONTENT_URI,
            arrayOf("_id", "thread_id", "date", "read", "msg_box", "m_type", "sub", "sub_cs", "resp_st", "sub_id", "date_sent"),
            "thread_id = ? AND msg_box IN (1,2,4,5) AND m_type IN (128,130,132)$boundary",
            arrayOf(threadId.toString(), *args), "date DESC, _id DESC").use {
            buildList {
                while (size < limit && it.moveToNext()) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    add(MmsRow(it.getLong(0), it.getLong(1), it.getLong(2) * 1000L, it.getInt(3) != 0,
                        it.getInt(4), it.getInt(5), decodeHeader(it.stringOrNull(6), it.getInt(7)), it.getInt(8), if (it.isNull(9)) -1 else it.getInt(9), it.getLong(10) * 1000L))
                }
            }
        }
        return rows.map { row ->
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val parts = mutableListOf<MessagePart>()
            val texts = mutableListOf<String>()
            if (row.type != 130) {
                query(Uri.parse("content://mms/${row.id}/part"), arrayOf("_id", "ct", "text", "fn", "name", "cl"), null, null, "seq ASC").use {
                    while (it.moveToNext()) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val mime = it.getString(1).orEmpty().lowercase(java.util.Locale.ROOT)
                        when (mime) {
                            "text/plain" -> it.stringOrNull(2)?.takeIf(String::isNotBlank)?.let(texts::add)
                            "text/html" -> if (texts.isEmpty()) it.stringOrNull(2)?.let { html ->
                                texts += HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
                            }
                            "application/smil" -> Unit
                            else -> parts += MessagePart(Uri.parse("content://mms/part/${it.getLong(0)}"), mime,
                                it.stringOrNull(3) ?: it.stringOrNull(4) ?: it.stringOrNull(5))
                        }
                    }
                }
            }
            StoredMessage(row.id, row.threadId, MessageTransport.MMS,
                (listOfNotNull(row.subject?.takeIf(String::isNotBlank)) + texts).joinToString("\n").takeIf(String::isNotEmpty),
                row.date, row.read, row.box != 1, when {
                    row.type == 130 -> MessageDelivery.DOWNLOAD_PENDING
                    row.box == 1 -> MessageDelivery.RECEIVED
                    row.box == 2 -> MessageDelivery.SENT
                    row.box == 5 -> MessageDelivery.FAILED
                    row.responseStatus > 128 -> MessageDelivery.FAILED
                    else -> MessageDelivery.SENDING
                }, parts, subscriptionId = row.subscriptionId,
                simName = com.meamank.pixelsms.data.sms.SimNames.label(row.subscriptionId, names),
                sentTimestampMillis = row.sentDate.takeIf { it > 0 })
        }
    }

    private fun boundary(key: MessageKey?, transport: MessageTransport): Pair<String, Array<String>> {
        if (key == null) return "" to emptyArray()
        if (transport == MessageTransport.MMS && key.timestampMillis % 1000L != 0L) {
            return " AND date <= ?" to arrayOf((key.timestampMillis / 1000).toString())
        }
        val time = if (transport == MessageTransport.SMS) key.timestampMillis else key.timestampMillis / 1000
        return when {
            transport.ordinal < key.transport.ordinal -> " AND date <= ?" to arrayOf(time.toString())
            transport.ordinal > key.transport.ordinal -> " AND date < ?" to arrayOf(time.toString())
            else -> " AND (date < ? OR (date = ? AND _id < ?))" to arrayOf(time.toString(), time.toString(), key.id.toString())
        }
    }

    private fun mapThreads(rows: List<ThreadRow>): List<StoredThread> {
        if (rows.isEmpty()) return emptyList()
        val ids = rows.flatMap { it.recipients }.distinct()
        val addresses = mutableMapOf<Long, String>()
        for (chunk in ids.chunked(200)) {
            query(CANONICAL, arrayOf("_id", "address"), "_id IN (${chunk.joinToString(",") { "?" }})",
                chunk.map(Long::toString).toTypedArray()).use {
                val idIndex = it.getColumnIndexOrThrow("_id")
                val addressIndex = it.getColumnIndexOrThrow("address")
                while (it.moveToNext()) it.stringOrNull(addressIndex)?.let { address -> addresses[it.getLong(idIndex)] = address }
            }
        }
        val unread = mutableSetOf<Long>()
        val args = rows.map { it.id.toString() }.toTypedArray()
        val placeholders = args.joinToString(",") { "?" }
        for ((uri, selection) in listOf(Telephony.Sms.CONTENT_URI to "type = 1",
            Telephony.Mms.CONTENT_URI to "msg_box = 1 AND m_type IN (130,132)")) {
            query(uri, arrayOf("thread_id"), "read = 0 AND $selection AND thread_id IN ($placeholders)", args).use {
                while (it.moveToNext()) unread += it.getLong(0)
            }
        }
        val mmsPreviews = mmsPreviews(rows.filter { it.snippet.isNullOrBlank() }.map { it.id })
        return rows.map { row ->
            StoredThread(
                row.id,
                row.recipients.mapNotNull(addresses::get),
                decodeHeader(row.snippet, row.charset)?.takeIf(String::isNotBlank) ?: mmsPreviews[row.id],
                row.date,
                row.id in unread,
                row.attachments,
            )
        }
    }

    /**
     * The thread index does not always carry a snippet for MMS. Fall back to
     * the latest text part so an image or group message shows its caption
     * instead of "No preview".
     */
    private fun mmsPreviews(threadIds: List<Long>): Map<Long, String> {
        if (threadIds.isEmpty()) return emptyMap()
        val latest = mutableMapOf<Long, Long>()
        for (chunk in threadIds.chunked(200)) {
            query(
                Telephony.Mms.CONTENT_URI,
                arrayOf("_id", "thread_id"),
                "thread_id IN (${chunk.joinToString(",") { "?" }}) AND msg_box IN (1,2,4,5) AND m_type IN (128,132)",
                chunk.map(Long::toString).toTypedArray(),
                "date DESC, _id DESC",
            ).use {
                while (it.moveToNext()) latest.putIfAbsent(it.getLong(1), it.getLong(0))
            }
        }
        if (latest.isEmpty()) return emptyMap()
        val plain = mutableMapOf<Long, String>()
        val html = mutableMapOf<Long, String>()
        for (chunk in latest.values.distinct().chunked(200)) {
            query(
                Uri.parse("content://mms/part"),
                arrayOf("mid", "ct", "text"),
                "mid IN (${chunk.joinToString(",") { "?" }}) AND text IS NOT NULL " +
                    "AND ct IN ('text/plain','text/html')",
                chunk.map(Long::toString).toTypedArray(),
                "seq ASC",
            ).use {
                while (it.moveToNext()) {
                    val mid = it.getLong(0)
                    val text = it.stringOrNull(2)?.takeIf(String::isNotBlank) ?: continue
                    if (it.getString(1) == "text/plain") plain.putIfAbsent(mid, text)
                    else html.putIfAbsent(mid, text)
                }
            }
        }
        return latest.entries.mapNotNull { (thread, mid) ->
            val preview = plain[mid] ?: html[mid]?.let {
                HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()
                    .takeIf(String::isNotBlank)
            }
            preview?.let { thread to it }
        }.toMap()
    }

    private fun threadRow(cursor: Cursor) = ThreadRow(cursor.getLong(0), cursor.getLong(1), cursor.stringOrNull(2), cursor.getInt(3),
        cursor.getString(4).orEmpty().split(' ').mapNotNull(String::toLongOrNull), cursor.getInt(5) != 0)
    private fun query(uri: Uri, projection: Array<String>, selection: String?, args: Array<String>?, order: String? = null): Cursor {
        requireAccess()
        return resolver.query(uri, projection, selection, args, order) ?: throw IOException("Message provider returned no cursor")
    }
    private fun requireAccess() { if (!checkAccess()) throw SecurityException("Message access unavailable") }
    private fun Cursor.stringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
    private fun decodeHeader(value: String?, charset: Int): String? {
        if (value == null || charset == 0) return value
        return runCatching { String(value.toByteArray(Charsets.ISO_8859_1), Charset.forName(CharacterSets.getMimeName(charset))) }.getOrDefault(value)
    }
    private data class ThreadRow(val id: Long, val date: Long, val snippet: String?, val charset: Int,
        val recipients: List<Long>, val attachments: Boolean)
    private data class MmsRow(val id: Long, val threadId: Long, val date: Long, val read: Boolean,
        val box: Int, val type: Int, val subject: String?, val responseStatus: Int, val subscriptionId: Int, val sentDate: Long)
    companion object {
        fun isMessageUri(uri: Uri): Boolean = uri.scheme == "content" && uri.authority in setOf("sms", "mms") &&
            uri.query == null && uri.fragment == null && uri.pathSegments.size == 1 &&
            uri.pathSegments.single().toLongOrNull()?.let { it > 0 } == true
        private val COMBINED = Uri.parse("content://mms-sms")
        private val THREADS = Uri.parse("content://mms-sms/conversations?simple=true")
        private val CANONICAL = Uri.parse("content://mms-sms/canonical-addresses")
        private val THREAD_PROJECTION = arrayOf("_id", "date", "snippet", "snippet_cs", "recipient_ids", "has_attachment")
        val MESSAGE_ORDER: Comparator<StoredMessage> = compareByDescending<StoredMessage> { it.timestampMillis }
            .thenByDescending { it.transport.ordinal }.thenByDescending { it.id }
    }
}
