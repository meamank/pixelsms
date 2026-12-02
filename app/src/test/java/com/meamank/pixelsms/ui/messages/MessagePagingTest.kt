package com.meamank.pixelsms.ui.messages

import com.meamank.pixelsms.data.messages.MessagePage
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class MessagePagingTest {
    @Test fun loadsPagesAndDeduplicatesBoundaryItems() = withScope { scope ->
        val paging = MessagePaging(scope, 2, { it: Int -> it }, { key: Int? ->
            if (key == null) MessagePage(listOf(4, 3), 3) else MessagePage(listOf(3, 2), null)
        })
        paging.refresh(); paging.loadMore()
        assertEquals(listOf(4, 3, 2), paging.state.value.items)
        assertNull(paging.state.value.next)
    }

    @Test fun refreshReplacesWholeLoadedWindowAndRemovesDeletedItems() = withScope { scope ->
        var updated = false
        val paging = MessagePaging(scope, 2, { it: Int -> it }, { key: Int? ->
            if (!updated) {
                if (key == null) MessagePage(listOf(4, 3), 3) else MessagePage(listOf(2, 1), null)
            } else {
                if (key == null) MessagePage(listOf(5, 4), 4) else MessagePage(listOf(1), null)
            }
        })
        paging.refresh(); paging.loadMore(); updated = true; paging.refresh()
        assertEquals(listOf(5, 4, 1), paging.state.value.items)
    }

    @Test fun cancelledSlowReadCannotOverwriteNewerRefresh() = withScope { scope ->
        val old = CompletableDeferred<Unit>()
        var calls = 0
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? ->
            if (++calls == 1) withContext(NonCancellable) { old.await(); MessagePage(listOf(1), null) }
            else MessagePage(listOf(2), null)
        })
        paging.refresh(); paging.refresh(); old.complete(Unit)
        assertEquals(listOf(2), paging.state.value.items)
    }

    @Test fun moreFailurePreservesRowsAndRetriesSameCursor() = withScope { scope ->
        var failed = false
        val requested = mutableListOf<Int?>()
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { key: Int? ->
            requested += key
            if (key == null) MessagePage(listOf(2), 2)
            else if (!failed) { failed = true; throw IOException() }
            else MessagePage(listOf(1), null)
        })
        paging.refresh(); paging.loadMore()
        assertEquals(listOf(2), paging.state.value.items)
        assertEquals(MessageLoadError.LOAD, paging.state.value.error)
        paging.retry()
        assertEquals(listOf(null, 2, 2), requested)
        assertEquals(listOf(2, 1), paging.state.value.items)
    }

    @Test fun permissionLossClearsLoadedMessagesAndStopsInFlightRead() = withScope { scope ->
        var denied = false
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? ->
            if (denied) throw SecurityException() else MessagePage(listOf(9), null)
        })
        paging.refresh(); denied = true; paging.refresh()
        assertTrue(paging.state.value.items.isEmpty())
        assertEquals(MessageLoadError.ACCESS, paging.state.value.error)
    }

    @Test fun stoppingOrClearingCannotPublishAStaleRead() = withScope { scope ->
        val pending = CompletableDeferred<Unit>()
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? ->
            withContext(NonCancellable) { pending.await(); MessagePage(listOf(1), null) }
        })
        paging.refresh(); paging.clear(); pending.complete(Unit)
        assertTrue(paging.state.value.items.isEmpty())
    }

    @Test fun repeatedCursorBecomesAnErrorInsteadOfLooping() = withScope { scope ->
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? -> MessagePage(listOf(1), 1) })
        paging.refresh(); paging.loadMore()
        assertEquals(MessageLoadError.LOAD, paging.state.value.error)
    }

    @Test fun readOnlyPauseRestoresLoadedSnapshotAfterAccessFailure() = withScope { scope ->
        var queries = 0
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? ->
            queries++; MessagePage(listOf(8), 8)
        })
        paging.refresh()
        paging.accessFailure(SecurityException())
        assertTrue(paging.state.value.items.isEmpty())
        paging.pauseReadOnly()
        assertEquals(listOf(8), paging.state.value.items)
        assertNull(paging.state.value.next)
        assertNull(paging.state.value.error)
        assertFalse(paging.state.value.initialLoading)
        assertEquals(1, queries)
    }

    @Test fun explicitClearDropsSessionSnapshot() = withScope { scope ->
        val paging = MessagePaging(scope, 1, { it: Int -> it }, { _: Int? -> MessagePage(listOf(8), null) })
        paging.refresh(); paging.clear(); paging.pauseReadOnly()
        assertTrue(paging.state.value.items.isEmpty())
    }

    private fun withScope(block: (CoroutineScope) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try { block(scope) } finally { scope.cancel() }
    }
}
