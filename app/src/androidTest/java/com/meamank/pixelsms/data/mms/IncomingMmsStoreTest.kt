package com.meamank.pixelsms.data.mms

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.mmslib.pdu.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

/** Exercises the real inbox writer against an isolated, in-memory provider, never content://mms. */
@RunWith(AndroidJUnit4::class)
class IncomingMmsStoreTest {
    @Test fun notificationIsIdempotentAndPreservesSeparateSims() = withStore { h ->
        val uri = h.store.ensureNotification(h.notice)
        assertEquals(uri, h.store.ensureNotification(h.notice))
        assertFalse(h.store.isRetrieved(uri))
        assertEquals(1, h.provider.count("mms"))
        assertEquals(1, h.provider.count("addr"))
        assertNotEquals(uri, h.store.ensureNotification(h.notice.copy(subscriptionId = 8)))
        assertEquals(2, h.provider.count("mms"))
    }

    @Test fun commitsAttachmentsAddressesAndGroupThreadWithoutReinsertingMessage() = withStore { h ->
        val uri = h.store.ensureNotification(h.notice)
        h.store.saveRetrieved(uri, h.notice, h.message)
        assertTrue(h.store.isRetrieved(uri))
        assertEquals(1, h.provider.count("mms"))
        assertEquals(2, h.provider.count("part"))
        assertEquals(setOf(MmsFixtures.SENDER, "+12025550456"), h.participants)
        h.provider.db.rawQuery("SELECT ct, text, _id FROM part ORDER BY seq", null).use {
            assertTrue(it.moveToFirst())
            assertEquals("text/plain", it.getString(0))
            assertEquals("Hello from MMS", it.getString(1))
            assertTrue(it.moveToNext())
            assertEquals("image/png", it.getString(0))
            assertArrayEquals(MmsFixtures.image, h.provider.partFile(it.getLong(2)).readBytes())
        }
        h.provider.db.rawQuery("SELECT date, date_sent FROM mms", null).use {
            assertTrue(it.moveToFirst()); assertEquals(1700000000L, it.getLong(0)); assertEquals(1700000000L, it.getLong(1))
        }
        h.store.saveRetrieved(uri, h.notice, h.message)
        assertEquals(2, h.provider.count("part"))
    }

    @Test fun interruptedPartWriteLeavesPendingRowAndRetryReplacesPartialParts() = withStore { h ->
        val uri = h.store.ensureNotification(h.notice)
        h.provider.failSecondPart = true
        assertThrows(IOException::class.java) { h.store.saveRetrieved(uri, h.notice, h.message) }
        assertFalse(h.store.isRetrieved(uri))
        assertEquals(1, h.provider.count("part"))
        h.provider.failSecondPart = false
        h.store.saveRetrieved(uri, h.notice, h.message)
        assertTrue(h.store.isRetrieved(uri))
        assertEquals(1, h.provider.count("mms"))
        assertEquals(2, h.provider.count("part"))
        assertEquals(3, h.provider.count("addr"))
    }

    @Test fun notificationRepairRecoversMissingSenderAddress() = withStore { h ->
        val uri = h.store.ensureNotification(h.notice)
        h.provider.db.delete("addr", null, null)
        assertEquals(uri, h.store.ensureNotification(h.notice))
        assertEquals(1, h.provider.count("addr"))
        assertEquals(1, h.provider.count("mms"))
    }

    @Test fun deliveryReportKeepsThreadAssociationAndIsIdempotent() = withStore { h ->
        h.provider.db.insertOrThrow("mms", null, ContentValues().apply {
            put("m_id", "message-1"); put("m_type", PduHeaders.MESSAGE_TYPE_SEND_REQ)
            put("sub_id", 7); put("thread_id", 88)
        })
        val report = MmsCodec.decode(MmsFixtures.report(), 1700000000000) as DeliveryInd
        h.store.saveReport(report, 7)
        h.store.saveReport(report, 7)
        assertEquals(2, h.provider.count("mms"))
        h.provider.db.rawQuery("SELECT thread_id, st FROM mms WHERE m_type = 134", null).use {
            assertTrue(it.moveToFirst()); assertEquals(88L, it.getLong(0)); assertEquals(report.status, it.getInt(1))
        }
    }

    @Test fun readReportIsIdempotentAndRetainsReadStatusAndAddresses() = withStore { h ->
        val report = MmsCodec.decode(MmsFixtures.readReport(), 1700000000000) as ReadOrigInd
        h.store.saveReport(report, 7)
        h.store.saveReport(report, 7)
        assertEquals(1, h.provider.count("mms"))
        assertEquals(2, h.provider.count("addr"))
        h.provider.db.rawQuery("SELECT read_status FROM mms", null).use {
            assertTrue(it.moveToFirst()); assertEquals(PduHeaders.READ_STATUS_READ, it.getInt(0))
        }
    }

    private class Harness {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "mms-provider-${UUID.randomUUID()}")
        val provider = MemoryProvider(directory)
        var participants = emptySet<String>()
        val store = IncomingMmsStore(ContentResolver.wrap(provider), { participants = it; 42L }, { MmsFixtures.SELF })
        val push = MmsPush(1, 6, byteArrayOf(), MmsFixtures.notice(), 7, 1700000000000)
        val notice = MmsCodec.notice(push, MmsCodec.decode(push.data, push.receivedTimestampMillis) as NotificationInd)
        val message = MmsCodec.decode(MmsFixtures.retrieved(), push.receivedTimestampMillis) as RetrieveConf
    }

    private fun withStore(block: (Harness) -> Unit) {
        val h = Harness()
        try { block(h) } finally { h.provider.db.close(); h.directory.deleteRecursively() }
    }

    private class MemoryProvider(private val directory: File) : ContentProvider() {
        val db = SQLiteDatabase.create(null).apply {
            execSQL("CREATE TABLE mms (_id INTEGER PRIMARY KEY, m_type INTEGER, ct_l TEXT, tr_id TEXT, v INTEGER, exp INTEGER, m_size INTEGER, sub_id INTEGER, date INTEGER, read INTEGER, seen INTEGER, st INTEGER, sub TEXT, sub_cs INTEGER, thread_id INTEGER, ct_t TEXT, m_id TEXT, date_sent INTEGER, retr_st INTEGER, d_rpt INTEGER, rr INTEGER, text_only INTEGER, read_status INTEGER)")
            execSQL("CREATE TABLE addr (_id INTEGER PRIMARY KEY, mid INTEGER, address TEXT, type INTEGER, charset INTEGER)")
            execSQL("CREATE TABLE part (_id INTEGER PRIMARY KEY, mid INTEGER, ct TEXT, chset INTEGER, seq INTEGER, cid TEXT, cl TEXT, fn TEXT, name TEXT, cd TEXT, text TEXT)")
        }
        var failSecondPart = false
        override fun onCreate() = true
        override fun getType(uri: Uri) = MmsPush.MIME_TYPE
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            val (table, scope) = target(uri)
            return db.query(table, projection, where(scope, selection), selectionArgs, null, null, sortOrder)
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val (table, _) = target(uri)
            if (table == "part" && failSecondPart && count("part") == 1) throw IOException("Synthetic part failure")
            val row = ContentValues(values)
            if (table != "mms") row.put("mid", uri.pathSegments[0].toLong())
            val id = db.insertOrThrow(table, null, row)
            return if (table == "mms") ContentUris.withAppendedId(Uri.parse("content://mms"), id)
                else Uri.parse("content://mms/$table/$id")
        }
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            val (table, scope) = target(uri)
            return db.delete(table, where(scope, selection), selectionArgs)
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            val (table, scope) = target(uri)
            return db.update(table, values, where(scope, selection), selectionArgs)
        }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            directory.mkdirs()
            return ParcelFileDescriptor.open(partFile(ContentUris.parseId(uri)),
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_WRITE_ONLY)
        }
        fun partFile(id: Long) = File(directory, "$id.part")
        fun count(table: String) = db.rawQuery("SELECT COUNT(*) FROM $table", null).use { it.moveToFirst(); it.getInt(0) }
        private fun target(uri: Uri): Pair<String, String?> {
            val parts = uri.pathSegments
            return when {
                parts.isEmpty() || parts == listOf("inbox") -> "mms" to null
                parts.size == 1 -> "mms" to "_id = ${parts[0].toLong()}"
                parts[1] in listOf("part", "addr") -> parts[1] to "mid = ${parts[0].toLong()}"
                else -> throw IllegalArgumentException()
            }
        }
        private fun where(scope: String?, selection: String?) = listOfNotNull(scope, selection).takeIf { it.isNotEmpty() }
            ?.joinToString(" AND ") { "($it)" }
    }
}
