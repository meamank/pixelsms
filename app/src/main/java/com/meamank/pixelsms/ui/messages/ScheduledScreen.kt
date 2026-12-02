package com.meamank.pixelsms.ui.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.messages.ScheduledMessage
import com.meamank.pixelsms.data.messages.ScheduledMessageState
import com.meamank.pixelsms.data.messages.ScheduledMessageStore
import com.meamank.pixelsms.data.messages.ScheduledSendScheduler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val store = remember(context) { ScheduledMessageStore.get(context) }
    val version by store.version.collectAsStateWithLifecycle()
    val contacts = remember(context) { ContactDirectory.get(context) }
    val contactsVersion by contacts.version.collectAsStateWithLifecycle()
    val messages = remember(version, contactsVersion) { store.all() }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.messages_scheduled_title),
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (messages.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.messages_scheduled_empty),
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.messages_scheduled_empty_hint),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    ScheduledMessageRow(
                        message = message,
                        recipientLabel = message.recipients
                            .map { address -> contacts.contactFor(address)?.name ?: address }
                            .joinToString(", "),
                        onRemove = {
                            if (message.state == ScheduledMessageState.PENDING) {
                                ScheduledSendScheduler.cancel(context, message.id)
                            }
                            store.remove(message.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduledMessageRow(
    message: ScheduledMessage,
    recipientLabel: String,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val failed = message.state == ScheduledMessageState.FAILED
    ListItem(
        headlineContent = {
            Text(recipientLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    message.body.lineSequence().firstOrNull(String::isNotBlank).orEmpty(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(
                        R.string.messages_scheduled_for,
                        AppDateTimeFormatter.formatDate(context, message.scheduledAtMillis) + " " +
                            AppDateTimeFormatter.formatTime(context, message.scheduledAtMillis),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (failed) {
                    Text(
                        stringResource(R.string.messages_scheduled_failed) +
                            message.error?.let { ": $it" }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        leadingContent = {
            Icon(
                if (failed) Icons.Outlined.ErrorOutline else Icons.Outlined.Schedule,
                contentDescription = null,
                tint = if (failed) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(
                        if (failed) R.string.messages_scheduled_dismiss
                        else R.string.messages_scheduled_cancel,
                    ),
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    )
}
