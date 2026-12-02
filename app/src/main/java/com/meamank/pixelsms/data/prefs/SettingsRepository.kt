package com.meamank.pixelsms.data.prefs

import android.content.Context
import com.meamank.pixelsms.domain.model.FinanceTab
import com.meamank.pixelsms.domain.model.FinanceView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The settings the finance screens read, backed by SharedPreferences.
 *
 * ClearSMS's `SettingsRepository` is a much larger DataStore-backed class
 * shared by every screen; this bridge keeps the exact five properties the
 * ported finance ViewModels consume, with the same defaults and the same
 * lenient enum decoding (unknown names are dropped, missing pills appended).
 */
class SettingsRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("finance-settings", Context.MODE_PRIVATE)

    private val showRichAvatarsFlow = MutableStateFlow(prefs.getBoolean(KEY_SHOW_RICH_AVATARS, true))
    private val showBalanceFlow = MutableStateFlow(prefs.getBoolean(KEY_SHOW_BALANCE, false))
    private val defaultFinanceFilterFlow = MutableStateFlow(decodeFilter(prefs.getString(KEY_DEFAULT_FINANCE_FILTER, null)))
    private val financePillOrderFlow = MutableStateFlow(decodePills(prefs.getString(KEY_FINANCE_PILL_ORDER, null)))
    private val financeHiddenPillsFlow = MutableStateFlow(decodeHidden(prefs.getString(KEY_FINANCE_HIDDEN_PILLS, null)))
    private val financeViewFlow = MutableStateFlow(decodeView(prefs.getString(KEY_FINANCE_VIEW, null)))

    val showRichAvatars: StateFlow<Boolean> = showRichAvatarsFlow
    val showBalance: StateFlow<Boolean> = showBalanceFlow
    val defaultFinanceFilter: StateFlow<FinanceTab> = defaultFinanceFilterFlow
    val financePillOrder: StateFlow<List<FinanceTab>> = financePillOrderFlow
    val financeHiddenPills: StateFlow<Set<FinanceTab>> = financeHiddenPillsFlow
    val financeView: StateFlow<FinanceView> = financeViewFlow

    fun setShowRichAvatars(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_RICH_AVATARS, value).apply()
        showRichAvatarsFlow.value = value
    }

    fun setShowBalance(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_BALANCE, value).apply()
        showBalanceFlow.value = value
    }

    fun setDefaultFinanceFilter(value: FinanceTab) {
        prefs.edit().putString(KEY_DEFAULT_FINANCE_FILTER, value.name).apply()
        defaultFinanceFilterFlow.value = value
    }

    fun setFinancePillOrder(value: List<FinanceTab>) {
        prefs.edit().putString(KEY_FINANCE_PILL_ORDER, value.joinToString(",") { it.name }).apply()
        financePillOrderFlow.value = value
    }

    fun setFinanceHiddenPills(value: Set<FinanceTab>) {
        prefs.edit().putString(KEY_FINANCE_HIDDEN_PILLS, value.joinToString(",") { it.name }).apply()
        financeHiddenPillsFlow.value = value
    }

    fun setFinanceView(value: FinanceView) {
        prefs.edit().putString(KEY_FINANCE_VIEW, value.name).apply()
        financeViewFlow.value = value
    }

    private fun decodeFilter(raw: String?): FinanceTab =
        FinanceTab.entries.firstOrNull { it.name == raw } ?: FinanceTab.OVERVIEW

    private fun decodePills(raw: String?): List<FinanceTab> {
        if (raw.isNullOrBlank()) return FinanceTab.entries.toList()
        val stored = raw.split(',').mapNotNull { name -> FinanceTab.entries.firstOrNull { it.name == name } }
        // OVERVIEW was added after the pill-order setting shipped. A stored
        // order from before it exists therefore lacks the new tab; put it at
        // the front (the dashboard is the natural landing pill) instead of
        // letting orderedPills() append it after Recharges.
        val withOverview =
            if (FinanceTab.OVERVIEW in stored) stored else listOf(FinanceTab.OVERVIEW) + stored
        return (withOverview + FinanceTab.entries).distinct()
    }

    private fun decodeView(raw: String?): FinanceView =
        FinanceView.entries.firstOrNull { it.name == raw } ?: FinanceView.CARDS

    private fun decodeHidden(raw: String?): Set<FinanceTab> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',').mapNotNull { name -> FinanceTab.entries.firstOrNull { it.name == name } }.toSet()
    }

    private companion object {
        const val KEY_SHOW_RICH_AVATARS = "show_rich_avatars"
        const val KEY_SHOW_BALANCE = "show_balance"
        const val KEY_DEFAULT_FINANCE_FILTER = "default_finance_filter"
        const val KEY_FINANCE_PILL_ORDER = "finance_pill_order"
        const val KEY_FINANCE_HIDDEN_PILLS = "finance_hidden_pills"
        const val KEY_FINANCE_VIEW = "finance_view"
    }
}
