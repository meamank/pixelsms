package com.meamank.pixelsms.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.domain.model.FinanceTab
import com.meamank.pixelsms.domain.model.FinanceView
import com.meamank.pixelsms.ui.navigation.orderedPills

@Composable
fun FinanceSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = FinanceContainer.get(context).settings
    val defaultTab by settings.defaultFinanceFilter.collectAsStateWithLifecycle()
    val storedOrder by settings.financePillOrder.collectAsStateWithLifecycle()
    val hidden by settings.financeHiddenPills.collectAsStateWithLifecycle()
    val financeView by settings.financeView.collectAsStateWithLifecycle()
    val ordered = orderedPills(storedOrder, FinanceTab.entries.toList())

    SettingsPage(title = stringResource(R.string.settings_finance_title), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_default_finance_pill))
        Text(
            text = stringResource(R.string.settings_default_finance_pill_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            FinanceTab.entries.forEachIndexed { index, tab ->
                SettingsRadioRow(
                    label = financeTabLabel(tab),
                    selected = defaultTab == tab,
                    onClick = {
                        settings.setDefaultFinanceFilter(tab)
                        if (tab in hidden) settings.setFinanceHiddenPills(hidden - tab)
                    },
                )
                if (index < FinanceTab.entries.lastIndex) SettingsDivider()
            }
        }

        SettingsSection(stringResource(R.string.settings_finance_view))
        Text(
            text = stringResource(R.string.settings_finance_view_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            FinanceView.entries.forEachIndexed { index, view ->
                SettingsRadioRow(
                    label = stringResource(
                        when (view) {
                            FinanceView.CARDS -> R.string.settings_finance_view_cards
                            FinanceView.LIST -> R.string.settings_finance_view_list
                        },
                    ),
                    selected = financeView == view,
                    onClick = { settings.setFinanceView(view) },
                )
                if (index < FinanceView.entries.lastIndex) SettingsDivider()
            }
        }

        SettingsSection(stringResource(R.string.settings_pill_order))
        Text(
            text = stringResource(R.string.settings_pill_order_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            ordered.forEachIndexed { index, tab ->
                ListItem(
                leadingContent = {
                    Icon(
                        Icons.Outlined.DragHandle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                headlineContent = { Text(financeTabLabel(tab)) },
                supportingContent = if (tab in hidden) {
                    { Text(stringResource(R.string.settings_hidden_pill_badge)) }
                } else null,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                trailingContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index - 1, item)
                                settings.setFinancePillOrder(next)
                            },
                            enabled = index > 0,
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.settings_move_up),
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = ordered.toMutableList()
                                val item = next.removeAt(index)
                                next.add(index + 1, item)
                                settings.setFinancePillOrder(next)
                            },
                            enabled = index < ordered.lastIndex,
                        ) {
                            Icon(
                                Icons.Outlined.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.settings_move_down),
                            )
                        }
                    }
                    },
                )
                if (index < ordered.lastIndex) SettingsDivider()
            }
        }
        TextButton(
            onClick = { settings.setFinancePillOrder(FinanceTab.entries.toList()) },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(stringResource(R.string.settings_reset_order)) }

        SettingsSection(stringResource(R.string.settings_hidden_pills))
        Text(
            text = stringResource(R.string.settings_hidden_pills_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            FinanceTab.entries.forEachIndexed { index, tab ->
                SettingsSwitchRow(
                    icon = Icons.Outlined.VisibilityOff,
                    label = financeTabLabel(tab),
                    checked = tab in hidden,
                    onCheckedChange = { hiddenNow ->
                        settings.setFinanceHiddenPills(
                            if (hiddenNow) hidden + tab else hidden - tab,
                        )
                    },
                )
                if (index < FinanceTab.entries.lastIndex) SettingsDivider()
            }
        }
    }
}
