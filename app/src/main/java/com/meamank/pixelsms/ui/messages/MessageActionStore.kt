package com.meamank.pixelsms.ui.messages

import android.content.Context

/** User annotations only. Never stores SMS text, sender addresses, codes or attachments. */
class MessageActionStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("message_actions", Context.MODE_PRIVATE)
    fun starred(): Set<String> = preferences.getStringSet("starred", emptySet()).orEmpty().toSet()
    fun toggleStar(reference: String): Set<String> = synchronized(lock) {
        val values = starred().toMutableSet()
        if (!values.remove(reference)) values.add(reference)
        preferences.edit().putStringSet("starred", values).apply()
        values.toSet()
    }
    companion object {
        private val lock = Any()
        fun reference(message: ConversationMessage) = "${message.key}:${message.timestampMillis}"
    }
}
