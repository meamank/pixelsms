package com.meamank.pixelsms.data.prefs

import android.content.Context
import com.meamank.pixelsms.data.finance.FinanceSync
import com.meamank.pixelsms.data.sms.SimCatalog
import com.meamank.pixelsms.domain.model.FinanceTab
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A portable copy of the user's app preferences (not messages or finance history). */
@Serializable
data class SettingsBackupPayload(
    val version: Int = 1,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val showRichAvatars: Boolean = true,
    val showBalance: Boolean = false,
    val defaultFinanceFilter: String = FinanceTab.OVERVIEW.name,
    val financePillOrder: List<String> = FinanceTab.entries.map { it.name },
    val financeHiddenPills: List<String> = emptyList(),
    val preferredSubscriptionId: Int = MessagingSettings.SYSTEM_DEFAULT,
    val categorizeMessages: Boolean = true,
    val buildFinanceFromMessages: Boolean = true,
)

object SettingsBackup {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    fun export(context: Context): String {
        val finance = com.meamank.pixelsms.data.finance.FinanceContainer.get(context).settings
        val appearance = AppearanceSettings.get(context)
        val messaging = MessagingSettings.get(context)
        return json.encodeToString(
            SettingsBackupPayload(
                themeMode = appearance.themeMode.value.name,
                showRichAvatars = finance.showRichAvatars.value,
                showBalance = finance.showBalance.value,
                defaultFinanceFilter = finance.defaultFinanceFilter.value.name,
                financePillOrder = finance.financePillOrder.value.map { it.name },
                financeHiddenPills = finance.financeHiddenPills.value.map { it.name },
                preferredSubscriptionId = messaging.preferredSubscriptionId.value,
                categorizeMessages = messaging.categorizeMessages.value,
                buildFinanceFromMessages = messaging.buildFinanceFromMessages.value,
            ),
        )
    }

    /** Returns null when the file is not a valid settings backup. */
    fun import(context: Context, raw: String): Boolean {
        val payload = runCatching { json.decodeFromString<SettingsBackupPayload>(raw) }
            .getOrNull()
            ?.takeIf { it.version == 1 }
            ?: return false
        val finance = com.meamank.pixelsms.data.finance.FinanceContainer.get(context).settings
        val appearance = AppearanceSettings.get(context)
        val messaging = MessagingSettings.get(context)

        ThemeMode.entries.firstOrNull { it.name == payload.themeMode }
            ?.let(appearance::setThemeMode)
        finance.setShowRichAvatars(payload.showRichAvatars)
        finance.setShowBalance(payload.showBalance)

        val default = FinanceTab.entries.firstOrNull { it.name == payload.defaultFinanceFilter }
            ?: FinanceTab.OVERVIEW
        finance.setDefaultFinanceFilter(default)
        val order = payload.financePillOrder.mapNotNull { name ->
            FinanceTab.entries.firstOrNull { it.name == name }
        }
        finance.setFinancePillOrder(order.ifEmpty { FinanceTab.entries.toList() })
        finance.setFinanceHiddenPills(
            payload.financeHiddenPills.mapNotNull { name ->
                FinanceTab.entries.firstOrNull { it.name == name }
            }.toSet(),
        )

        val preferred = payload.preferredSubscriptionId
        val preferredExists = preferred < 0 || !SimCatalog.hasPermission(context) ||
            SimCatalog.read(context).any { it.subscriptionId == preferred }
        messaging.setPreferredSubscriptionId(
            if (preferredExists) preferred else MessagingSettings.SYSTEM_DEFAULT,
        )
        messaging.setCategorizeMessages(payload.categorizeMessages)
        messaging.setBuildFinanceFromMessages(payload.buildFinanceFromMessages)
        if (payload.buildFinanceFromMessages) {
            FinanceSync.rescanAll(context)
        }
        return true
    }
}
