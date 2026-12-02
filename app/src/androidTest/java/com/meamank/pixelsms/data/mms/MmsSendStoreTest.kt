package com.meamank.pixelsms.data.mms

import android.content.ContentUris
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MmsSendStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun outboxRowStoresGroupAddressesTextAndBinaryParts() {
        assumeTrue(
            "PixelSMS must hold the SMS role",
            com.meamank.pixelsms.data.sms.DefaultSmsAppChecker.isDefault(context),
        )
        val recipients = listOf("+12025550123", "+12025550124")
        val image = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
        val store = TelephonyOutgoingMmsStore(context.contentResolver)
        val threadId = Telephony.Threads.getOrCreateThreadId(context, recipients.toSet())
        val uri = store.insert(
            recipients = recipients,
            body = "Hello group",
            attachments = listOf(OutgoingMmsPart("image/png", "photo.png", image)),
            subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId(),
            threadId = threadId,
            messageSize = 1024,
            sentAtMillis = System.currentTimeMillis(),
        )
        val id = ContentUris.parseId(uri)
        try {
            context.contentResolver.query(
                uri,
                arrayOf("msg_box", "m_type", "thread_id", "text_only"),
                null,
                null,
                null,
            )?.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(4, cursor.getInt(0))
                assertEquals(128, cursor.getInt(1))
                assertEquals(threadId, cursor.getLong(2))
                assertEquals(0, cursor.getInt(3))
            } ?: error("MMS row missing")

            val addresses = mutableListOf<Pair<Int, String>>()
            context.contentResolver.query(
                android.net.Uri.parse("content://mms/$id/addr"),
                arrayOf("type", "address"),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) addresses += cursor.getInt(0) to cursor.getString(1)
            }
            assertEquals(recipients.toSet(), addresses.map { it.second }.toSet())
            assertTrue(addresses.all { it.first == 151 })

            val parts = mutableListOf<Triple<String, String?, Any?>>()
            context.contentResolver.query(
                android.net.Uri.parse("content://mms/$id/part"),
                arrayOf("_id", "ct", "text", "name"),
                null,
                null,
                "seq ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val partUri = android.net.Uri.parse("content://mms/part/${cursor.getLong(0)}")
                    val body = if (cursor.getString(1) == "text/plain") cursor.getString(2)
                    else context.contentResolver.openInputStream(partUri)?.use { it.readBytes() }
                    parts += Triple(cursor.getString(1), cursor.getString(3), body)
                }
            }
            assertEquals("text/plain", parts[0].first)
            assertEquals("Hello group", parts[0].third)
            assertEquals("image/png", parts[1].first)
            assertEquals("photo.png", parts[1].second)
            assertTrue((parts[1].third as ByteArray).contentEquals(image))

            store.markFailed(id, 3)
            context.contentResolver.query(
                uri,
                arrayOf("msg_box", "resp_st"),
                null,
                null,
                null,
            )?.use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(5, cursor.getInt(0))
                assertEquals(3, cursor.getInt(1))
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test fun markingSentMovesTheOutboxRowIntoSent() {
        assumeTrue(
            "PixelSMS must hold the SMS role",
            com.meamank.pixelsms.data.sms.DefaultSmsAppChecker.isDefault(context),
        )
        val store = TelephonyOutgoingMmsStore(context.contentResolver)
        val uri = store.insert(
            recipients = listOf("+12025550123"),
            body = "Sent later",
            attachments = emptyList(),
            subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId(),
            threadId = Telephony.Threads.getOrCreateThreadId(context, setOf("+12025550123")),
            messageSize = 64,
            sentAtMillis = System.currentTimeMillis(),
        )
        try {
            store.markSent(ContentUris.parseId(uri), System.currentTimeMillis())
            context.contentResolver.query(uri, arrayOf("msg_box", "date_sent"), null, null, null)?.use {
                assertTrue(it.moveToFirst())
                assertEquals(2, it.getInt(0))
                assertTrue(it.getLong(1) > 0)
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test fun threadPreviewFallsBackToTheMmsTextPart() = kotlinx.coroutines.runBlocking {
        assumeTrue(
            "PixelSMS must hold the SMS role",
            com.meamank.pixelsms.data.sms.DefaultSmsAppChecker.isDefault(context),
        )
        val recipient = "+12025550199"
        val store = TelephonyOutgoingMmsStore(context.contentResolver)
        val threadId = Telephony.Threads.getOrCreateThreadId(context, setOf(recipient))
        val uri = store.insert(
            recipients = listOf(recipient),
            body = "Preview from an MMS",
            attachments = emptyList(),
            subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId(),
            threadId = threadId,
            messageSize = 256,
            sentAtMillis = System.currentTimeMillis(),
        )
        try {
            val thread = com.meamank.pixelsms.data.messages.TelephonyMessageRepository(context)
                .thread(threadId)
            assertEquals("Preview from an MMS", thread?.snippet)
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }

    @Test fun plainTextMmsNeedsNoAttachmentPart() {
        assumeTrue(
            "PixelSMS must hold the SMS role",
            com.meamank.pixelsms.data.sms.DefaultSmsAppChecker.isDefault(context),
        )
        val store = TelephonyOutgoingMmsStore(context.contentResolver)
        val uri = store.insert(
            recipients = listOf("+12025550123"),
            body = "Group text",
            attachments = emptyList(),
            subscriptionId = SubscriptionManager.getDefaultSmsSubscriptionId(),
            threadId = Telephony.Threads.getOrCreateThreadId(context, setOf("+12025550123")),
            messageSize = 128,
            sentAtMillis = System.currentTimeMillis(),
        )
        try {
            context.contentResolver.query(uri, arrayOf("text_only"), null, null, null)?.use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            val parts = context.contentResolver.query(
                android.net.Uri.parse("content://mms/${ContentUris.parseId(uri)}/part"),
                arrayOf("ct"),
                null,
                null,
                null,
            )
            assertNotNull(parts)
            parts!!.use {
                assertEquals(1, it.count)
                assertTrue(it.moveToFirst())
                assertEquals("text/plain", it.getString(0))
            }
        } finally {
            context.contentResolver.delete(uri, null, null)
        }
    }
}
