package com.meamank.pixelsms.ui.messages

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.data.messages.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagingCompletionTest {
    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun idle() = InstrumentationRegistry.getInstrumentation().waitForIdleSync()

    @Test fun duplicateSendTapsAndUnconsumedSubmissionCannotSubmitTwice() {
        val store = ViewModelStore()
        val result = CompletableDeferred<Uri>()
        var calls = 0
        lateinit var sender: SmsSendViewModel
        try {
            main {
                sender = SmsSendViewModel { request ->
                    assertEquals(7, request.subscriptionId); calls++; result.await()
                }
                store.put("send", sender)
                sender.send(listOf("+12025550123"), "Test", subscriptionId = 7)
                sender.send(listOf("+12025550123"), "Test", subscriptionId = 7)
            }
            idle(); assertEquals(1, calls); assertTrue(sender.state.value.sending)
            result.complete(Uri.parse("content://sms/77")); idle()
            main { sender.send(listOf("+12025550123"), "Test", subscriptionId = 7) }
            assertEquals(1, calls)
            assertEquals("Test", sender.state.value.submitted?.body)
        } finally { main { store.clear() } }
    }

    @Test fun invalidRecipientMissingSimAndAccessLossNeverTriggerResubmission() {
        val store = ViewModelStore()
        var calls = 0
        lateinit var sender: SmsSendViewModel
        try {
            main {
                sender = SmsSendViewModel { _ -> calls++; throw SecurityException() }
                store.put("send", sender)
                sender.send(listOf("BANK"), "Test", subscriptionId = 7)
                sender.send(listOf("12025550123"), "Test", subscriptionId = -1)
            }
            assertEquals(0, calls)
            main { sender.send(listOf("12025550123"), "Test", subscriptionId = 7) }; idle()
            assertEquals(1, calls); assertNotNull(sender.state.value.error)
            idle(); assertEquals(1, calls)
        } finally { main { store.clear() } }
    }

    @Test fun attachmentsAndGroupsSubmitOneMmsRequest() {
        val requests = mutableListOf<SendRequest>()
        lateinit var sender: SmsSendViewModel
        val store = ViewModelStore()
        try {
            main {
                sender = SmsSendViewModel { request ->
                    requests += request
                    Uri.parse("content://mms/42")
                }
                store.put("mms", sender)
                sender.send(
                    recipients = listOf("+12025550123", "+12025550124"),
                    body = "Group photo",
                    attachments = listOf(
                        com.meamank.pixelsms.data.messages.OutgoingAttachment(
                            Uri.parse("content://media/1"), "image/jpeg", "photo.jpg",
                        ),
                    ),
                    subscriptionId = 7,
                )
            }
            idle()
            assertEquals(1, requests.size)
            assertEquals(2, requests.single().recipients.size)
            assertEquals(1, requests.single().attachments.size)
            assertEquals("Group photo", requests.single().body)
            assertEquals(1, sender.state.value.submitted?.attachmentCount)
        } finally {
            main { store.clear() }
        }
    }

    @Test fun blankBodyNeedsAnAttachmentAndInvalidGroupsAreRejected() {
        var calls = 0
        lateinit var sender: SmsSendViewModel
        val store = ViewModelStore()
        try {
            main {
                sender = SmsSendViewModel { _ -> calls++; Uri.parse("content://mms/1") }
                store.put("empty", sender)
                sender.send(listOf("+12025550123"), "", subscriptionId = 7)
                sender.send(listOf("BANK"), "Hello", subscriptionId = 7)
            }
            assertEquals(0, calls)
            assertNotNull(sender.state.value.error)
        } finally {
            main { store.clear() }
        }
    }

    @Test fun searchFindsOlderSmsAndMmsTextAndIsLiteralAndBounded() = runBlocking {
        val repository = FakeRepository()
        repository.history = mapOf(1L to listOf(
            stored(1, 1, "new message"), stored(2, 1, "old 50%_offer", MessageTransport.MMS)))
        val result = repository.searchMessages("50%_offer").last()
        assertEquals(1L, result.single().id)
        assertEquals("old 50%_offer", result.single().snippet)
        assertEquals(2, repository.historyQueries)
        assertTrue(repository.searchMessages("absent").last().isEmpty())
    }

    @Test fun unreadStopsReadWritesAndReadonlyDisallowsMutation() {
        val repository = FakeRepository()
        val store = ViewModelStore()
        lateinit var model: ConversationViewModel
        try {
            main { model = ConversationViewModel(repository); store.put("history", model); model.start(1) }
            idle()
            main { model.markUnread() }; idle()
            assertEquals(1, repository.unread)
            assertTrue(model.state.value.closeRequested)
            main { model.consumeClose(); model.pauseReadOnly(1, repository.rows.first()); model.deleteThread(); model.markUnread() }
            idle()
            assertEquals(1, repository.unread); assertEquals(0, repository.deleted)
        } finally { main { store.clear() } }
    }

    @Test fun messageLinksAcceptOnlyExactNumericSmsOrMmsUris() {
        assertTrue(TelephonyMessageRepository.isMessageUri(Uri.parse("content://sms/1")))
        assertTrue(TelephonyMessageRepository.isMessageUri(Uri.parse("content://mms/20")))
        for (uri in listOf("content://sms", "content://sms/1/2", "content://sms/-1", "content://mms/part/1",
            "content://sms/1?x=2", "content://sms/1#x", "https://sms/1", "content://other/1")) {
            assertFalse(uri, TelephonyMessageRepository.isMessageUri(Uri.parse(uri)))
        }
    }

    private fun stored(id: Long, thread: Long, body: String, transport: MessageTransport = MessageTransport.SMS) =
        StoredMessage(id, thread, transport, body, 1000 - id, true, false, MessageDelivery.RECEIVED)
    private inner class FakeRepository : MessageRepository {
        val rows = listOf(StoredThread(1, listOf("BANK"), "Latest", 1000, false, false))
        var history = emptyMap<Long, List<StoredMessage>>()
        var historyQueries = 0; var unread = 0; var deleted = 0
        override val changes = flow { emit(Unit); awaitCancellation() }
        override suspend fun threads(before: ThreadKey?, pageSize: Int) = MessagePage<StoredThread, ThreadKey>(rows, null)
        override suspend fun thread(id: Long) = rows.firstOrNull { it.id == id }
        override suspend fun messages(threadId: Long, before: MessageKey?, pageSize: Int): MessagePage<StoredMessage, MessageKey> {
            historyQueries++
            val all = history[threadId].orEmpty()
            val start = if (before == null) 0 else all.indexOfFirst { it.key == before } + 1
            val page = all.drop(start).take(1)
            return MessagePage(page, page.lastOrNull()?.key?.takeIf { start + page.size < all.size })
        }
        override suspend fun markRead(threadId: Long, messages: List<StoredMessage>) {}
        override suspend fun markUnread(threadId: Long) { unread++ }
        override suspend fun deleteThread(threadId: Long) { deleted++ }
    }
}
