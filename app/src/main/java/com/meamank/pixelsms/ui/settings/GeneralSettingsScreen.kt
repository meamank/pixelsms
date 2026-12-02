package com.meamank.pixelsms.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.prefs.AppearanceSettings
import com.meamank.pixelsms.data.prefs.ThemeMode

@Composable
fun GeneralSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val appearance = AppearanceSettings.get(context)
    val finance = FinanceContainer.get(context).settings
    val themeMode by appearance.themeMode.collectAsStateWithLifecycle()
    val showRichAvatars by finance.showRichAvatars.collectAsStateWithLifecycle()
    val showBalance by finance.showBalance.collectAsStateWithLifecycle()

    SettingsPage(title = stringResource(R.string.settings_general_title), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_appearance))
        SettingsGroup {
            ThemeMode.entries.forEachIndexed { index, mode ->
                SettingsRadioRow(
                    label = when (mode) {
                        ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                        ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                        ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                    },
                    selected = themeMode == mode,
                    onClick = { appearance.setThemeMode(mode) },
                )
                if (index < ThemeMode.entries.lastIndex) SettingsDivider()
            }
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Outlined.Palette,
                label = stringResource(R.string.settings_show_logos),
                supporting = stringResource(R.string.settings_show_logos_desc),
                checked = showRichAvatars,
                onCheckedChange = finance::setShowRichAvatars,
            )
        }
        SettingsSection(stringResource(R.string.settings_privacy))
        SettingsGroup {
            SettingsSwitchRow(
                icon = Icons.Outlined.Visibility,
                label = stringResource(R.string.settings_show_balances),
                supporting = stringResource(R.string.settings_show_balances_desc),
                checked = showBalance,
                onCheckedChange = finance::setShowBalance,
            )
        }
    }
}
