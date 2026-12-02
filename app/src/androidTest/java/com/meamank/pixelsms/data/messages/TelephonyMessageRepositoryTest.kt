package com.meamank.pixelsms.data.messages

import android.content.*
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** All SQL runs in a private in-memory provider; the real message inbox is never read or written. */
@RunWith(AndroidJUnit4::class)
class TelephonyMessageRepositoryTest {
    @Test fun mixedTransportPagingHandlesSameIdsAndSubsecondSmsWithoutGaps() = withProvider { p, repo ->
        p.sms(1, 2001); p.sms(2, 2000); p.sms(3, 1000)
        p.mms(2, 2); p.mms(1, 1)
        val result = mutableListOf<StoredMessage>()
        var key: MessageKey? = null
        do { val page = repo.messages(1, key, 2); result += page.items; key = page.next } while (key != null)
        assertEquals(listOf("SMS-1", "MMS-2", "SMS-2", "MMS-1", "SMS-3"), result.map { it.identity })
        assertEquals(result.size, result.map { it.identity }.distinct().size)
    }

    @Test fun historyExcludesDraftsReportsAndOtherThreadsAndKeepsSendFailures() = withProvider { p, repo ->
        p.sms(1, 5000, type = 3); p.sms(2, 4000, type = 5)
        p.sms(3, 3000, type = 6); p.sms(4, 2000, thread = 2)
        p.mms(1, 5, type = 134); p.mms(2, 4, box = 3); p.mms(3, 3, type = 130)
        val result = repo.messages(1).items
        assertEquals(setOf("SMS-2", "SMS-3", "MMS-3"), result.map { it.identity }.toSet())
        assertEquals(MessageDelivery.FAILED, result.first { it.identity == "SMS-2" }.delivery)
        assertEquals(MessageDelivery.DOWNLOAD_PENDING, result.first { it.identity == "MMS-3" }.delivery)
    }

    @Test fun threadPaginationIsDeterministicEvenWhenProviderIgnoresIdSort() = withProvider { p, repo ->
        for (id in listOf(2, 8, 1, 9, 3, 7)) p.thread(id, 2000)
        p.thread(4, 1000)
        val result = mutableListOf<Long>()
        var key: ThreadKey? = null
        do { val page = repo.threads(key, 2); result += page.items.map { it.id }; key = page.next } while (key != null)
        assertEquals(listOf(9L, 8L, 7L, 3L, 2L, 1L, 4L), result)
    }

    @Test fun mmsOnlyThreadsResolveAddressesAndUnreadIncludesOlderMms() = withProvider { p, repo ->
        p.thread(1, 3000); p.thread(2, 2000)
        p.mms(1, 3, read = false)
        p.sms(1, 2000, thread = 2, read = true)
        val rows = repo.threads().items
        assertEquals(listOf("+12025550123"), rows.first().addresses)
        assertTrue(rows.first().hasUnread)
        assertFalse(rows.last().hasUnread)
        assertEquals(1L, repo.thread(1)?.id)
        assertNull(repo.thread(999))
    }

    @Test fun mmsPartsPreserveTextAndBinaryUrisWithoutRenderingSmil() = withProvider { p, repo ->
        p.mms(1, 1)
        p.part(1, 1, "text/plain", "Hello MMS")
        p.part(2, 1, "application/smil", "<smil>not shown</smil>")
        p.part(3, 1, "image/png", null)
        val message = repo.messages(1).items.single()
        assertEquals("Hello MMS", message.body)
        assertEquals(1, message.attachments.size)
        assertEquals(Uri.parse("content://mms/part/3"), message.attachments.single().uri)
    }

    @Test fun markReadTouchesOnlyLoadedIncomingRowsInTheSelectedThread() = withProvider { p, repo ->
        p.sms(1, 1000); p.sms(2, 2000, type = 2); p.sms(3, 3000, thread = 2)
        p.mms(1, 1); p.mms(2, 2, thread = 2)
        val loaded = repo.messages(1).items
        repo.markRead(1, loaded)
        assertEquals(1, p.read("sms", 1)); assertEquals(0, p.read("sms", 2)); assertEquals(0, p.read("sms", 3))
        assertEquals(1, p.read("mms", 1)); assertEquals(0, p.read("mms", 2))
    }

    @Test fun deniedAccessPreventsQueriesAndReadUpdates() = withProvider { p, _ ->
        val denied = TelephonyMessageRepository(ContentResolver.wrap(p)) { false }
        assertThrows(SecurityException::class.java) { runBlocking { denied.threads() } }
        assertThrows(SecurityException::class.java) { runBlocking { denied.messages(1) } }
        assertThrows(SecurityException::class.java) { runBlocking { denied.markRead(1, emptyList()) } }
        assertEquals(0, p.queryCount)
    }

    @Test fun smsDeliveryFailureAndMmsSendFailureRemainDistinctFromSuccess() = withProvider { p, repo ->
        p.sms(1, 2000, type = 2)
        p.db.execSQL("UPDATE sms SET status = 64 WHERE _id = 1")
        p.mms(1, 1, box = 4, type = 128)
        p.db.execSQL("UPDATE mms SET resp_st = 192 WHERE _id = 1")
        val messages = repo.messages(1).items
        assertEquals(MessageDelivery.DELIVERY_FAILED, messages.first { it.transport == MessageTransport.SMS }.delivery)
        assertEquals(MessageDelivery.FAILED, messages.first { it.transport == MessageTransport.MMS }.delivery)
    }

    @Test fun unreadAndDeleteOnlyTouchTheChosenThreadAndTransport() = withProvider { p, repo ->
        p.sms(1, 1000, read = true); p.sms(2, 2000, thread = 2, read = true)
        p.mms(1, 1, read = true); p.mms(2, 2, thread = 2, read = true)
        repo.markUnread(1)
        assertEquals(0, p.read("sms", 1)); assertEquals(1, p.read("sms", 2))
        assertEquals(0, p.read("mms", 1)); assertEquals(1, p.read("mms", 2))
        val sms = repo.messages(1).items.first { it.transport == MessageTransport.SMS }
        repo.deleteMessage(sms.copy(threadId = 2)) // A mismatched thread cannot delete the row.
        assertEquals(2, repo.messages(1).items.size)
        repo.deleteMessage(sms)
        assertEquals(listOf("MMS-1"), repo.messages(1).items.map { it.identity })
        repo.deleteThread(1)
        assertTrue(repo.messages(1).items.isEmpty())
        assertEquals(2, repo.messages(2).items.size)
    }

    @Test fun accessLossBlocksAllNewWritesAndMessageNavigation() = withProvider { p, _ ->
        val denied = TelephonyMessageRepository(ContentResolver.wrap(p)) { false }
        assertThrows(SecurityException::class.java) { runBlocking { denied.deleteThread(1) } }
        assertThrows(SecurityException::class.java) { runBlocking { denied.markUnread(1) } }
        assertThrows(SecurityException::class.java) { runBlocking {
            denied.deleteMessage(StoredMessage(1, 1, MessageTransport.SMS, "Test", 1000, false, false, MessageDelivery.RECEIVED))
        } }
        assertThrows(SecurityException::class.java) { runBlocking { denied.threadForMessage(Uri.parse("content://sms/1")) } }
        assertNull(denied.threadForMessage(Uri.parse("content://evil/1")))
        assertEquals(0, p.queryCount)
    }

    @Test fun nativeSearchIncludesOldSmsMmsBodiesAndLiteralWildcardsWithoutOpeningHistories() = withProvider { p, repo ->
        p.thread(1, 3000); p.thread(2, 2000)
        p.sms(1, 1000); p.sms(2, 2000)
        p.db.execSQL("UPDATE sms SET body = 'old 50%_offer' WHERE _id = 1")
        p.mms(1, 2, thread = 2)
        p.part(1, 1, "text/plain", "MMS 50%_offer")
        val result = repo.searchMessages("50%_offer").toList().last()
        assertEquals(setOf(1L, 2L), result.map { it.id }.toSet())
        assertTrue(repo.searchMessages("missing").toList().last().isEmpty())
        assertTrue(p.queryCount < 40)
    }

    @Test fun simMetadataAndConfirmedDeliveryAreMappedWithoutInventingMissingValues() = withProvider { p, _ ->
        p.sms(1, 3000, type = 2); p.sms(2, 2000, type = 2); p.sms(3, 1000, type = 2)
        p.db.execSQL("UPDATE sms SET status=0, sub_id=7, date_sent=2500, address='+12025550123' WHERE _id=1")
        p.db.execSQL("UPDATE sms SET status=NULL, sub_id=NULL WHERE _id=2")
        p.db.execSQL("UPDATE sms SET status=32 WHERE _id=3")
        val repo = TelephonyMessageRepository(ContentResolver.wrap(p), simNames = { mapOf(7 to "Jio") }) { true }
        val rows = repo.messages(1).items
        assertEquals(MessageDelivery.DELIVERED, rows[0].delivery)
        assertEquals("Jio", rows[0].simName)
        assertEquals(2500L, rows[0].sentTimestampMillis)
        assertEquals("+12025550123", rows[0].address)
        assertEquals(MessageDelivery.SENT, rows[1].delivery)
        assertNull(rows[1].simName)
        assertEquals(MessageDelivery.DELIVERY_PENDING, rows[2].delivery)
        p.mms(99, 4)
        p.db.execSQL("UPDATE mms SET sub_id=NULL, date_sent=3 WHERE _id=99")
        val mms = repo.messages(1).items.first { it.transport == MessageTransport.MMS }
        assertNull(mms.simName)
        assertEquals(3000L, mms.sentTimestampMillis)
    }

    private fun withProvider(block: suspend (MemoryProvider, TelephonyMessageRepository) -> Unit) = runBlocking {
        val p = MemoryProvider()
        try { block(p, TelephonyMessageRepository(ContentResolver.wrap(p)) { true }) } finally { p.db.close() }
    }

    private class MemoryProvider : ContentProvider() {
        val db = SQLiteDatabase.create(null).apply {
            execSQL("CREATE TABLE sms (_id INTEGER PRIMARY KEY, thread_id INTEGER, body TEXT, date INTEGER, read INTEGER, seen INTEGER DEFAULT 0, type INTEGER, status INTEGER DEFAULT -1, address TEXT DEFAULT 'BANK', sub_id INTEGER DEFAULT -1, date_sent INTEGER DEFAULT 0, error_code INTEGER DEFAULT 0)")
            execSQL("CREATE TABLE mms (_id INTEGER PRIMARY KEY, thread_id INTEGER, date INTEGER, read INTEGER, seen INTEGER DEFAULT 0, msg_box INTEGER, m_type INTEGER, sub TEXT, sub_cs INTEGER DEFAULT 0, resp_st INTEGER DEFAULT 0, sub_id INTEGER DEFAULT -1, date_sent INTEGER DEFAULT 0)")
            execSQL("CREATE TABLE threads (_id INTEGER PRIMARY KEY, date INTEGER, snippet TEXT, snippet_cs INTEGER DEFAULT 0, recipient_ids TEXT, has_attachment INTEGER DEFAULT 0, message_count INTEGER DEFAULT 1)")
            execSQL("CREATE TABLE canonical_addresses (_id INTEGER PRIMARY KEY, address TEXT)")
            execSQL("INSERT INTO canonical_addresses VALUES (1, '+12025550123')")
            execSQL("CREATE TABLE part (_id INTEGER PRIMARY KEY, mid INTEGER, ct TEXT, text TEXT, fn TEXT, name TEXT, cl TEXT, seq INTEGER DEFAULT 0)")
        }
        var queryCount = 0
        override fun onCreate() = true
        override fun getType(uri: Uri) = "text/plain"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
            queryCount++
            val table = when (uri.authority) {
                "sms" -> "sms"
                "mms" -> if (uri.pathSegments.lastOrNull() == "part") "part" else "mms"
                else -> if (uri.pathSegments.first() == "canonical-addresses") "canonical_addresses" else "threads"
            }
            val scoped = if (table == "part" && uri.pathSegments.size > 1) "mid = ${uri.pathSegments.first().toLong()}" else selection
            // Reproduce AOSP's simple=true query, which always uses date DESC alone.
            return db.query(table, projection, scoped, args, null, null, if (table == "threads") "date DESC" else order)
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) =
            db.update(if (uri.authority == "sms") "sms" else "mms", values, selection, args)
        override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
            val id = requireNotNull(uri.lastPathSegment?.toLongOrNull())
            if (uri.authority == "mms-sms") {
                return db.delete("sms", "thread_id = ?", arrayOf(id.toString())) +
                    db.delete("mms", "thread_id = ?", arrayOf(id.toString()))
            }
            val table = if (uri.authority == "sms") "sms" else "mms"
            return db.delete(table, "_id = ?" + if (selection != null) " AND ($selection)" else "",
                arrayOf(id.toString(), *(args ?: emptyArray())))
        }
        fun sms(id: Long, date: Long, thread: Long = 1, type: Int = 1, read: Boolean = false) {
            db.execSQL("INSERT INTO sms (_id,thread_id,body,date,read,type) VALUES (?,?,?,?,?,?)",
                arrayOf(id, thread, "Synthetic SMS", date, if (read) 1 else 0, type))
        }
        fun mms(id: Long, date: Long, thread: Long = 1, type: Int = 132, box: Int = 1, read: Boolean = false) {
            db.execSQL("INSERT INTO mms (_id,thread_id,date,read,msg_box,m_type) VALUES (?,?,?,?,?,?)",
                arrayOf(id, thread, date, if (read) 1 else 0, box, type))
        }
        fun thread(id: Int, date: Long) {
            db.execSQL("INSERT INTO threads (_id,date,snippet,recipient_ids) VALUES (?,?,?,?)", arrayOf(id, date, "Synthetic preview", "1"))
        }
        fun part(id: Long, mid: Long, type: String, text: String?) {
            db.execSQL("INSERT INTO part (_id,mid,ct,text) VALUES (?,?,?,?)", arrayOf(id, mid, type, text))
        }
        fun read(table: String, id: Long) = db.rawQuery("SELECT read FROM $table WHERE _id = ?", arrayOf(id.toString())).use {
            it.moveToFirst(); it.getInt(0)
        }
    }
}
