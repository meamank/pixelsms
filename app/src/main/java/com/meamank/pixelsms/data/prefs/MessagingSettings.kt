package com.meamank.pixelsms.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Messaging preferences that are not part of the finance stack: the SIM new
 * messages start with, and the two message-rule switches.
 *
 * A preferred subscription of [SYSTEM_DEFAULT] means "use the phone's default
 * SMS subscription"; the user can still pick another SIM per message.
 */
class MessagingSettings internal constructor(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val preferredFlow = MutableStateFlow(
        prefsPreferred(preferences.getInt(KEY_PREFERRED_SUBSCRIPTION, SYSTEM_DEFAULT)),
    )
    private val categorizeFlow = MutableStateFlow(
        preferences.getBoolean(KEY_CATEGORIZE_MESSAGES, true),
    )
    private val buildFinanceFlow = MutableStateFlow(
        preferences.getBoolean(KEY_BUILD_FINANCE, true),
    )

    val preferredSubscriptionId: StateFlow<Int> = preferredFlow.asStateFlow()
    val categorizeMessages: StateFlow<Boolean> = categorizeFlow.asStateFlow()
    val buildFinanceFromMessages: StateFlow<Boolean> = buildFinanceFlow.asStateFlow()

    fun setPreferredSubscriptionId(value: Int) {
        val normalized = prefsPreferred(value)
        preferences.edit().putInt(KEY_PREFERRED_SUBSCRIPTION, normalized).apply()
        preferredFlow.value = normalized
    }

    fun setCategorizeMessages(value: Boolean) {
        preferences.edit().putBoolean(KEY_CATEGORIZE_MESSAGES, value).apply()
        categorizeFlow.value = value
    }

    fun setBuildFinanceFromMessages(value: Boolean) {
        preferences.edit().putBoolean(KEY_BUILD_FINANCE, value).apply()
        buildFinanceFlow.value = value
    }

    private fun prefsPreferred(value: Int): Int =
        if (value == SYSTEM_DEFAULT || value >= 0) value else SYSTEM_DEFAULT

    companion object {
        const val SYSTEM_DEFAULT = -1
        private const val PREFERENCES = "messaging-settings"
        private const val KEY_PREFERRED_SUBSCRIPTION = "preferred_subscription_id"
        private const val KEY_CATEGORIZE_MESSAGES = "categorize_messages"
        private const val KEY_BUILD_FINANCE = "build_finance_from_messages"

        @Volatile
        private var instance: MessagingSettings? = null

        fun get(context: Context): MessagingSettings =
            instance ?: synchronized(this) {
                instance ?: MessagingSettings(context).also { instance = it }
            }
    }
}
