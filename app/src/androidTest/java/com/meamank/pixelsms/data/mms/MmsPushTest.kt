package com.meamank.pixelsms.data.mms

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telephony.SubscriptionManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

/** Synthetic envelopes only: no carrier downloads, SMS sends or provider writes. */
@RunWith(AndroidJUnit4::class)
class MmsPushTest {
    @Test
    @Suppress("DEPRECATION")
    fun receiverIsProtectedAndEnabledForCompletedMmsPipeline() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getReceiverInfo(
            ComponentName(context, MmsDeliverReceiver::class.java),
            PackageManager.MATCH_DISABLED_COMPONENTS
        )
        assertTrue(info.enabled)
        assertTrue(info.exported)
        assertEquals("android.permission.BROADCAST_WAP_PUSH", info.permission)
    }

    @Test
    fun acceptsEnvelopeAndCopiesMutablePayload() {
        val original = byteArrayOf(1, 2, 3)
        val intent = request().putExtra("data", original).putExtra("subscription", 7L)
        val push = requireNotNull(MmsPushParser.parse(intent, 1234))
        original[0] = 9
        assertArrayEquals(byteArrayOf(1, 2, 3), push.data)
        assertEquals(7, push.subscriptionId)
        assertEquals(1234L, push.receivedTimestampMillis)
    }

    @Test
    fun rejectsWrongActionOrMimeAndMissingOrMalformedFields() {
        assertNull(parse(request().setAction(Telephony.Sms.Intents.WAP_PUSH_RECEIVED_ACTION)))
        assertNull(parse(request().setType("text/plain")))
        for (key in listOf("transactionId", "pduType", "header", "data")) {
            assertNull(parse(request().apply { removeExtra(key) }))
        }
        assertNull(parse(request().putExtra("transactionId", "1")))
        assertNull(parse(request().putExtra("transactionId", 256)))
        assertNull(parse(request().putExtra("data", byteArrayOf())))
        assertNull(parse(request().putExtra("header", "not bytes")))
    }

    @Test
    fun rejectsOversizedPayloadAndInvalidReceiptTime() {
        assertNull(parse(request().putExtra("data", ByteArray(MmsPush.MAX_DATA_BYTES + 1))))
        assertNull(parse(request().putExtra("header", ByteArray(MmsPush.MAX_HEADER_BYTES + 1))))
        assertNull(MmsPushParser.parse(request(), -1))
    }

    @Test
    fun preservesMissingSimAndRejectsAmbiguousOrMalformedSim() {
        assertEquals(-1, requireNotNull(parse(request())).subscriptionId)
        assertEquals(-1, requireNotNull(parse(request().putExtra("subscription", -1L))).subscriptionId)
        assertEquals(3, requireNotNull(parse(request().putExtra("subscription", 3))).subscriptionId)
        assertNull(parse(request().putExtra("subscription", "3")))
        assertNull(parse(request().putExtra("subscription", -2L)))
        assertNull(parse(request().putExtra("subscription", Long.MAX_VALUE)))
        assertNull(parse(request().putExtra("subscription", 3)
            .putExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, 4)))
    }

    @Test
    fun survivesStoreReconstructionWithoutLosingEnvelope() = withDirectory { directory ->
        val push = requireNotNull(parse(request().putExtra("subscription", 7)))
        val id = MmsPushStore(directory).enqueue(push)
        val reconstructed = MmsPushStore(directory)
        assertEquals(listOf(id), reconstructed.pendingIds())
        val restored = requireNotNull(reconstructed.read(id))
        assertArrayEquals(push.data, restored.data)
        assertArrayEquals(push.header, restored.header)
        assertEquals(push.transactionId, restored.transactionId)
        assertEquals(push.pduType, restored.pduType)
        assertEquals(push.subscriptionId, restored.subscriptionId)
        assertEquals(push.receivedTimestampMillis, restored.receivedTimestampMillis)
    }

    @Test
    fun redeliveryIsDeduplicatedButSamePayloadOnDifferentSimsIsSeparate() = withDirectory { directory ->
        val store = MmsPushStore(directory)
        val first = requireNotNull(parse(request().putExtra("subscription", 1)))
        val id = store.enqueue(first)
        assertEquals(id, store.enqueue(first.copy(transactionId = 8, receivedTimestampMillis = 2000)))
        assertEquals(first.receivedTimestampMillis, requireNotNull(store.read(id)).receivedTimestampMillis)
        assertNotEquals(id, store.enqueue(first.copy(subscriptionId = 2)))
        assertEquals(2, store.pendingIds().size)
        store.remove(id)
        assertNull(store.read(id))
        assertEquals(1, store.pendingIds().size)
    }

    @Test
    fun recoversAtomicBackupAndRejectsTruncatedRecordWithoutDeletingIt() = withDirectory { directory ->
        val store = MmsPushStore(directory)
        val id = store.enqueue(requireNotNull(parse(request())))
        val base = File(directory, "$id.push")
        val backup = File(directory, "$id.push.bak")
        assertTrue(base.renameTo(backup))
        assertEquals(listOf(id), store.pendingIds())
        assertNotNull(store.read(id))
        assertTrue(base.exists())
        base.writeBytes(byteArrayOf(0))
        assertThrows(IOException::class.java) { store.read(id) }
        assertThrows(IOException::class.java) { store.enqueue(requireNotNull(parse(request()))) }
        assertTrue(base.exists())
    }

    @Test
    fun rejectsPathTraversalAndInvalidDirectWrites() = withDirectory { directory ->
        val store = MmsPushStore(directory)
        assertThrows(IllegalArgumentException::class.java) { store.read("../other") }
        assertThrows(IllegalArgumentException::class.java) { store.remove("../other") }
        assertThrows(IllegalArgumentException::class.java) {
            store.enqueue(requireNotNull(parse(request())).copy(data = byteArrayOf()))
        }
        assertTrue(store.pendingIds().isEmpty())
    }

    private fun parse(intent: Intent) = MmsPushParser.parse(intent, 1000)

    private fun request() = Intent(Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION)
        .setType(MmsPush.MIME_TYPE)
        .putExtra("transactionId", 1)
        .putExtra("pduType", 6)
        .putExtra("header", byteArrayOf(42))
        .putExtra("data", byteArrayOf(1, 2, 3))

    private fun withDirectory(block: (File) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "mms-test-${UUID.randomUUID()}")
        try { block(directory) } finally { directory.deleteRecursively() }
    }
}
