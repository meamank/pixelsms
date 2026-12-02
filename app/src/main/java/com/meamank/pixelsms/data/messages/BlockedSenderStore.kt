package com.meamank.pixelsms.data.messages

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class BlockedSender(val key: String, val address: String)

/**
 * Matching rules for the blocklist.
 *
 * Phone numbers use the same last-ten-digits rule as contacts, so blocking
 * `+91 98765 43210` also blocks `9876543210`. Short codes and alphanumeric
 * sender ids are matched exactly, ignoring case.
 */
object BlockedSenderRules {
    private const val MAX_ADDRESS_LENGTH = 64
    private const val PHONE_KEY_DIGITS = 10

    fun keyOf(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_ADDRESS_LENGTH }
            ?: return null
        if (text.any(Char::isISOControl)) return null
        val digits = buildString(text.length) {
            for (char in text) if (char in '0'..'9') append(char)
        }
        return if (digits.length >= 7) {
            "phone:" + digits.takeLast(PHONE_KEY_DIGITS)
        } else {
            "id:" + text.lowercase(Locale.ROOT)
        }
    }

    fun matches(blockedKey: String?, raw: String?): Boolean =
        blockedKey != null && blockedKey == keyOf(raw)

    fun encode(blocked: BlockedSender): String = "${blocked.key}\t${blocked.address}"

    fun decode(value: String): BlockedSender? {
        val separator = value.indexOf('\t')
        if (separator <= 0 || separator == value.lastIndex) return null
        val key = value.substring(0, separator)
        val address = value.substring(separator + 1)
        return if (keyOf(address) == key) BlockedSender(key, address) else null
    }
}

/** App-local blocklist, persisted as a string set of `key<TAB>display address`. */
class BlockedSenderStore internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val lock = Any()
    private var entries: Map<String, BlockedSender> = read()
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    fun entries(): List<BlockedSender> = synchronized(lock) { entries.values.toList() }

    fun isBlocked(raw: String?): Boolean {
        val key = BlockedSenderRules.keyOf(raw) ?: return false
        return synchronized(lock) { key in entries }
    }

    /** True when every participant of a one-to-one (or fully blocked group) thread is blocked. */
    fun isThreadBlocked(addresses: List<String>): Boolean =
        addresses.isNotEmpty() && addresses.all(::isBlocked)

    /** Returns false for invalid addresses and duplicates. */
    fun add(raw: String?): Boolean {
        val key = BlockedSenderRules.keyOf(raw) ?: return false
        val address = requireNotNull(raw).trim()
        val changed = synchronized(lock) {
            if (key in entries) return@synchronized false
            entries = trim(entries + (key to BlockedSender(key, address)))
            persist()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
        return changed
    }

    fun remove(key: String) = mutate { it - key }

    fun removeByAddress(raw: String?) {
        val key = BlockedSenderRules.keyOf(raw) ?: return
        remove(key)
    }

    fun removeAll() = mutate { emptyMap() }

    private fun mutate(change: (Map<String, BlockedSender>) -> Map<String, BlockedSender>) {
        val changed = synchronized(lock) {
            val next = change(entries)
            if (next == entries) return@synchronized false
            entries = next
            persist()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    private fun read(): Map<String, BlockedSender> =
        preferences.getStringSet(KEY, emptySet()).orEmpty()
            .mapNotNull(BlockedSenderRules::decode)
            .associateBy { it.key }

    private fun persist() {
        preferences.edit()
            .putStringSet(KEY, entries.values.map(BlockedSenderRules::encode).toSet())
            .apply()
    }

    private fun trim(values: Map<String, BlockedSender>): Map<String, BlockedSender> {
        if (values.size <= MAX_ENTRIES) return values
        return values.entries.take(MAX_ENTRIES).associate { it.key to it.value }
    }

    companion object {
        private const val PREFERENCES = "message-blocklist"
        private const val KEY = "blocked_senders"
        private const val MAX_ENTRIES = 1000

        @Volatile
        private var instance: BlockedSenderStore? = null

        fun get(context: Context): BlockedSenderStore =
            instance ?: synchronized(this) {
                instance ?: BlockedSenderStore(context).also { instance = it }
            }
    }
}
