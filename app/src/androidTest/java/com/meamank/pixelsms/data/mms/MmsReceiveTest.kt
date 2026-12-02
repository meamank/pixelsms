package com.meamank.pixelsms.data.mms

import android.app.Activity
import android.content.ComponentName
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.mmslib.pdu.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.util.UUID

/** No real SmsManager calls or Telephony-provider mutations occur in this suite. */
@RunWith(AndroidJUnit4::class)
class MmsReceiveTest {
    @Test fun decodesNoticeWithStableRelativeExpiryAndRejectsUnsafeLocation() {
        val push = push()
        val decoded = MmsCodec.decode(push.data, push.receivedTimestampMillis) as NotificationInd
        val notice = MmsCodec.notice(push, decoded)
        assertEquals(MmsFixtures.SENDER, notice.sender)
        assertEquals(push.receivedTimestampMillis / 1000 + 3600, notice.expiresAtSeconds)
        val unsafe = push(data = MmsFixtures.notice(location = "file:///private/file"))
        assertThrows(IOException::class.java) {
            MmsCodec.notice(unsafe, MmsCodec.decode(unsafe.data, unsafe.receivedTimestampMillis) as NotificationInd)
        }
    }

    @Test fun decodesTextAndBinaryPartsAndComposesCarrierAcknowledgement() {
        val message = MmsCodec.decode(MmsFixtures.retrieved(), RECEIVED_AT) as RetrieveConf
        assertEquals(2, message.body.partsNum)
        assertEquals("Hello from MMS", message.body.getPart(0).data.toString(Charsets.UTF_8))
        assertArrayEquals(MmsFixtures.image, message.body.getPart(1).data)
        val push = push()
        val notice = MmsCodec.notice(push, MmsCodec.decode(push.data, RECEIVED_AT) as NotificationInd)
        val ack = MmsCodec.decode(MmsCodec.acknowledgement(context, notice), RECEIVED_AT) as NotifyRespInd
        assertArrayEquals(notice.transactionId, ack.transactionId)
        assertEquals(PduHeaders.STATUS_RETRIEVED, ack.status)
        assertEquals(PduHeaders.VALUE_NO, ack.reportAllowed)
    }

    @Test fun completesReceiveAndAcknowledgementAndRemovesTemporaryEnvelope() = withHarness { h ->
        assertTrue(h.processor().process(h.id))
        assertEquals(1, h.transport.downloads)
        h.completeTransfer()
        assertTrue(h.processor().process(h.id))
        assertEquals(1, h.inbox.commits)
        assertTrue(h.processor().process(h.id))
        assertEquals(1, h.transport.acks)
        h.completeTransfer()
        assertFalse(h.processor().process(h.id))
        assertNull(h.pushes.read(h.id))
        assertEquals(1, h.transport.downloads)
    }

    @Test fun reconstructedProcessorWaitsForReceiptInsteadOfSubmittingAgain() = withHarness { h ->
        h.processor().process(h.id)
        repeat(3) { assertTrue(h.processor().process(h.id)) }
        assertEquals(1, h.transport.downloads)
        h.completeTransfer()
        h.processor().process(h.id)
        assertEquals(1, h.inbox.commits)
    }

    @Test fun receiptsSurviveRoleLossAndProcessingResumesOnlyAfterAccessReturns() = withHarness { h ->
        h.processor().process(h.id)
        h.access = false
        h.completeTransfer()
        assertTrue(h.processor().process(h.id))
        assertEquals(0, h.inbox.commits)
        assertEquals(Activity.RESULT_OK, h.states.read(h.id).result)
        h.access = true
        h.processor().process(h.id)
        assertEquals(1, h.inbox.commits)
    }

    @Test fun lateOrDuplicateCallbacksCannotReplaceCurrentReceipt() = withHarness { h ->
        h.processor().process(h.id)
        val first = requireNotNull(h.states.read(h.id).token)
        assertTrue(h.states.recordResult(h.id, first, 1))
        assertFalse(h.states.recordResult(h.id, first, Activity.RESULT_OK))
        h.processor().process(h.id)
        h.processor().process(h.id)
        assertNotEquals(first, h.states.read(h.id).token)
        assertFalse(h.states.recordResult(h.id, first, Activity.RESULT_OK))
    }

    @Test fun interruptedProviderWriteRetriesTheSameRowAndPayload() = withHarness { h ->
        h.processor().process(h.id); h.completeTransfer()
        h.inbox.failNextCommit = true
        assertThrows(IOException::class.java) { h.processor().process(h.id) }
        assertNotNull(h.pushes.read(h.id))
        assertEquals(MmsPhase.DOWNLOADING, h.states.read(h.id).phase)
        h.processor().process(h.id)
        assertEquals(1, h.inbox.commits)
        assertEquals(1, h.transport.downloads)
    }

    @Test fun providerCommitBeforeProcessDeathDoesNotDownloadOrCommitAgain() = withHarness { h ->
        h.processor().process(h.id)
        h.inbox.retrieved = true // Provider commit succeeded just before state-file write was interrupted.
        h.processor().process(h.id)
        assertEquals(1, h.transport.downloads)
        assertEquals(0, h.inbox.commits)
        assertEquals(1, h.transport.acks)
    }

    @Test fun boundedDownloadFailuresRetainEnvelopeForExplicitRetry() = withHarness { h ->
        repeat(MmsReceiveProcessor.MAX_DOWNLOADS) {
            h.processor().process(h.id)
            h.completeTransfer(1)
            h.processor().process(h.id)
        }
        assertEquals(MmsPhase.FAILED, h.states.read(h.id).phase)
        assertNotNull(h.pushes.read(h.id))
        assertFalse(h.processor().process(h.id))
        assertEquals(MmsReceiveProcessor.MAX_DOWNLOADS, h.transport.downloads)
    }

    @Test fun timeoutRetiresOldTokenBeforeTryingAnotherTransfer() = withHarness { h ->
        h.processor().process(h.id)
        val token = requireNotNull(h.states.read(h.id).token)
        h.clock += MmsReceiveProcessor.TRANSFER_TIMEOUT + 1
        h.processor().process(h.id)
        assertTrue(token in h.transport.released)
        h.processor().process(h.id)
        assertEquals(2, h.transport.downloads)
        assertFalse(h.states.recordResult(h.id, token, Activity.RESULT_OK))
    }

    @Test fun expiredAndUnknownSimMessagesArePreservedWithoutNetworkRequests() {
        for (push in listOf(push(data = MmsFixtures.notice(relativeExpiry = 0)), push(subscriptionId = -1))) {
            withHarness(push) { h ->
                assertFalse(h.processor().process(h.id))
                assertEquals(0, h.transport.downloads)
                assertEquals(MmsPhase.FAILED, h.states.read(h.id).phase)
                assertNotNull(h.pushes.read(h.id))
            }
        }
    }

    @Test fun acknowledgementFailureNeverDownloadsOrOverwritesStoredMessageAgain() = withHarness { h ->
        h.processor().process(h.id); h.completeTransfer(); h.processor().process(h.id)
        repeat(MmsReceiveProcessor.MAX_ACKS) {
            h.processor().process(h.id); h.completeTransfer(1); h.processor().process(h.id)
        }
        assertFalse(h.processor().process(h.id))
        assertEquals(MmsPhase.FAILED, h.states.read(h.id).phase)
        assertEquals(1, h.transport.downloads)
        assertEquals(1, h.inbox.commits)
        assertEquals(0, h.inbox.markedFailed)
    }

    @Test fun blockedSenderIsDiscardedBeforeDownloadingOrNotifying() = withHarness { h ->
        h.blocked = true
        assertFalse(h.processor().process(h.id))
        assertEquals(0, h.transport.downloads)
        assertEquals(0, h.inbox.commits)
        assertNull(h.pushes.read(h.id))
    }

    @Test fun deliveryReportIsSavedWithoutDownloadingOrAcknowledging() =
        withHarness(push(data = MmsFixtures.report())) { h ->
            assertFalse(h.processor().process(h.id))
            assertEquals(1, h.inbox.reports)
            assertEquals(0, h.transport.downloads)
            assertEquals(0, h.transport.acks)
            assertNull(h.pushes.read(h.id))
        }

    @Test fun readReportIsDecodedAndStoredWithoutCarrierRequests() =
        withHarness(push(data = MmsFixtures.readReport())) { h ->
            assertTrue(MmsCodec.decode(MmsFixtures.readReport(), RECEIVED_AT) is ReadOrigInd)
            assertFalse(h.processor().process(h.id))
            assertEquals(1, h.inbox.reports)
            assertEquals(0, h.transport.downloads)
            assertEquals(0, h.transport.acks)
        }

    @Test fun retryActionIsImmutableAndReceiverIsPrivate() {
        val info = context.packageManager.getReceiverInfo(ComponentName(context, MmsRetryReceiver::class.java), 0)
        assertFalse(info.exported)
        val pending = MmsRetryReceiver.pendingIntent(context, "a".repeat(64))
        try { assertTrue(pending.isImmutable) } finally { pending.cancel() }
    }

    @Test fun corruptDownloadedBodyIsRetriedWithoutCommittingIt() = withHarness { h ->
        h.processor().process(h.id); h.completeTransfer()
        h.transport.body = byteArrayOf(0)
        assertTrue(h.processor().process(h.id))
        assertEquals(MmsPhase.NEW, h.states.read(h.id).phase)
        assertEquals(0, h.inbox.commits)
        assertNotNull(h.pushes.read(h.id))
    }

    @Test fun transferProviderIsPrivateAndRestrictsPathsAndModes() {
        val info = context.packageManager.getProviderInfo(ComponentName(context, MmsTransferProvider::class.java), 0)
        assertFalse(info.exported)
        assertTrue(info.grantUriPermissions)
        val token = UUID.randomUUID().toString()
        val file = MmsTransferProvider.transferFile(context, token)
        file.parentFile!!.mkdirs(); file.writeBytes(byteArrayOf(1, 2, 3))
        try {
            val uri = MmsTransferProvider.uri(context, token)
            assertArrayEquals(byteArrayOf(1, 2, 3), context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
            assertThrows(Exception::class.java) {
                context.contentResolver.openInputStream(uri.buildUpon().appendPath("other").build())
            }
            assertThrows(Exception::class.java) { context.contentResolver.openFileDescriptor(uri, "rw") }
        } finally { file.delete() }
    }

    @Test(timeout = 5000) fun malformedPdusFailWithoutUnboundedAllocationOrLoops() {
        val random = java.util.Random(123)
        repeat(250) {
            val bytes = ByteArray(random.nextInt(128) + 1).also(random::nextBytes)
            try { MmsCodec.decode(bytes, RECEIVED_AT) } catch (_: IOException) { }
        }
        assertThrows(IOException::class.java) { MmsCodec.decode(byteArrayOf(), RECEIVED_AT) }
    }

    private fun withHarness(push: MmsPush = push(), block: (Harness) -> Unit) {
        val h = Harness(push)
        try { block(h) } finally { h.states.remove(h.id); h.directory.deleteRecursively() }
    }

    private class Harness(push: MmsPush) {
        val directory = File(context.cacheDir, "mms-flow-test-${UUID.randomUUID()}")
        val pushes = MmsPushStore(directory)
        val id = pushes.enqueue(push)
        val states = MmsReceiveStateStore(context)
        val inbox = FakeInbox()
        val transport = FakeTransport()
        var access = true
        var blocked = false
        var clock = RECEIVED_AT
        fun processor() = MmsReceiveProcessor(
            pushes, states, inbox, transport, { access }, { _, _, _, _ -> }, { clock }, { blocked },
        )
        fun completeTransfer(result: Int = Activity.RESULT_OK) {
            assertTrue(states.recordResult(id, requireNotNull(states.read(id).token), result))
        }
    }

    private class FakeInbox : MmsInboxStore {
        var retrieved = false; var commits = 0; var reports = 0; var markedFailed = 0; var failNextCommit = false
        override fun ensureNotification(notice: MmsNotice) = Uri.parse("content://mms/900000099")
        override fun isRetrieved(uri: Uri) = retrieved
        override fun saveRetrieved(uri: Uri, notice: MmsNotice, message: RetrieveConf) {
            if (failNextCommit) { failNextCommit = false; throw IOException("Synthetic interruption") }
            assertEquals(2, message.body.partsNum)
            commits++; retrieved = true
        }
        override fun markDownloadFailed(uri: Uri) { markedFailed++ }
        override fun saveReport(pdu: GenericPdu, subscriptionId: Int) { reports++ }
    }
    private class FakeTransport : MmsTransport {
        var downloads = 0; var acks = 0; val released = mutableListOf<String>()
        var body = MmsFixtures.retrieved()
        override fun download(id: String, token: String, notice: MmsNotice) { downloads++ }
        override fun acknowledge(id: String, token: String, notice: MmsNotice) { acks++ }
        override fun readDownload(token: String) = body
        override fun release(token: String) { released += token }
    }
    companion object {
        private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
        private const val RECEIVED_AT = 1700000000000L
        private fun push(data: ByteArray = MmsFixtures.notice(UUID.randomUUID().toString()), subscriptionId: Int = 7) =
            MmsPush(1, 6, byteArrayOf(), data, subscriptionId, RECEIVED_AT)
    }
}
