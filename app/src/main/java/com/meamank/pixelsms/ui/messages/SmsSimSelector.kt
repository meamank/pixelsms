package com.meamank.pixelsms.ui.messages

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.data.prefs.MessagingSettings

/** Default SMS subscription needs no phone permission. Listing other SIMs is optional. */
@Composable
fun SmsSimSelector(onSelected: (Int) -> Unit, enabled: Boolean = true) {
    val context = LocalContext.current
    val messagingSettings = remember { MessagingSettings.get(context) }
    val preferredSubscription by messagingSettings.preferredSubscriptionId.collectAsStateWithLifecycle()
    var selected by rememberSaveable {
        mutableIntStateOf(
            if (preferredSubscription >= 0) preferredSubscription
            else SubscriptionManager.getDefaultSmsSubscriptionId(),
        )
    }
    var options by remember { mutableStateOf(emptyList<Pair<Int, String>>()) }
    var show by remember { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    fun load() {
        options = try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
                context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()
                    .map { it.subscriptionId to "SIM ${it.simSlotIndex + 1} · ${it.displayName}" }
            else emptyList()
        } catch (_: SecurityException) { emptyList() }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        if (granted) { load(); show = true }
    }
    LifecycleResumeEffect(Unit) {
        load()
        val fallback =
            if (preferredSubscription >= 0) preferredSubscription
            else SubscriptionManager.getDefaultSmsSubscriptionId()
        if (options.isNotEmpty() && options.none { it.first == selected }) selected = fallback
        onSelected(selected)
        onPauseOrDispose { }
    }
    LaunchedEffect(selected) { onSelected(selected) }
    LaunchedEffect(preferredSubscription) {
        if (preferredSubscription >= 0) {
            selected = preferredSubscription
        } else if (options.isNotEmpty() && options.none { it.first == selected }) {
            selected = SubscriptionManager.getDefaultSmsSubscriptionId()
        }
    }
    TextButton(enabled = enabled, onClick = {
        load()
        if (options.isNotEmpty()) show = true else explain = true
    }) {
        Text(options.firstOrNull { it.first == selected }?.second ?: if (selected >= 0 && selected != Int.MAX_VALUE)
            "SIM: phone’s default" else "Choose SIM")
    }
    if (explain) AlertDialog(onDismissRequest = { explain = false }, title = { Text("Choose SIM") },
        text = { Text(if (denied) "You can select the default SMS SIM in phone settings. To list SIMs here, allow Phone access in PixelSMS app settings."
            else "Allow Phone access to list your SIMs, or use the default SIM from phone settings. Sending works without this optional permission.") },
        confirmButton = { TextButton(onClick = {
            explain = false
            if (denied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")))
            else permission.launch(Manifest.permission.READ_PHONE_STATE)
        }) { Text(if (denied) "App settings" else "Allow") } },
        dismissButton = { TextButton(onClick = {
            explain = false
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }) { Text("Phone settings") } })
    if (show) AlertDialog(onDismissRequest = { show = false }, title = { Text("Send messages using") },
        text = { androidx.compose.foundation.layout.Column {
            if (options.isEmpty()) Text("No active SIM found. Check your phone settings.")
            options.forEach { (id, label) -> TextButton(onClick = { selected = id; show = false }) { Text(label) } }
        } }, confirmButton = { TextButton(onClick = { show = false }) { Text("Cancel") } })
}
