package com.meamank.pixelsms.data.prefs

import com.meamank.pixelsms.domain.model.FinanceTab
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsBackupPayloadTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun payloadRoundTripsAllSupportedSettings() {
        val payload = SettingsBackupPayload(
            themeMode = ThemeMode.DARK.name,
            showRichAvatars = false,
            showBalance = true,
            defaultFinanceFilter = FinanceTab.TRANSACTIONS.name,
            financePillOrder = listOf("TRANSACTIONS", "OVERVIEW", "ACCOUNTS"),
            financeHiddenPills = listOf("RECHARGES"),
            preferredSubscriptionId = 3,
            categorizeMessages = false,
            buildFinanceFromMessages = false,
        )
        assertEquals(
            payload,
            json.decodeFromString<SettingsBackupPayload>(json.encodeToString(payload)),
        )
    }

    @Test fun unknownFieldsAndMissingOptionalFieldsUseSafeDefaults() {
        val minimal = """{"version":1,"themeMode":"LIGHT","unknown":"ignored"}"""
        val decoded = json.decodeFromString<SettingsBackupPayload>(minimal)
        assertEquals(ThemeMode.LIGHT.name, decoded.themeMode)
        assertEquals(FinanceTab.OVERVIEW.name, decoded.defaultFinanceFilter)
        assertEquals(FinanceTab.entries.map { it.name }, decoded.financePillOrder)
        assertEquals(MessagingSettings.SYSTEM_DEFAULT, decoded.preferredSubscriptionId)
        assertEquals(true, decoded.categorizeMessages)
    }
}
