package com.meamank.pixelsms.data.finance

import android.content.ContentResolver
import com.meamank.pixelsms.ui.finance.FinanceSourceMessage
import com.meamank.pixelsms.ui.finance.MessageLookup
import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [MessageLookup] over Android's SMS provider - the source of finance rows. */
class TelephonyFinanceMessageLookup(context: Context) : MessageLookup {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    override suspend fun byId(id: Long): FinanceSourceMessage? =
        withContext(Dispatchers.IO) {
            try {
                resolver
                    .query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms._ID, Telephony.Sms.THREAD_ID, Telephony.Sms.BODY),
                        "${Telephony.Sms._ID} = ?",
                        arrayOf(id.toString()),
                        null,
                    )?.use { cursor ->
                        if (!cursor.moveToFirst()) return@use null
                        FinanceSourceMessage(
                            id = cursor.getLong(0),
                            threadId = cursor.getLong(1),
                            body = cursor.getString(2),
                        )
                    }
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
}
