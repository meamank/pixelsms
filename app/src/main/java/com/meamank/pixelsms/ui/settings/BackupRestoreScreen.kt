package com.meamank.pixelsms.ui.settings

import android.app.backup.BackupManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.appDetailsSettingsIntent
import com.meamank.pixelsms.data.prefs.SettingsBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupRestoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = SettingsBackup.export(context)
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(payload.toByteArray())
                    } ?: error("No output stream")
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (success) R.string.settings_backup_exported else R.string.settings_backup_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                raw != null && SettingsBackup.import(context, raw)
            }
            Toast.makeText(
                context,
                if (success) R.string.settings_backup_imported else R.string.settings_backup_import_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    SettingsPage(title = stringResource(R.string.settings_backup_title), onBack = onBack) {
        SettingsSection(stringResource(R.string.settings_backup_auto_title))
        Text(
            text = stringResource(R.string.settings_backup_auto_desc),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            SettingsRow(
                icon = Icons.Outlined.CloudUpload,
                label = stringResource(R.string.settings_backup_now),
                onClick = {
                    BackupManager(context).dataChanged()
                    Toast.makeText(context, R.string.settings_backup_requested, Toast.LENGTH_SHORT).show()
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.Settings,
                label = stringResource(R.string.settings_backup_settings),
                onClick = {
                    runCatching {
                        context.startActivity(Intent("android.settings.BACKUP_AND_RESET_SETTINGS"))
                    }.onFailure {
                        context.startActivity(context.appDetailsSettingsIntent())
                    }
                },
            )
        }

        SettingsSection(stringResource(R.string.settings_backup_portable_title))
        Text(
            text = stringResource(R.string.settings_backup_note),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingsGroup {
            SettingsRow(
                icon = Icons.Outlined.FileDownload,
                label = stringResource(R.string.settings_backup_export),
                onClick = { exportLauncher.launch("pixelsms-settings.json") },
            )
            SettingsDivider()
            SettingsRow(
                icon = Icons.Outlined.FileUpload,
                label = stringResource(R.string.settings_backup_import),
                onClick = {
                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
            )
        }
    }
}
