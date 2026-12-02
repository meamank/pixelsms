package com.meamank.pixelsms.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meamank.pixelsms.data.messages.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class ConversationUiState(
    val page: MessagePageState<StoredMessage, MessageKey> = MessagePageState(),
    val conversation: StoredThread? = null, val headerLoading: Boolean = true,
    val headerError: MessageLoadError? = null, val notFound: Boolean = false, val threadId: Long? = null,
    val readOnly: Boolean = false, val actionBusy: Boolean = false, val actionError: String? = null, val closeRequested: Boolean = false
)

internal class ConversationViewModel(private val repository: MessageRepository) : ViewModel() {
    private data class Header(val thread: StoredThread? = null, val loading: Boolean = true,
        val error: MessageLoadError? = null, val notFound: Boolean = false, val readOnly: Boolean = false)
    private var threadId: Long? = null
    private var active = false
    private var observer: Job? = null
    private var headerJob: Job? = null
    private var readJob: Job? = null
    private val header = MutableStateFlow(Header())
    private data class Action(val busy: Boolean = false, val error: String? = null, val close: Boolean = false)
    private val action = MutableStateFlow(Action())
    fun deleteThread() = mutate(close = true) { repository.deleteThread(it) }
    fun markUnread() = mutate(close = true) { repository.markUnread(it) }
    fun deleteMessages(messages: List<StoredMessage>) = mutate(close = false) { id ->
        require(messages.all { it.threadId == id })
        for (message in messages.distinctBy { it.identity }) repository.deleteMessage(message)
    }
    fun deleteMessage(message: StoredMessage) = mutate(close = false) { id ->
        require(message.threadId == id)
        repository.deleteMessage(message)
    }
    private fun mutate(close: Boolean, operation: suspend (Long) -> Unit) {
        val id = threadId ?: return
        if (!active || header.value.readOnly || action.value.busy) return
        // Stop marking read before a user explicitly marks the thread unread.
        if (close) stop()
        action.value = Action(busy = true)
        viewModelScope.launch {
            try {
                operation(id)
                if (threadId == id) {
                    action.value = Action(close = close)
                    if (!close && active) { refreshHeader(); paging.refresh() }
                }
            } catch (exception: CancellationException) { throw exception }
            catch (_: Exception) {
                if (threadId == id) {
                    action.value = Action(error = "Could not update this conversation. Check SMS access and try again.")
                    if (close) start(id)
                }
            }
        }
    }
    fun consumeClose() { action.value = Action() }
    private val paging = MessagePaging(viewModelScope, 100, StoredMessage::identity,
        { key: MessageKey? -> repository.messages(requireNotNull(threadId), key, 100) }, ::markLoadedRead)
    val state = combine(paging.state, header, action) { page, value, operation ->
        ConversationUiState(page, value.thread, value.loading, value.error, value.notFound, threadId, value.readOnly, operation.busy, operation.error, operation.close)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConversationUiState())

    fun start(id: Long) {
        if (active && threadId == id) return
        stop()
        if (threadId != id) { action.value = Action(); paging.clear(); header.value = Header(); threadId = id }
        active = true
        header.value = header.value.copy(readOnly = false)
        observe()
    }
    fun stop() {
        active = false; observer?.cancel(); headerJob?.cancel(); readJob?.cancel(); paging.cancel()
    }
    fun clearAccess() { stop(); paging.clear(); header.value = Header(); threadId = null }
    fun pauseReadOnly(id: Long, fallback: StoredThread?) {
        stop()
        if (threadId != id) {
            paging.clear()
            threadId = id
            header.value = Header(thread = fallback, loading = false, readOnly = true)
        } else {
            header.value = header.value.copy(loading = false, error = null, readOnly = true)
        }
        paging.pauseReadOnly()
    }
    fun loadOlder() { if (active) paging.loadMore() }
    fun retry() { if (active) { if (observer?.isActive != true) observe() else { refreshHeader(); paging.retry() } } }
    private fun observe() {
        observer = viewModelScope.launch {
            try { repository.changes.collect { refreshHeader(); paging.refresh() } }
            catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { paging.accessFailure(exception) }
        }
    }
    private fun refreshHeader() {
        val id = threadId ?: return
        headerJob?.cancel()
        headerJob = viewModelScope.launch {
            try {
                val result = repository.thread(id)
                ensureActive()
                if (threadId == id && active) header.value = Header(result, loading = false, notFound = result == null)
            } catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) {
                if (threadId == id && active) {
                    header.value = header.value.copy(loading = false, error =
                        if (exception is SecurityException) MessageLoadError.ACCESS else MessageLoadError.LOAD)
                    if (exception is SecurityException) paging.accessFailure(exception)
                }
            }
        }
    }
    private fun markLoadedRead(items: List<StoredMessage>) {
        val id = threadId ?: return
        if (!active || items.none { !it.isRead && !it.isOutgoing }) return
        readJob?.cancel()
        readJob = viewModelScope.launch {
            try { repository.markRead(id, items) }
            catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { if (active && threadId == id) paging.accessFailure(exception) }
        }
    }
}
