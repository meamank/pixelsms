package com.meamank.pixelsms.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Category
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.finance.FinanceSync
import com.meamank.pixelsms.data.prefs.MessagingSettings
import com.meamank.pixelsms.ui.messages.BlockedScreen

@Composable
fun MessageRulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { MessagingSettings.get(context) }
    val categorize by settings.categorizeMessages.collectAsStateWithLifecycle()
    val buildFinance by settings.buildFinanceFromMessages.collectAsStateWithLifecycle()
    var showBlocked by rememberSaveable { mutableStateOf(false) }

    if (showBlocked) {
        BlockedScreen(onBack = { showBlocked = false })
        return
    }
    SettingsPage(title = stringResource(R.string.settings_message_rules_title), onBack = onBack) {
        SettingsGroup {
            SettingsSwitchRow(
                icon = Icons.Outlined.Category,
                label = stringResource(R.string.settings_rule_categorize),
                supporting = stringResource(R.string.settings_rule_categorize_desc),
                checked = categorize,
                onCheckedChange = settings::setCategorizeMessages,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Outlined.AccountBalanceWallet,
                label = stringResource(R.string.settings_rule_finance),
                supporting = stringResource(R.string.settings_rule_finance_desc),
                checked = buildFinance,
                onCheckedChange = { enabled ->
                    settings.setBuildFinanceFromMessages(enabled)
                    if (enabled) FinanceSync.rescanAll(context)
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Block,
                label = stringResource(R.string.settings_blocked_senders),
                onClick = { showBlocked = true },
            )
        }
    }
}
