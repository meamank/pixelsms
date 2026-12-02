package com.meamank.pixelsms.data.messages

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ArchiveEntry(val threadId: Long, val archivedAtMillis: Long)

/**
 * Archive is app-local: Android's SMS provider has no archive flag. An entry
 * stays effective only while the thread has not received anything newer than
 * the moment it was archived, so a new message automatically returns the
 * conversation to the inbox without every receiver having to touch the store.
 */
object ArchivePolicy {
    fun isArchived(entry: ArchiveEntry?, latestMessageMillis: Long): Boolean =
        entry != null && latestMessageMillis <= entry.archivedAtMillis

    fun archivedAt(latestMessageMillis: Long, nowMillis: Long): Long =
        maxOf(nowMillis, latestMessageMillis)

    fun encode(entry: ArchiveEntry): String = "${entry.threadId}:${entry.archivedAtMillis}"

    fun decode(value: String): ArchiveEntry? {
        val separator = value.indexOf(':')
        if (separator <= 0 || separator == value.lastIndex) return null
        val id = value.substring(0, separator).toLongOrNull()?.takeIf { it > 0 } ?: return null
        val timestamp = value.substring(separator + 1).toLongOrNull()?.takeIf { it >= 0 } ?: return null
        return ArchiveEntry(id, timestamp)
    }
}

/** Cached archived-thread ids, persisted as a string set in private preferences. */
class ArchiveStore internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val lock = Any()
    private var entries: Map<Long, ArchiveEntry> = read()
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    fun entryFor(threadId: Long): ArchiveEntry? = synchronized(lock) { entries[threadId] }

    fun isArchived(threadId: Long, latestMessageMillis: Long): Boolean =
        ArchivePolicy.isArchived(entryFor(threadId), latestMessageMillis)

    fun isArchived(thread: StoredThread): Boolean = isArchived(thread.id, thread.timestampMillis)

    fun archive(
        threadId: Long,
        latestMessageMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        require(threadId > 0)
        val entry = ArchiveEntry(threadId, ArchivePolicy.archivedAt(latestMessageMillis, nowMillis))
        synchronized(lock) {
            entries = trim(entries + (threadId to entry))
            persist()
        }
        mutableVersion.update { it + 1 }
    }

    fun unarchive(threadId: Long) {
        val changed = synchronized(lock) {
            if (entries[threadId] == null) false
            else {
                entries = entries - threadId
                persist()
                true
            }
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    fun unarchiveAll() {
        val changed = synchronized(lock) {
            if (entries.isEmpty()) false
            else {
                entries = emptyMap()
                persist()
                true
            }
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    /** Drops entries that a newer message has already revived. */
    fun prune(threads: List<StoredThread>) {
        val stale = threads.filter { thread ->
            val entry = entryFor(thread.id) ?: return@filter false
            !ArchivePolicy.isArchived(entry, thread.timestampMillis)
        }.map { it.id }
        if (stale.isEmpty()) return
        synchronized(lock) {
            entries = entries - stale.toSet()
            persist()
        }
        mutableVersion.update { it + 1 }
    }

    private fun read(): Map<Long, ArchiveEntry> =
        preferences.getStringSet(KEY, emptySet()).orEmpty()
            .mapNotNull(ArchivePolicy::decode)
            .associateBy { it.threadId }

    private fun persist() {
        // SharedPreferences stores a set; the timestamp is encoded in each value.
        preferences.edit()
            .putStringSet(KEY, entries.values.map(ArchivePolicy::encode).toSet())
            .apply()
    }

    private fun trim(values: Map<Long, ArchiveEntry>): Map<Long, ArchiveEntry> {
        if (values.size <= MAX_ENTRIES) return values
        return values.values.sortedByDescending(ArchiveEntry::archivedAtMillis)
            .take(MAX_ENTRIES)
            .associateBy(ArchiveEntry::threadId)
    }

    companion object {
        private const val PREFERENCES = "message-archive"
        private const val KEY = "archived_threads"
        private const val MAX_ENTRIES = 1000

        @Volatile
        private var instance: ArchiveStore? = null

        fun get(context: Context): ArchiveStore =
            instance ?: synchronized(this) {
                instance ?: ArchiveStore(context).also { instance = it }
            }
    }
}
