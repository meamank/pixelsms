package com.meamank.pixelsms.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            "${info.versionName ?: "—"} ($code)"
        }.getOrDefault("—")
    }
    val licenseText = remember {
        runCatching {
            context.assets.open("third_party/mms/LICENSE.txt")
                .bufferedReader()
                .use { it.readText() }
        }.getOrDefault("")
    }
    var showLicenses by remember { mutableStateOf(false) }

    SettingsPage(title = stringResource(R.string.settings_about_title), onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
            )
            Text(
                text = stringResource(R.string.app_name),
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.settings_about_version) + " " + version,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingsGroup {
            SettingsRow(
                icon = Icons.Outlined.Info,
                label = stringResource(R.string.settings_about_package),
                value = context.packageName,
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Android,
                label = stringResource(R.string.settings_about_android),
                value = Build.VERSION.RELEASE,
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Email,
                label = stringResource(R.string.settings_about_feedback),
                onClick = {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.messages_feedback_subject))
                        putExtra(Intent.EXTRA_TEXT, "PixelSMS $version")
                    }
                    runCatching { context.startActivity(intent) }
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Description,
                label = stringResource(R.string.settings_about_licenses),
                supporting = stringResource(R.string.settings_about_licenses_body),
                onClick = { showLicenses = true },
            )
        }
        SettingsSection(stringResource(R.string.settings_about_privacy_title))
        Text(
            text = stringResource(R.string.settings_about_privacy_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.settings_about_licenses)) },
            text = {
                Box(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = licenseText.ifBlank {
                            stringResource(R.string.settings_about_licenses_body)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text(stringResource(R.string.settings_close))
                }
            },
        )
    }
}
