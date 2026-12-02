package com.meamank.pixelsms.data.finance

import android.content.ContentResolver
import android.content.Context
import android.provider.Telephony
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One inbox SMS read from Android's telephony provider. */
data class FinanceSms(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val date: Long,
)

/**
 * Reads the SMS rows the finance pipeline parses.
 *
 * ClearSMS reads from its own messages table; PixelSMS keeps messages in
 * the telephony provider, so this is the bridge. Only inbox messages are
 * considered - bank alerts are inbound, and outgoing copies never carry a
 * second transaction.
 */
class FinanceSmsReader(private val context: Context) {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    suspend fun recent(sinceMs: Long?): List<FinanceSms> =
        withContext(Dispatchers.IO) {
            if (!SmsAccessChecker(context).checkAccess().hasReadSmsPermission) return@withContext emptyList()
            val selection = buildString {
                append("${Telephony.Sms.TYPE} = ?")
                if (sinceMs != null) append(" AND ${Telephony.Sms.DATE} >= ?")
            }
            val args =
                buildList {
                    add(Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
                    if (sinceMs != null) add(sinceMs.toString())
                }.toTypedArray()
            val rows = mutableListOf<FinanceSms>()
            try {
                resolver
                    .query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(
                            Telephony.Sms._ID,
                            Telephony.Sms.THREAD_ID,
                            Telephony.Sms.ADDRESS,
                            Telephony.Sms.BODY,
                            Telephony.Sms.DATE,
                        ),
                        selection,
                        args,
                        "${Telephony.Sms.DATE} ASC",
                    )?.use { cursor ->
                        val idIndex = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                        val threadIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                        val addressIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                        val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                        val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                        while (cursor.moveToNext()) {
                            val body = cursor.getString(bodyIndex) ?: continue
                            val address = cursor.getString(addressIndex) ?: continue
                            rows +=
                                FinanceSms(
                                    id = cursor.getLong(idIndex),
                                    threadId = cursor.getLong(threadIndex),
                                    address = address,
                                    body = body,
                                    date = cursor.getLong(dateIndex),
                                )
                        }
                    }
            } catch (_: SecurityException) {
                return@withContext emptyList()
            } catch (_: IllegalArgumentException) {
                return@withContext emptyList()
            }
            rows
        }
}
