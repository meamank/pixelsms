package com.meamank.pixelsms.ui.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.messages.BlockedSender
import com.meamank.pixelsms.data.messages.BlockedSenderRules
import com.meamank.pixelsms.data.messages.BlockedSenderStore
import com.meamank.pixelsms.data.messages.MutedSender
import com.meamank.pixelsms.data.messages.MutedSenderStore

/** The app-local blocklist: add a sender, see what is blocked, unblock one or all. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val store = remember(context) { BlockedSenderStore.get(context) }
    val version by store.version.collectAsStateWithLifecycle()
    val mutedStore = remember(context) { MutedSenderStore.get(context) }
    val mutedVersion by mutedStore.version.collectAsStateWithLifecycle()
    val contacts = remember(context) { ContactDirectory.get(context) }
    val contactsVersion by contacts.version.collectAsStateWithLifecycle()
    val entries = remember(version, contactsVersion) {
        store.entries().sortedBy { it.address.lowercase() }
    }
    val mutedEntries = remember(mutedVersion, contactsVersion) {
        mutedStore.entries().sortedBy { it.address.lowercase() }
    }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.messages_blocked_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.sms_compose_back),
                        )
                    }
                },
                actions = {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = { store.removeAll() }) {
                            Text(stringResource(R.string.messages_blocked_unblock_all))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.messages_blocked_add)) },
            )
        },
    ) { innerPadding ->
        if (entries.isEmpty() && mutedEntries.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Outlined.Block,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.messages_blocked_empty),
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.messages_blocked_empty_hint),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "explanation") {
                    Text(
                        stringResource(R.string.messages_blocked_explanation),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (entries.isEmpty()) {
                    item(key = "blocked_empty") {
                        Text(
                            stringResource(R.string.messages_blocked_empty),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(entries, key = { it.key }) { entry ->
                        BlockedSenderRow(
                            entry = entry,
                            name = contacts.contactFor(entry.address)?.name,
                            onUnblock = { store.remove(entry.key) },
                        )
                    }
                }
                if (mutedEntries.isNotEmpty()) {
                    item(key = "muted_header") {
                        Text(
                            stringResource(R.string.messages_muted_title),
                            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 4.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    item(key = "muted_explanation") {
                        Text(
                            stringResource(R.string.messages_muted_explanation),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(mutedEntries, key = { "muted_${it.key}" }) { entry ->
                        MutedSenderRow(
                            entry = entry,
                            name = contacts.contactFor(entry.address)?.name,
                            onUnmute = { mutedStore.unmuteByAddress(entry.address) },
                        )
                    }
                }
            }
        }
    }
    if (showAdd) {
        AddBlockedSenderDialog(
            store = store,
            onDismiss = { showAdd = false },
        )
    }
}

@Composable
private fun BlockedSenderRow(
    entry: BlockedSender,
    name: String?,
    onUnblock: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(name ?: entry.address) },
        supportingContent = if (name != null && name != entry.address) {
            { Text(entry.address) }
        } else null,
        leadingContent = { Icon(Icons.Outlined.Block, contentDescription = null) },
        trailingContent = {
            IconButton(onClick = onUnblock) {
                Icon(
                    Icons.Outlined.RemoveCircleOutline,
                    contentDescription = stringResource(R.string.messages_blocked_unblock),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

@Composable
private fun MutedSenderRow(
    entry: MutedSender,
    name: String?,
    onUnmute: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(name ?: entry.address) },
        supportingContent = if (name != null && name != entry.address) {
            { Text(entry.address) }
        } else null,
        leadingContent = { Icon(Icons.Outlined.NotificationsOff, contentDescription = null) },
        trailingContent = {
            IconButton(onClick = onUnmute) {
                Icon(
                    Icons.Outlined.RemoveCircleOutline,
                    contentDescription = stringResource(R.string.messages_unmute),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}

@Composable
private fun AddBlockedSenderDialog(
    store: BlockedSenderStore,
    onDismiss: () -> Unit,
) {
    var address by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val invalid = stringResource(R.string.messages_blocked_invalid)
    val exists = stringResource(R.string.messages_blocked_exists)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.messages_blocked_add)) },
        text = {
            OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    error = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.messages_blocked_address_label)) },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(message) } },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        BlockedSenderRules.keyOf(address) == null -> error = invalid
                        store.isBlocked(address) -> error = exists
                        store.add(address) -> onDismiss()
                        else -> error = invalid
                    }
                },
            ) { Text(stringResource(R.string.messages_block_sender)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
