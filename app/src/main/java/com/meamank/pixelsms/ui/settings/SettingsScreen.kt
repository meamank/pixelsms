package com.meamank.pixelsms.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.prefs.MessagingSettings
import com.meamank.pixelsms.data.sms.SimCatalog
import com.meamank.pixelsms.data.sms.SimLine

private enum class SettingsSection {
    GENERAL,
    FINANCE,
    LANGUAGE,
    BACKUP,
    RULES,
    DEFAULT_SIM,
    PHONE_NUMBERS,
    ABOUT,
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }

    when (section) {
        SettingsSection.GENERAL -> GeneralSettingsScreen(onBack = { section = null })
        SettingsSection.FINANCE -> FinanceSettingsScreen(onBack = { section = null })
        SettingsSection.LANGUAGE -> LanguageSettingsScreen(onBack = { section = null })
        SettingsSection.BACKUP -> BackupRestoreScreen(onBack = { section = null })
        SettingsSection.RULES -> MessageRulesScreen(onBack = { section = null })
        SettingsSection.DEFAULT_SIM -> DefaultSimSettingsScreen(onBack = { section = null })
        SettingsSection.PHONE_NUMBERS -> PhoneNumbersScreen(onBack = { section = null })
        SettingsSection.ABOUT -> AboutScreen(onBack = { section = null })
        null -> {
            val messaging = remember { MessagingSettings.get(context) }
            val preferred by messaging.preferredSubscriptionId.collectAsStateWithLifecycle()
            var simLines by remember { mutableStateOf(SimCatalog.read(context)) }
            LifecycleResumeEffect(Unit) {
                simLines = SimCatalog.read(context)
                onPauseOrDispose { }
            }
            val sim1 = simLines.getOrNull(0)
            val sim2 = simLines.getOrNull(1)
            val defaultSimValue = if (preferred == MessagingSettings.SYSTEM_DEFAULT) {
                stringResource(R.string.settings_default_sim_system)
            } else {
                simLines.firstOrNull { it.subscriptionId == preferred }?.label
                    ?: stringResource(R.string.settings_selected_sim)
            }
            SettingsPage(
                title = stringResource(R.string.settings_title),
                onBack = onBack,
            ) {
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.settings_general),
                        onClick = { section = SettingsSection.GENERAL },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        label = stringResource(R.string.settings_finance),
                        onClick = { section = SettingsSection.FINANCE },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Translate,
                        label = stringResource(R.string.settings_language),
                        value = stringResource(R.string.settings_language_english),
                        onClick = { section = SettingsSection.LANGUAGE },
                    )
                }
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.CloudUpload,
                        label = stringResource(R.string.settings_backup_restore),
                        onClick = { section = SettingsSection.BACKUP },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.FilterAlt,
                        label = stringResource(R.string.settings_message_rules),
                        onClick = { section = SettingsSection.RULES },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.NotificationsNone,
                        label = stringResource(R.string.settings_notifications),
                        onClick = { openNotificationSettings(context) },
                    )
                }
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.SimCard,
                        label = stringResource(R.string.settings_default_sim),
                        value = defaultSimValue,
                        onClick = { section = SettingsSection.DEFAULT_SIM },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.PhoneAndroid,
                        label = stringResource(R.string.settings_phone_number_sim1),
                        value = simValue(sim1),
                        onClick = { section = SettingsSection.PHONE_NUMBERS },
                    )
                    SettingsDivider()
                    SettingsRow(
                        icon = Icons.Outlined.PhoneAndroid,
                        label = stringResource(R.string.settings_phone_number_sim2),
                        value = simValue(sim2),
                        onClick = { section = SettingsSection.PHONE_NUMBERS },
                    )
                }
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Info,
                        label = stringResource(R.string.settings_about),
                        onClick = { section = SettingsSection.ABOUT },
                    )
                }
            }
        }
    }
}

@Composable
private fun simValue(sim: SimLine?): String {
    if (sim == null) {
        return if (SimCatalog.hasPermission(androidx.compose.ui.platform.LocalContext.current)) {
            stringResource(R.string.settings_no_sim)
        } else {
            stringResource(R.string.settings_number_unavailable)
        }
    }
    return sim.number ?: stringResource(R.string.settings_number_unavailable)
}

private fun openNotificationSettings(context: android.content.Context) {
    val intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        }
    context.startActivity(intent)
}
