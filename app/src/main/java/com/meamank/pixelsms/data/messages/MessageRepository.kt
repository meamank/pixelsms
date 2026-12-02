package com.meamank.pixelsms.data.messages

import android.net.Uri
import kotlinx.coroutines.flow.Flow

enum class MessageTransport { SMS, MMS }
enum class MessageDelivery { RECEIVED, SENT, DELIVERED, SENDING, FAILED, QUEUED, UNKNOWN, DOWNLOAD_PENDING, DELIVERY_FAILED, DELIVERY_PENDING }
data class MessageKey(val timestampMillis: Long, val transport: MessageTransport, val id: Long)
data class ThreadKey(val timestampMillis: Long, val id: Long)
data class MessagePart(val uri: Uri, val mimeType: String, val name: String?)
data class StoredMessage(
    val id: Long, val threadId: Long, val transport: MessageTransport,
    val body: String?, val timestampMillis: Long, val isRead: Boolean,
    val isOutgoing: Boolean, val delivery: MessageDelivery,
    val attachments: List<MessagePart> = emptyList(),
    val subscriptionId: Int = -1, val simName: String? = null,
    val sentTimestampMillis: Long? = null, val address: String? = null,
    val rawStatus: Int? = null, val errorCode: Int? = null
) {
    val key get() = MessageKey(timestampMillis, transport, id)
    val identity get() = "${transport.name}-$id"
}
data class StoredThread(
    val id: Long, val addresses: List<String>, val snippet: String?,
    val timestampMillis: Long, val hasUnread: Boolean, val hasAttachments: Boolean
)
data class MessagePage<T, K>(val items: List<T>, val next: K?)

interface MessageRepository {
    val changes: Flow<Unit>
    suspend fun threads(before: ThreadKey? = null, pageSize: Int = 30): MessagePage<StoredThread, ThreadKey>
    suspend fun thread(id: Long): StoredThread?
    suspend fun messages(threadId: Long, before: MessageKey? = null, pageSize: Int = 100): MessagePage<StoredMessage, MessageKey>
    suspend fun markRead(threadId: Long, messages: List<StoredMessage>)
    /** Marks every incoming inbox message read (SMS and MMS). */
    suspend fun markAllRead() { throw UnsupportedOperationException() }
    suspend fun deleteThread(threadId: Long) { throw UnsupportedOperationException() }
    suspend fun deleteMessage(message: StoredMessage) { throw UnsupportedOperationException() }
    suspend fun markUnread(threadId: Long) { throw UnsupportedOperationException() }
    suspend fun markThreadRead(threadId: Long) { throw UnsupportedOperationException() }
    suspend fun threadForMessage(uri: Uri): Long? = null
    fun searchMessages(query: String, limit: Int = 100): Flow<List<StoredThread>> = scanMessages(query, limit)
}
