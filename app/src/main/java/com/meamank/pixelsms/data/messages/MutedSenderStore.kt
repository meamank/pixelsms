package com.meamank.pixelsms.data.messages

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MutedSender(val key: String, val address: String)

/**
 * Senders whose new-message notifications are suppressed. Messages are still
 * stored and the conversations stay visible; only the notification is skipped.
 */
class MutedSenderStore internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val lock = Any()
    private var entries: Map<String, MutedSender> = read()
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    fun isMuted(raw: String?): Boolean {
        val key = BlockedSenderRules.keyOf(raw) ?: return false
        return synchronized(lock) { key in entries }
    }

    fun mute(raw: String?): Boolean {
        val key = BlockedSenderRules.keyOf(raw) ?: return false
        val address = requireNotNull(raw).trim()
        val changed = synchronized(lock) {
            if (key in entries) return@synchronized false
            entries = trim(entries + (key to MutedSender(key, address)))
            persist()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
        return changed
    }

    fun unmuteByAddress(raw: String?) {
        val key = BlockedSenderRules.keyOf(raw) ?: return
        val changed = synchronized(lock) {
            if (key !in entries) return@synchronized false
            entries = entries - key
            persist()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    fun entries(): List<MutedSender> = synchronized(lock) { entries.values.toList() }

    private fun read(): Map<String, MutedSender> =
        preferences.getStringSet(KEY, emptySet()).orEmpty()
            .mapNotNull { value ->
                val separator = value.indexOf('\t')
                if (separator <= 0 || separator == value.lastIndex) return@mapNotNull null
                val key = value.substring(0, separator)
                val address = value.substring(separator + 1)
                if (BlockedSenderRules.keyOf(address) != key) null
                else MutedSender(key, address)
            }
            .associateBy { it.key }

    private fun persist() {
        preferences.edit()
            .putStringSet(KEY, entries.values.map { "${it.key}\t${it.address}" }.toSet())
            .apply()
    }

    private fun trim(values: Map<String, MutedSender>): Map<String, MutedSender> {
        if (values.size <= MAX_ENTRIES) return values
        return values.entries.take(MAX_ENTRIES).associate { it.key to it.value }
    }

    companion object {
        private const val PREFERENCES = "message-muted"
        private const val KEY = "muted_senders"
        private const val MAX_ENTRIES = 1000

        @Volatile
        private var instance: MutedSenderStore? = null

        fun get(context: Context): MutedSenderStore =
            instance ?: synchronized(this) {
                instance ?: MutedSenderStore(context).also { instance = it }
            }
    }
}
