package com.meamank.pixelsms.data.sms

import kotlinx.coroutines.flow.Flow

/** Read-only access to SMS stored by Android, without duplicating messages locally. */
interface SmsRepository {
    /**
     * Emits once after observation starts and whenever SMS data changes.
     * Consumers should invalidate loaded pages and refresh, rather than append on change.
     * Collect only while SMS access is allowed; cancellation releases the observer.
     */
    val changes: Flow<Unit>

    /** Returns conversations newest first; an empty page means no results for this key. */
    suspend fun getConversations(
        pageSize: Int = 30,
        before: SmsConversationPageKey? = null
    ): List<SmsConversation>

    /** Returns a thread's messages newest first, ready for older-page loading. */
    suspend fun getMessages(
        threadId: Long,
        pageSize: Int = 100,
        before: SmsPageKey? = null
    ): List<SmsMessage>
}
