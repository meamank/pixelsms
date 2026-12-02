package com.meamank.pixelsms.data.sms

import android.content.ContentResolver
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

class SmsConversationReader(
    private val contentResolver: ContentResolver,
    private val smsReader: SmsReader
) {
    /** Queries are not an atomic snapshot; refresh pages when provider data changes. */
    suspend fun readConversations(
        pageSize: Int = 30,
        before: SmsConversationPageKey? = null
    ): List<SmsConversation> = withContext(Dispatchers.IO) {
        require(pageSize in 1..100) { "pageSize must be between 1 and 100" }

        val selection = before?.let {
            "(${Telephony.Sms.DATE} < ? OR " +
                "(${Telephony.Sms.DATE} = ? AND ${Telephony.Sms.THREAD_ID} < ?))"
        }
        val selectionArgs = before?.let {
            arrayOf(
                it.timestampMillis.toString(),
                it.timestampMillis.toString(),
                it.threadId.toString()
            )
        }

        // Use only columns explicitly mapped by the SMS conversation view.
        val cursor = contentResolver.query(
            Telephony.Sms.Conversations.CONTENT_URI,
            arrayOf(
                Telephony.Sms.Conversations.THREAD_ID,
                Telephony.Sms.Conversations.MESSAGE_COUNT
            ),
            selection,
            selectionArgs,
            "${Telephony.Sms.DATE} DESC, ${Telephony.Sms.THREAD_ID} DESC"
        ) ?: throw IOException("SMS conversation provider returned a null cursor")

        val threadCounts = cursor.use {
            val threadIndex = it.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val countIndex =
                it.getColumnIndexOrThrow(Telephony.Sms.Conversations.MESSAGE_COUNT)
            val counts = linkedMapOf<Long, Int>()

            // Equal latest-message dates can produce duplicate rows for a thread.
            while (counts.size < pageSize && it.moveToNext()) {
                ensureActive()
                val threadId = it.getLong(threadIndex)
                if (threadId !in counts) {
                    counts[threadId] = it.getInt(countIndex)
                }
            }

            counts
        }

        if (threadCounts.isEmpty()) return@withContext emptyList()

        val latestMessages = mutableListOf<SmsMessage>()
        for (threadId in threadCounts.keys) {
            ensureActive()
            val latestMessage = smsReader.readMessages(
                threadId = threadId,
                pageSize = 1
            ).firstOrNull()

            // A thread may have been deleted since the conversation query.
            if (latestMessage != null) {
                latestMessages.add(latestMessage)
            }
        }

        val unreadThreadIds = readUnreadThreadIds(
            latestMessages.map { it.threadId }
        )

        latestMessages.map { message ->
            SmsConversation(
                threadId = message.threadId,
                latestMessage = message,
                messageCount = threadCounts.getValue(message.threadId),
                hasUnreadMessages = message.threadId in unreadThreadIds
            )
        }.sortedWith(
            compareByDescending<SmsConversation> { it.latestMessage.timestampMillis }
                .thenByDescending { it.threadId }
        )
    }

    /** Called from the IO dispatcher used by [readConversations]. */
    private suspend fun readUnreadThreadIds(threadIds: List<Long>): Set<Long> {
        if (threadIds.isEmpty()) return emptySet()

        val placeholders = threadIds.joinToString(",") { "?" }
        val selection =
            "${Telephony.Sms.THREAD_ID} IN ($placeholders) AND " +
                "${Telephony.Sms.TYPE} = ? AND ${Telephony.Sms.READ} = ?"
        val selectionArgs = (
            threadIds.map { it.toString() } +
                listOf(Telephony.Sms.MESSAGE_TYPE_INBOX.toString(), "0")
            ).toTypedArray()

        val cursor = contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.THREAD_ID),
            selection,
            selectionArgs,
            null
        ) ?: throw IOException("SMS unread query returned a null cursor")

        val coroutineContext = currentCoroutineContext()
        return cursor.use {
            val threadIndex = it.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
            val unreadIds = mutableSetOf<Long>()

            while (unreadIds.size < threadIds.size && it.moveToNext()) {
                coroutineContext.ensureActive()
                unreadIds.add(it.getLong(threadIndex))
            }

            unreadIds
        }
    }
}
