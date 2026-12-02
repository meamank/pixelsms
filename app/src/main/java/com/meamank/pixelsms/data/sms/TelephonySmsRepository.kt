package com.meamank.pixelsms.data.sms

import android.content.ContentResolver
import android.database.ContentObserver
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

class TelephonySmsRepository(
    private val contentResolver: ContentResolver,
    private val smsReader: SmsReader = SmsReader(contentResolver),
    private val conversationReader: SmsConversationReader =
        SmsConversationReader(contentResolver, smsReader)
) : SmsRepository {

    // Cold flow: no provider access or registration until a consumer collects it.
    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                // Provider callbacks may run on binder threads. Keep them non-blocking.
                trySend(Unit)
            }
        }

        contentResolver.registerContentObserver(
            Telephony.Sms.CONTENT_URI,
            true,
            observer
        )

        // Register first so a change between initial loading and observation isn't lost.
        trySend(Unit)

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }.conflate().flowOn(Dispatchers.IO)

    override suspend fun getConversations(
        pageSize: Int,
        before: SmsConversationPageKey?
    ): List<SmsConversation> = conversationReader.readConversations(
        pageSize = pageSize,
        before = before
    )

    override suspend fun getMessages(
        threadId: Long,
        pageSize: Int,
        before: SmsPageKey?
    ): List<SmsMessage> = smsReader.readMessages(
        threadId = threadId,
        pageSize = pageSize,
        before = before
    )
}
