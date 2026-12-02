package com.meamank.pixelsms.data.messages

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flow

/** Searches on demand; does not build a second message store or load whole histories into memory. */
internal fun MessageRepository.scanMessages(query: String, limit: Int = 100) = flow {
    val term = query.trim()
    require(term.isNotEmpty() && limit in 1..100)
    val found = mutableListOf<StoredThread>()
    var threadKey: ThreadKey? = null
    do {
        val threads = threads(threadKey, 30)
        for (thread in threads.items) {
            currentCoroutineContext().ensureActive()
            if (thread.addresses.any { it.contains(term, ignoreCase = true) } || thread.snippet?.contains(term, true) == true) {
                found += thread
            } else {
                var key: MessageKey? = null
                do {
                    currentCoroutineContext().ensureActive()
                    val page = messages(thread.id, key, 100)
                    val match = page.items.firstOrNull { it.body?.contains(term, ignoreCase = true) == true }
                    if (match != null) {
                        found += thread.copy(snippet = match.body)
                        break
                    }
                    check(page.next == null || page.next != key) { "Message search did not advance" }
                    key = page.next
                } while (key != null)
            }
            if (found.size >= limit) { emit(found.toList()); return@flow }
        }
        emit(found.toList())
        check(threads.next == null || threads.next != threadKey) { "Thread search did not advance" }
        threadKey = threads.next
    } while (threadKey != null)
}
