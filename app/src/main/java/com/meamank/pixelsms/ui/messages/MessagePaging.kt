package com.meamank.pixelsms.ui.messages

import com.meamank.pixelsms.data.messages.MessagePage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MessageLoadError { ACCESS, LOAD }
data class MessagePageState<T, K>(
    val items: List<T> = emptyList(), val initialLoading: Boolean = true,
    val refreshing: Boolean = false, val loadingMore: Boolean = false,
    val next: K? = null, val error: MessageLoadError? = null
)

/** Cancels stale reads and replaces the loaded window on provider changes, never appending it. */
internal class MessagePaging<T, K>(
    private val scope: CoroutineScope,
    private val pageSize: Int,
    private val identity: (T) -> Any,
    private val fetch: suspend (K?) -> MessagePage<T, K>,
    private val onLoaded: (List<T>) -> Unit = {}
) {
    private val mutable = MutableStateFlow(MessagePageState<T, K>())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0
    private var failedMore = false
    private var lastLoaded: MessagePageState<T, K>? = null

    fun refresh() {
        job?.cancel()
        val current = ++generation
        val target = maxOf(pageSize, mutable.value.items.size)
        failedMore = false
        mutable.value = mutable.value.copy(initialLoading = mutable.value.items.isEmpty(),
            refreshing = mutable.value.items.isNotEmpty(), loadingMore = false, error = null)
        job = scope.launch {
            try {
                val loaded = linkedMapOf<Any, T>()
                var next: K? = null
                do {
                    val page = fetch(next)
                    ensureActive()
                    page.items.forEach { loaded[identity(it)] = it }
                    if (page.next != null && page.next == next) throw java.io.IOException("Paging cursor did not advance")
                    next = page.next
                } while (loaded.size < target && next != null)
                if (current == generation) {
                    val items = loaded.values.toList()
                    mutable.value = MessagePageState(items = items, initialLoading = false, next = next)
                    lastLoaded = mutable.value
                    onLoaded(items)
                }
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { if (current == generation) fail(exception) }
        }
    }

    fun loadMore() {
        val before = mutable.value.next ?: return
        if (job?.isActive == true || mutable.value.loadingMore || mutable.value.refreshing) return
        val current = ++generation
        failedMore = true
        mutable.value = mutable.value.copy(loadingMore = true, error = null)
        job = scope.launch {
            try {
                val page = fetch(before)
                ensureActive()
                if (page.next == before) throw java.io.IOException("Paging cursor did not advance")
                if (current == generation) {
                    val items = (mutable.value.items + page.items).distinctBy(identity)
                    mutable.value = mutable.value.copy(items = items, loadingMore = false, next = page.next, error = null)
                    lastLoaded = mutable.value
                    onLoaded(items)
                }
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { if (current == generation) fail(exception) }
        }
    }

    fun retry() { if (failedMore && mutable.value.next != null) loadMore() else refresh() }
    fun cancel() {
        ++generation; job?.cancel(); job = null
        mutable.value = mutable.value.copy(initialLoading = false, refreshing = false, loadingMore = false)
    }
    fun clear() { cancel(); lastLoaded = null; mutable.value = MessagePageState() }
    fun pauseReadOnly() {
        cancel()
        val snapshot = lastLoaded ?: mutable.value
        mutable.value = snapshot.copy(initialLoading = false, refreshing = false, loadingMore = false, next = null, error = null)
    }
    fun accessFailure(exception: Exception) {
        if (exception is SecurityException) cancel()
        fail(exception)
    }
    fun fail(exception: Exception) {
        val denied = exception is SecurityException
        mutable.value = mutable.value.copy(items = if (denied) emptyList() else mutable.value.items,
            next = if (denied) null else mutable.value.next, initialLoading = false,
            refreshing = false, loadingMore = false, error = if (denied) MessageLoadError.ACCESS else MessageLoadError.LOAD)
    }
}
