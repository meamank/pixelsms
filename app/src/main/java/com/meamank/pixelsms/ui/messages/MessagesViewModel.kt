package com.meamank.pixelsms.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meamank.pixelsms.data.messages.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MessagesViewModel(private val repository: MessageRepository) : ViewModel() {
    private val paging = MessagePaging(viewModelScope, 30, StoredThread::id,
        { key: ThreadKey? -> repository.threads(key, 30) })
    val state = paging.state
    data class SearchState(val query: String = "", val items: List<StoredThread> = emptyList(),
        val loading: Boolean = false, val error: Boolean = false, val loadedOnly: Boolean = false)
    private val searchMutable = MutableStateFlow(SearchState())
    val search = searchMutable.asStateFlow()
    private var searchJob: Job? = null
    fun search(query: String, readOnly: Boolean) {
        searchJob?.cancel()
        val term = query.trim()
        searchMutable.value = SearchState(query = query, loadedOnly = readOnly)
        if (term.isBlank()) return
        if (readOnly) {
            searchMutable.value = SearchState(query, state.value.items.filter {
                it.addresses.any { address -> address.contains(term, true) } || it.snippet?.contains(term, true) == true
            }, loadedOnly = true)
            return
        }
        searchMutable.value = searchMutable.value.copy(loading = true)
        searchJob = viewModelScope.launch {
            delay(300)
            try {
                repository.searchMessages(term).collect { searchMutable.value = searchMutable.value.copy(items = it) }
                searchMutable.value = searchMutable.value.copy(loading = false)
            } catch (exception: CancellationException) { throw exception }
            catch (_: Exception) { searchMutable.value = searchMutable.value.copy(loading = false, error = true) }
        }
    }
    private var observer: Job? = null
    private var active = false

    fun start() { if (active) return; active = true; observe() }
    fun stop() { searchJob?.cancel(); active = false; observer?.cancel(); observer = null; paging.cancel() }
    fun clearAccess() { stop(); paging.clear(); searchMutable.value = SearchState() }
    fun pauseReadOnly() { stop(); paging.pauseReadOnly() }
    fun loadMore() { if (active) paging.loadMore() }
    fun retry() { if (active) { if (observer?.isActive != true) observe() else paging.retry() } }

    /** Marks the whole inbox read; the provider observer refreshes the list. */
    fun markAllRead() {
        viewModelScope.launch {
            try {
                repository.markAllRead()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Not the default SMS app, or access was revoked: leave rows untouched.
            }
        }
    }
    /** Swipe-to-read on the inbox; marking an already-read thread unread. */
    fun toggleRead(threadId: Long, currentlyUnread: Boolean) {
        viewModelScope.launch {
            try {
                if (currentlyUnread) repository.markThreadRead(threadId)
                else repository.markUnread(threadId)
                paging.refresh()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Not the default app or access was revoked: leave the row untouched.
            }
        }
    }

    /** Bulk read action from the inbox's multi-select mode. */
    fun markThreadsRead(threadIds: Set<Long>) {
        if (threadIds.isEmpty()) return
        viewModelScope.launch {
            try {
                threadIds.forEach { repository.markThreadRead(it) }
                paging.refresh()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Leave the rows untouched if access was revoked mid-action.
            }
        }
    }

    fun deleteThread(threadId: Long) {
        viewModelScope.launch {
            try {
                repository.deleteThread(threadId)
                paging.refresh()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                // Leave the conversation visible if the provider rejected the delete.
            }
        }
    }

    private fun observe() {
        observer?.cancel()
        observer = viewModelScope.launch {
            try { repository.changes.collect { paging.refresh() } }
            catch (exception: CancellationException) { throw exception }
            catch (exception: Exception) { paging.accessFailure(exception) }
        }
    }
}
