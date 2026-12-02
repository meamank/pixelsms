package com.meamank.pixelsms.data.sms

import android.app.Activity
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** All provider writes and radio submissions are fakes. No SMS leaves the device. */
@RunWith(AndroidJUnit4::class)
class SmsSenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var directory: File
    private lateinit var attempts: SmsSendAttemptStore
    private lateinit var outbox: FakeOutbox
    private lateinit var transport: FakeTransport
    private var access = SmsAccessState(true, true, true, true)

    @Before
    fun setUp() {
        directory = File(context.cacheDir, "send-test-${UUID.randomUUID()}")
        attempts = SmsSendAttemptStore(directory)
        outbox = FakeOutbox()
        transport = FakeTransport()
    }

    @After
    fun tearDown() {
        transport.sentIntents.forEach { it.cancel() }
        transport.deliveryIntents.forEach { it.cancel() }
        directory.deleteRecursively()
    }

    @Test
    fun deniedAccessDoesNotInsertOrSubmit() {
        access = SmsAccessState(false, false, false, false)
        assertThrows(SecurityException::class.java) {
            runBlocking { sender().sendMessage(ADDRESS, BODY, 1) }
        }
        assertEquals(0, outbox.insertCount)
        assertEquals(0, transport.submitCount)
    }

    @Test
    fun invalidSimAndMultipleRecipientsAreRejectedBeforeStorage() {
        for (subscriptionId in listOf(-1, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { sender().sendMessage(ADDRESS, BODY, subscriptionId) }
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { sender().sendMessage("$ADDRESS,+12025550124", BODY, 1) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { sender().sendMessage(ADDRESS, "   ", 1) }
        }
        assertEquals(0, outbox.insertCount)
        assertEquals(0, transport.submitCount)
    }

    @Test
    fun singlePartStaysInOutboxUntilSuccessfulCallback() = runBlocking {
        val sender = sender()
        assertEquals(Uri.parse("content://sms/101"), sender.sendMessage(ADDRESS, BODY, 7))
        assertEquals(SmsMessageType.Outbox, outbox.type)
        assertEquals(7, transport.subscriptionId)
        assertEquals(ADDRESS, outbox.address)
        assertEquals(BODY, outbox.body)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            assertTrue(transport.sentIntents.single().isImmutable)
        }
        sender.handleSentResult(token(), 0, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Sent, outbox.type)
        assertTrue(attempts.all().isEmpty())
    }

    @Test
    fun multipartWaitsForEveryPartAndIgnoresDuplicates() = runBlocking {
        transport.parts = listOf("First", "Second", "Third")
        val sender = sender()
        sender.sendMessage(ADDRESS, BODY, 1)
        val token = token()
        assertEquals(1, outbox.insertCount)
        assertEquals(3, transport.sentIntents.size)

        sender.handleSentResult(token, 2, Activity.RESULT_OK)
        sender.handleSentResult(token, 0, Activity.RESULT_OK)
        sender.handleSentResult(token, 0, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Outbox, outbox.type)
        sender.handleSentResult(token, 1, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Sent, outbox.type)
        sender.handleSentResult(token, 1, SmsManager.RESULT_ERROR_RADIO_OFF)
        assertEquals(SmsMessageType.Sent, outbox.type)
    }

    @Test
    fun failedPartCannotBeOverwrittenByLaterSuccesses() = runBlocking {
        transport.parts = listOf("First", "Second", "Third")
        val sender = sender()
        sender.sendMessage(ADDRESS, BODY, 1)
        val token = token()
        sender.handleSentResult(token, 1, SmsManager.RESULT_ERROR_RADIO_OFF)
        assertEquals(SmsMessageType.Failed, outbox.type)
        sender.handleSentResult(token, 0, Activity.RESULT_OK)
        sender.handleSentResult(token, 2, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Failed, outbox.type)
        assertEquals(SmsManager.RESULT_ERROR_RADIO_OFF, outbox.errorCode)
        assertTrue(attempts.all().isEmpty())
    }

    @Test
    fun receiptsSurviveReconstructionWithoutStoringMessageContent() = runBlocking {
        transport.parts = listOf("First", "Second")
        sender().sendMessage(ADDRESS, BODY, 1)
        val token = token()
        sender().handleSentResult(token, 0, Activity.RESULT_OK)

        val receipt = directory.listFiles()!!.single { it.extension == "json" }.readText()
        assertFalse(receipt.contains(ADDRESS))
        assertFalse(receipt.contains(BODY))

        val restoredStore = SmsSendAttemptStore(directory)
        sender(restoredStore).handleSentResult(token, 1, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Sent, outbox.type)
        assertTrue(restoredStore.all().isEmpty())
    }

    @Test
    fun roleLossKeepsReceiptForReconciliationWithoutResending() = runBlocking {
        val sender = sender()
        sender.sendMessage(ADDRESS, BODY, 1)
        val token = token()
        access = SmsAccessState(false, true, true, true)
        try {
            sender.handleSentResult(token, 0, Activity.RESULT_OK)
            fail("Expected SMS role check to fail")
        } catch (_: SecurityException) {
            assertTrue(attempts.all().single().isComplete)
            assertEquals(SmsMessageType.Outbox, outbox.type)
        }

        access = SmsAccessState(true, true, true, true)
        sender.reconcileSendResults()
        assertEquals(SmsMessageType.Sent, outbox.type)
        assertEquals(1, transport.submitCount)
    }

    @Test
    fun synchronousTransportFailureMarksOutboxFailed() {
        transport.failSubmission = true
        assertThrows(IllegalStateException::class.java) {
            runBlocking { sender().sendMessage(ADDRESS, BODY, 1) }
        }
        assertEquals(SmsMessageType.Failed, outbox.type)
        assertTrue(attempts.all().isEmpty())
    }

    @Test
    fun invalidCallbackIdentityCannotChangeMessageState() = runBlocking {
        val sender = sender()
        sender.sendMessage(ADDRESS, BODY, 1)
        sender.handleSentResult("../../not-an-attempt", 0, Activity.RESULT_OK)
        sender.handleSentResult(token(), 99, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Outbox, outbox.type)
        assertTrue(attempts.all().single().partResults.isEmpty())
    }

    @Test fun multipartDeliveryNeedsConfirmedReportsForEveryPartAndSurvivesRoleLoss() = runBlocking {
        transport.parts = listOf("first", "second"); transport.reports = true
        val sender = sender(); sender.sendMessage(ADDRESS, BODY, 1)
        val token = token()
        assertEquals(2, transport.deliveryIntents.size)
        if (Build.VERSION.SDK_INT >= 31) assertFalse(transport.deliveryIntents.first().isImmutable)
        sender.handleDeliveryResult(token, 0, 0) // May arrive before the sent callbacks.
        sender.handleSentResult(token, 0, Activity.RESULT_OK)
        sender.handleSentResult(token, 1, Activity.RESULT_OK)
        assertEquals(SmsMessageType.Sent, outbox.type)
        assertEquals(32, outbox.deliveryStatus)
        access = SmsAccessState(false, true, true, true)
        assertThrows(SecurityException::class.java) { runBlocking { sender.handleDeliveryResult(token, 1, 0) } }
        assertTrue(attempts.all().single().deliveryComplete)
        access = SmsAccessState(true, true, true, true)
        sender.reconcileSendResults()
        assertEquals(0, outbox.deliveryStatus)
        assertTrue(attempts.all().isEmpty())
        assertEquals(1, transport.submitCount)
    }

    @Test fun pendingAndFailedDeliveryCannotBePresentedAsDelivered() = runBlocking {
        transport.reports = true
        val sender = sender(); sender.sendMessage(ADDRESS, BODY, 1); val token = token()
        sender.handleSentResult(token, 0, Activity.RESULT_OK)
        sender.handleDeliveryResult(token, 0, 32)
        assertEquals(32, outbox.deliveryStatus)
        sender.handleDeliveryResult(token, 0, 64)
        assertEquals(64, outbox.deliveryStatus)
        assertTrue(attempts.all().isEmpty())
        sender.handleDeliveryResult(token, 0, 0)
        assertEquals(64, outbox.deliveryStatus)
    }

    private fun sender(store: SmsSendAttemptStore = attempts) = SmsSender(
        context, outbox, transport, store, { access }
    )

    private fun token() = attempts.all().single().token

    private class FakeOutbox : OutgoingSmsStore {
        var deliveryStatus = -1
        override fun markDeliveryPending(messageId: Long) { if (deliveryStatus == -1) deliveryStatus = 32 }
        override fun markDelivery(messageId: Long, status: Int) { if (type == SmsMessageType.Sent) deliveryStatus = status }
        var insertCount = 0
        var type = SmsMessageType.Outbox
        var errorCode = 0
        var address = ""
        var body = ""

        override fun insertOutbox(address: String, body: String, subscriptionId: Int): Uri {
            insertCount++
            this.address = address
            this.body = body
            type = SmsMessageType.Outbox
            return Uri.parse("content://sms/101")
        }

        override fun markSent(messageId: Long) {
            if (type == SmsMessageType.Outbox) type = SmsMessageType.Sent
        }

        override fun markFailed(messageId: Long, errorCode: Int) {
            if (type == SmsMessageType.Outbox) {
                type = SmsMessageType.Failed
                this.errorCode = errorCode
            }
        }
    }

    private class FakeTransport : SmsTransport {
        var reports = false
        override val supportsDeliveryReports get() = reports
        var deliveryIntents = emptyList<PendingIntent>()
        override fun submit(address: String, parts: List<String>, subscriptionId: Int,
            sentIntents: List<PendingIntent>, deliveryIntents: List<PendingIntent>) {
            this.deliveryIntents = deliveryIntents
            submit(address, parts, subscriptionId, sentIntents)
        }
        var parts = listOf(BODY)
        var submitCount = 0
        var subscriptionId = -1
        var sentIntents = emptyList<PendingIntent>()
        var failSubmission = false

        override fun divideMessage(body: String, subscriptionId: Int) = parts

        override fun submit(
            address: String,
            parts: List<String>,
            subscriptionId: Int,
            sentIntents: List<PendingIntent>
        ) {
            submitCount++
            this.subscriptionId = subscriptionId
            this.sentIntents = sentIntents
            check(!failSubmission) { "Synthetic transport failure" }
        }
    }

    private companion object {
        const val ADDRESS = "+12025550123"
        const val BODY = "Synthetic SMS transport test"
    }
}
