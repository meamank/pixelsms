package com.meamank.pixelsms.data.messages

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ScheduledMessageState { PENDING, FAILED }

@Serializable
data class ScheduledMessage(
    val id: String,
    val recipients: List<String>,
    val body: String,
    val subscriptionId: Int,
    val scheduledAtMillis: Long,
    val createdAtMillis: Long,
    val state: ScheduledMessageState = ScheduledMessageState.PENDING,
    val error: String? = null,
) {
    fun isValid(): Boolean =
        id.isNotBlank() && recipients.isNotEmpty() && body.isNotBlank() &&
            scheduledAtMillis > 0 && subscriptionId in 0 until Int.MAX_VALUE
}

/** Pending and failed scheduled messages, persisted as one JSON array. */
class ScheduledMessageStore internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var cache: List<ScheduledMessage>? = null
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    fun all(): List<ScheduledMessage> = synchronized(lock) {
        loaded().sortedWith(compareBy<ScheduledMessage> { it.state.ordinal }.thenBy { it.scheduledAtMillis })
    }

    fun pending(): List<ScheduledMessage> = all().filter { it.state == ScheduledMessageState.PENDING }

    fun find(id: String): ScheduledMessage? =
        synchronized(lock) { loaded().firstOrNull { it.id == id } }

    fun add(message: ScheduledMessage) {
        require(message.isValid())
        val changed = synchronized(lock) {
            val current = loaded()
            val next = (current.filterNot { it.id == message.id } + message)
                .sortedBy { it.scheduledAtMillis }
                .take(MAX_ENTRIES)
            if (next == current) return@synchronized false
            cache = next
            persist(next)
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    fun markFailed(id: String, error: String) {
        val changed = synchronized(lock) {
            val current = loaded()
            val index = current.indexOfFirst { it.id == id }
            if (index < 0) return@synchronized false
            val next = current.toMutableList().apply {
                this[index] = this[index].copy(
                    state = ScheduledMessageState.FAILED,
                    error = error.take(300),
                )
            }
            cache = next
            persist(next)
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    /** Success and explicit dismissal/cancellation both remove the record. */
    fun remove(id: String) {
        val changed = synchronized(lock) {
            val current = loaded()
            val next = current.filterNot { it.id == id }
            if (next.size == current.size) return@synchronized false
            cache = next
            persist(next)
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    fun markSent(id: String) = remove(id)

    private fun loaded(): List<ScheduledMessage> = cache ?: load().also { cache = it }

    private fun load(): List<ScheduledMessage> {
        val raw = preferences.getString(KEY, null) ?: return emptyList()
        val decoded = runCatching { json.decodeFromString<List<ScheduledMessage>>(raw) }
            .getOrDefault(emptyList())
        return decoded.filter(ScheduledMessage::isValid).take(MAX_ENTRIES)
    }

    private fun persist(values: List<ScheduledMessage>) {
        preferences.edit().putString(KEY, json.encodeToString(values)).apply()
    }

    companion object {
        private const val PREFERENCES = "message-scheduled"
        private const val KEY = "scheduled_messages"
        private const val MAX_ENTRIES = 50

        @Volatile
        private var instance: ScheduledMessageStore? = null

        fun get(context: Context): ScheduledMessageStore =
            instance ?: synchronized(this) {
                instance ?: ScheduledMessageStore(context).also { instance = it }
            }
    }
}
