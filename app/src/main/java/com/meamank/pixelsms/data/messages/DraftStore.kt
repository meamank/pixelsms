package com.meamank.pixelsms.data.messages

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DraftAttachment(
    val uri: String,
    val mimeType: String,
    val name: String? = null,
)

@Serializable
data class Draft(
    val recipient: String = "",
    val body: String = "",
    val attachments: List<DraftAttachment> = emptyList(),
    val updatedAtMillis: Long = 0,
) {
    val hasContent: Boolean
        get() = body.isNotBlank() || recipient.isNotBlank() || attachments.isNotEmpty()

    /** First non-blank line, used for the inbox "Draft:" preview. */
    fun previewSnippet(): String =
        body.lineSequence().firstOrNull(String::isNotBlank)?.trim().orEmpty()

    fun sameContent(other: Draft): Boolean =
        recipient == other.recipient && body == other.body && attachments == other.attachments
}

/**
 * Unsent text (and attachment references) that must survive a full app
 * restart. Drafts are keyed either by conversation or by the single
 * new-message composer. Persistence is debounced by the callers; this class
 * only reads/writes the private preference file and caches parsed values.
 */
class DraftStore internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var cache: Map<String, Draft>? = null
    private val mutableVersion = MutableStateFlow(0)
    val version: StateFlow<Int> = mutableVersion.asStateFlow()

    fun conversationDraft(threadId: Long): Draft? = draft(threadKey(threadId))

    fun composeDraft(): Draft? = draft(COMPOSE_KEY)

    fun saveConversation(
        threadId: Long,
        body: String,
        attachments: List<DraftAttachment>,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        require(threadId > 0)
        save(threadKey(threadId), Draft(body = body, attachments = attachments, updatedAtMillis = nowMillis))
    }

    fun saveCompose(
        recipient: String,
        body: String,
        attachments: List<DraftAttachment>,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        save(
            COMPOSE_KEY,
            Draft(
                recipient = recipient,
                body = body,
                attachments = attachments,
                updatedAtMillis = nowMillis,
            ),
        )
    }

    fun clearConversation(threadId: Long) {
        require(threadId > 0)
        remove(threadKey(threadId))
    }

    fun clearCompose() = remove(COMPOSE_KEY)

    fun clearAll() {
        val changed = synchronized(lock) {
            val current = loaded()
            if (current.isEmpty()) return@synchronized false
            cache = emptyMap()
            preferences.edit().clear().apply()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    private fun draft(key: String): Draft? =
        synchronized(lock) { loaded()[key] }?.takeIf { it.hasContent }

    private fun save(key: String, value: Draft) {
        if (!value.hasContent) {
            remove(key)
            return
        }
        val changed = synchronized(lock) {
            val current = loaded()
            if (current[key]?.sameContent(value) == true) return@synchronized false
            cache = current + (key to value)
            preferences.edit().putString(key, json.encodeToString(value)).apply()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    private fun remove(key: String) {
        val changed = synchronized(lock) {
            val current = loaded()
            if (key !in current) return@synchronized false
            cache = current - key
            preferences.edit().remove(key).apply()
            true
        }
        if (changed) mutableVersion.update { it + 1 }
    }

    private fun loaded(): Map<String, Draft> = cache ?: load().also { cache = it }

    private fun load(): Map<String, Draft> =
        preferences.all.mapNotNull { (key, raw) ->
            val value = raw as? String ?: return@mapNotNull null
            val parsed = runCatching { json.decodeFromString<Draft>(value) }.getOrNull()
                ?: return@mapNotNull null
            if (parsed.hasContent) key to parsed else null
        }.toMap()

    companion object {
        private const val PREFERENCES = "message-drafts"
        private const val COMPOSE_KEY = "compose"

        private fun threadKey(threadId: Long) = "thread:$threadId"

        @Volatile
        private var instance: DraftStore? = null

        fun get(context: Context): DraftStore =
            instance ?: synchronized(this) {
                instance ?: DraftStore(context).also { instance = it }
            }
    }
}
