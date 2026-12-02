package com.meamank.pixelsms.ui.messages

import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.data.messages.*
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadOnlyViewModelTest {
    @Test fun pausingInboxStopsObservationAndPreservesRowsWithoutMoreQueries() {
        val repository = FakeRepository()
        val store = ViewModelStore()
        lateinit var model: MessagesViewModel
        try {
            main {
                model = MessagesViewModel(repository); store.put("inbox", model); model.start()
            }
            idle()
            val queries = repository.queries
            main { model.pauseReadOnly(); model.loadMore(); model.retry() }
            idle()
            assertEquals(queries, repository.queries)
            assertEquals(1, repository.stopped)
            assertEquals(77L, model.state.value.items.single().id)
            assertNull(model.state.value.next)
            main { model.start() }; idle()
            assertTrue(repository.queries > queries)
        } finally { main { store.clear() } }
    }

    @Test fun uncachedReadOnlyConversationDoesNotQueryOrMarkMessagesRead() {
        val repository = FakeRepository()
        val store = ViewModelStore()
        lateinit var model: ConversationViewModel
        try {
            main {
                model = ConversationViewModel(repository); store.put("history", model)
                model.pauseReadOnly(77, repository.thread); model.loadOlder(); model.retry()
            }
            idle()
            assertEquals(0, repository.queries)
            assertEquals(0, repository.readUpdates)
            assertTrue(model.state.value.readOnly)
            assertFalse(model.state.value.page.initialLoading)
            assertEquals(77L, model.state.value.conversation?.id)
        } finally { main { store.clear() } }
    }

    private fun main(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    private fun idle() = InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    private class FakeRepository : MessageRepository {
        val thread = StoredThread(77, listOf("BANK-TEST"), "Loaded preview", 1000, false, false)
        var queries = 0; var readUpdates = 0; var stopped = 0
        override val changes = flow<Unit> {
            try { emit(Unit); awaitCancellation() } finally { stopped++ }
        }
        override suspend fun threads(before: ThreadKey?, pageSize: Int): MessagePage<StoredThread, ThreadKey> {
            queries++; return MessagePage(listOf(thread), null)
        }
        override suspend fun thread(id: Long): StoredThread? { queries++; return thread }
        override suspend fun messages(threadId: Long, before: MessageKey?, pageSize: Int): MessagePage<StoredMessage, MessageKey> {
            queries++; return MessagePage(emptyList(), null)
        }
        override suspend fun markRead(threadId: Long, messages: List<StoredMessage>) { readUpdates++ }
    }
}
