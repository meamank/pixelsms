package com.meamank.pixelsms.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.appDetailsSettingsIntent
import com.meamank.pixelsms.data.prefs.MessagingSettings
import com.meamank.pixelsms.data.sms.SimCatalog
import com.meamank.pixelsms.data.sms.SimLine

@Composable
fun DefaultSimSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { MessagingSettings.get(context) }
    val preferred by settings.preferredSubscriptionId.collectAsStateWithLifecycle()
    var sims by remember { mutableStateOf(SimCatalog.read(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) sims = SimCatalog.read(context)
    }
    LifecycleResumeEffect(Unit) {
        sims = SimCatalog.read(context)
        onPauseOrDispose { }
    }
    SettingsPage(title = stringResource(R.string.settings_default_sim_title), onBack = onBack) {
        Text(
            text = stringResource(R.string.settings_default_sim_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val canList = SimCatalog.hasPermission(context)
        SettingsGroup {
            SettingsRadioRow(
                label = stringResource(R.string.settings_default_sim_system),
                selected = preferred == MessagingSettings.SYSTEM_DEFAULT,
                onClick = { settings.setPreferredSubscriptionId(MessagingSettings.SYSTEM_DEFAULT) },
            )
            if (canList) {
                sims.forEach { sim ->
                    SettingsDivider()
                    SettingsRadioRow(
                        label = sim.label,
                        selected = preferred == sim.subscriptionId,
                        supporting = sim.number ?: stringResource(R.string.settings_number_unavailable),
                        onClick = { settings.setPreferredSubscriptionId(sim.subscriptionId) },
                    )
                }
            }
        }
        if (canList && sims.isEmpty()) {
            Text(
                stringResource(R.string.settings_no_sims),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!canList) {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.PhoneAndroid,
                    label = stringResource(R.string.settings_allow_phone),
                    supporting = stringResource(R.string.settings_sim_permission),
                    onClick = { permission.launch(Manifest.permission.READ_PHONE_STATE) },
                )
            }
            if (denied) {
                Text(
                    stringResource(R.string.settings_phone_access_denied),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.settings_open_app_settings),
                        onClick = { context.startActivity(context.appDetailsSettingsIntent()) },
                    )
                }
            }
        }
        SettingsGroup {
            SettingsRow(
                icon = Icons.Outlined.SimCard,
                label = stringResource(R.string.settings_open_phone_settings),
                onClick = { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
            )
        }
    }
}

@Composable
fun PhoneNumbersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var sims by remember { mutableStateOf(SimCatalog.read(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) sims = SimCatalog.read(context)
    }
    LifecycleResumeEffect(Unit) {
        sims = SimCatalog.read(context)
        onPauseOrDispose { }
    }
    SettingsPage(title = stringResource(R.string.settings_phone_numbers_title), onBack = onBack) {
        Text(
            text = stringResource(R.string.settings_phone_numbers_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val canList = SimCatalog.hasPermission(context)
        if (canList) {
            if (sims.isEmpty()) {
                Text(
                    stringResource(R.string.settings_no_sims),
                    modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SettingsGroup {
                    sims.forEachIndexed { index, sim ->
                        SimNumberRow(sim)
                        if (index < sims.lastIndex) SettingsDivider()
                    }
                }
            }
        } else {
            SettingsGroup {
                SettingsRow(
                    icon = Icons.Outlined.PhoneAndroid,
                    label = stringResource(R.string.settings_allow_phone),
                    supporting = stringResource(R.string.settings_sim_permission),
                    onClick = { permission.launch(Manifest.permission.READ_PHONE_STATE) },
                )
            }
            if (denied) {
                Text(
                    stringResource(R.string.settings_phone_access_denied),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                SettingsGroup {
                    SettingsRow(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.settings_open_app_settings),
                        onClick = { context.startActivity(context.appDetailsSettingsIntent()) },
                    )
                }
            }
        }
        SettingsGroup {
            SettingsRow(
                icon = Icons.Outlined.SimCard,
                label = stringResource(R.string.settings_open_phone_settings),
                onClick = { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
            )
        }
    }
}

@Composable
private fun SimNumberRow(sim: SimLine) {
    SettingsRow(
        icon = Icons.Outlined.PhoneAndroid,
        label = sim.label,
        value = sim.number ?: stringResource(R.string.settings_number_unavailable),
    )
}
