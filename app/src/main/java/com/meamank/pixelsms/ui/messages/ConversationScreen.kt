package com.meamank.pixelsms.ui.messages

import androidx.activity.compose.BackHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.messages.BlockedSenderRules
import com.meamank.pixelsms.data.messages.DraftStore
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Calendar
import java.util.TimeZone

@Composable
fun ConversationScreen(
    threadId: Long,
    state: ConversationUiState,
    onBack: () -> Unit,
    onLoadOlder: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    accessBanner: @Composable () -> Unit = {},
    onDeleteThread: () -> Unit = {},
    onMarkUnread: () -> Unit = {},
    archived: Boolean = false,
    onArchive: () -> Unit = {},
    onUnarchive: () -> Unit = {},
    blocked: Boolean = false,
    onBlock: () -> Unit = {},
    onUnblock: () -> Unit = {},
    muted: Boolean = false,
    onMute: () -> Unit = {},
    onUnmute: () -> Unit = {},
    onDeleteMessage: (com.meamank.pixelsms.data.messages.StoredMessage) -> Unit = {},
    onDeleteMessages: (List<com.meamank.pixelsms.data.messages.StoredMessage>) -> Unit = { messages -> messages.forEach(onDeleteMessage) }
) {
    BackHandler(onBack = onBack)
    var deleteThread by remember { mutableStateOf(false) }
    var pendingDeleteMessage by remember { mutableStateOf<ConversationMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ConversationMessage?>(null) }
    val context = LocalContext.current
    val actionStore = remember { MessageActionStore(context) }
    var starred by remember { mutableStateOf(actionStore.starred()) }
    var infoMessage by remember { mutableStateOf<ConversationMessage?>(null) }
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    val selectedMessages = state.page.items.filter { it.identity in selectedKeys }.sortedBy { it.timestampMillis }
    fun forward(text: String, hasAttachments: Boolean = false) {
        if (hasAttachments || text.isBlank()) {
            android.widget.Toast.makeText(context, "Forwarding MMS attachments isn’t supported yet", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (text.length > 16_000) {
            android.widget.Toast.makeText(context, "Select fewer messages to forward", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        context.startActivity(android.content.Intent(context, com.meamank.pixelsms.ui.compose.ComposeSmsActivity::class.java)
            .setAction(android.content.Intent.ACTION_SENDTO).setData(android.net.Uri.parse("smsto:")).putExtra("sms_body", text))
    }
    BackHandler(enabled = selectedKeys.isNotEmpty()) { selectedKeys = emptySet() }
    LaunchedEffect(state.page.items) { selectedKeys = selectedKeys.intersect(state.page.items.map { it.identity }.toSet()) }
    val sender: SmsSendViewModel = viewModel(key = "sms-send-$threadId", factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SmsSendViewModel(context) as T
    })
    val sendState by sender.state.collectAsStateWithLifecycle()
    var subscriptionId by remember { mutableIntStateOf(android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId()) }
    val configuration = LocalConfiguration.current
    val contacts = remember(context) { ContactDirectory.get(context) }
    val contactsVersion by contacts.version.collectAsStateWithLifecycle()
    val messagingSettings = remember(context) { com.meamank.pixelsms.data.prefs.MessagingSettings.get(context) }
    val categorizeMessages by messagingSettings.categorizeMessages.collectAsStateWithLifecycle()
    val showRichAvatars by FinanceContainer.get(context).settings.showRichAvatars.collectAsStateWithLifecycle()
    val conversation = remember(
        state.conversation,
        configuration,
        contactsVersion,
        categorizeMessages,
        showRichAvatars,
    ) {
        state.conversation?.let {
            val mapped = SmsUiMapper.conversation(it, context, contacts, categorize = categorizeMessages)
            if (showRichAvatars) mapped else mapped.copy(photoUri = null)
        }
    }
    val messages = remember(state.page.items, configuration) {
        state.page.items.map { SmsUiMapper.message(it, context) }
    }
    LaunchedEffect(state.page.items, state.readOnly) {
        if (!state.readOnly) {
            val notifier = com.meamank.pixelsms.data.sms.IncomingSmsNotifier(context)
            state.page.items.filter { !it.isOutgoing }.forEach {
                notifier.dismissMessage(android.net.Uri.parse("content://${if (it.transport == com.meamank.pixelsms.data.messages.MessageTransport.SMS) "sms" else "mms"}/${it.id}"))
            }
        }
    }
    val zone = TimeZone.getDefault()
    val groups = remember(messages, zone.id) {
        val calendar = Calendar.getInstance(zone)
        messages.groupBy {
            calendar.timeInMillis = it.timestampMillis
            "${calendar.get(Calendar.ERA)}-${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"
        }
    }
    val listState = rememberLazyListState()
    var followLatest by rememberSaveable(threadId) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .collect { (scrolling, index) -> if (scrolling) followLatest = index == 0 }
    }
    LaunchedEffect(messages.firstOrNull()?.key) {
        if (messages.isNotEmpty() && followLatest) listState.scrollToItem(0)
    }
    LaunchedEffect(listState, state.page.next, state.page.loadingMore, state.page.error) {
        if (state.page.next != null && !state.page.loadingMore && state.page.error == null) {
            snapshotFlow {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 6
            }.distinctUntilChanged().collect { if (it) onLoadOlder() }
        }
    }
    val draftStore = remember(context) { DraftStore.get(context) }
    val savedDraft = remember(threadId) { draftStore.conversationDraft(threadId) }
    var draft by rememberSaveable(threadId) { mutableStateOf(savedDraft?.body.orEmpty()) }
    var attachments by rememberSaveable(threadId, stateSaver = SelectedAttachmentListSaver) {
        mutableStateOf(savedDraft?.attachments.orEmpty().map { it.toSelected() })
    }
    var scheduleOpen by rememberSaveable(threadId) { mutableStateOf(false) }
    val latestDraft by rememberUpdatedState(draft)
    val latestAttachments by rememberUpdatedState(attachments)
    LaunchedEffect(draft, attachments, threadId) {
        if (draft.isBlank() && attachments.isEmpty()) {
            draftStore.clearConversation(threadId)
        } else {
            kotlinx.coroutines.delay(350)
            draftStore.saveConversation(threadId, draft, attachments.map { it.toDraft() })
        }
    }
    DisposableEffect(threadId) {
        onDispose {
            if (latestDraft.isBlank() && latestAttachments.isEmpty()) {
                draftStore.clearConversation(threadId)
            } else {
                draftStore.saveConversation(
                    threadId,
                    latestDraft,
                    latestAttachments.map { it.toDraft() },
                )
            }
        }
    }
    val attachmentPicker = rememberAttachmentPicker { picked ->
        attachments = (attachments + picked).distinctBy { it.uri }
            .take(com.meamank.pixelsms.data.messages.MAX_MESSAGE_ATTACHMENTS)
    }
    val recipients = conversation?.addresses.orEmpty()
    val canAddressReply = recipients.isNotEmpty() &&
        recipients.size <= com.meamank.pixelsms.data.messages.MAX_MESSAGE_RECIPIENTS &&
        recipients.all(::isSmsRecipient)
    LaunchedEffect(sendState.submitted?.sequence) {
        sendState.submitted?.let {
            if (draft == it.body) draft = ""
            attachments = emptyList()
            draftStore.clearConversation(threadId)
            followLatest = true
            sender.clearResult()
        }
    }


    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                ConversationTopBar(
                    conversation = conversation,
                    onBack = onBack,
                    enabled = !state.readOnly && !state.actionBusy,
                    onDelete = { deleteThread = true },
                    onMarkUnread = onMarkUnread,
                    archived = archived,
                    onArchive = onArchive,
                    onUnarchive = onUnarchive,
                    blocked = blocked,
                    onBlock = onBlock,
                    onUnblock = onUnblock,
                    muted = muted,
                    onMute = onMute,
                    onUnmute = onUnmute,
                )
                Box(Modifier.padding(horizontal = 16.dp)) { accessBanner() }
                if (selectedKeys.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${selectedKeys.size} selected", Modifier.weight(1f).padding(start = 16.dp))
                    ActionIcon(R.drawable.copy, "Copy selected", {
                        com.meamank.pixelsms.core.util.MessageClipboard.copy(context, "Messages", selectedMessages.joinToString("\n\n") { it.body.orEmpty() })
                        selectedKeys = emptySet()
                    })
                    ActionIcon(R.drawable.forward, "Forward selected", { forward(selectedMessages.joinToString("\n\n") { it.body.orEmpty() }, selectedMessages.any { it.attachments.isNotEmpty() }); selectedKeys = emptySet() })
                    ActionIcon(R.drawable.delete, "Delete selected", { confirmDeleteSelected = true }, !state.readOnly && !state.actionBusy)
                    ActionIcon(R.drawable.close, "Clear selection", { selectedKeys = emptySet() })
                }
                state.actionError?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
            }
        },
        bottomBar = {
            Column {
                if (canAddressReply && !state.notFound && !state.readOnly) {
                    SmsSimSelector({ subscriptionId = it }, enabled = !sendState.sending)
                    sendState.error?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error) }
                    ConversationComposer(
                        draft = draft,
                        onDraftChange = { draft = it },
                        onSend = {
                            if (archived) onUnarchive()
                            sender.send(
                                recipients = recipients,
                                body = draft,
                                attachments = attachments.map { it.toOutgoing() },
                                subscriptionId = subscriptionId,
                            )
                        },
                        inputEnabled = !sendState.sending,
                        sendEnabled = !sendState.sending && subscriptionId >= 0 && subscriptionId != Int.MAX_VALUE,
                        attachments = attachments,
                        attachmentPicker = attachmentPicker,
                        onRemoveAttachment = { attachments = attachments - it },
                        onSchedule = {
                            if (attachments.isNotEmpty()) {
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_schedule_no_attachments),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                scheduleOpen = true
                            }
                        },
                        scheduleEnabled = draft.isNotBlank() && !sendState.sending &&
                            subscriptionId >= 0 && subscriptionId != Int.MAX_VALUE,
                    )
                } else Text(stringResource(if (state.readOnly) R.string.messages_read_only_reply else R.string.messages_no_reply),
                    modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    ) { padding ->
        // Index zero is the newest message at the bottom. Older-page appends keep existing
        // message keys/indices stable, so loading old history cannot move the reading anchor.
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("conversation-history"), state = listState, reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom), contentPadding = PaddingValues(16.dp)
        ) {
            groups.forEach { (day, dayMessages) ->
                items(dayMessages, key = { "message-${it.key}" }) { message ->
                    fun toggleSelection() {
                        selectedKeys = if (message.key in selectedKeys) selectedKeys - message.key else selectedKeys + message.key
                    }
                    MessageBubble(message,
                        onLongClick = { if (selectedKeys.isNotEmpty()) toggleSelection() else selectedMessage = message },
                        onClick = { if (selectedKeys.isNotEmpty()) toggleSelection() },
                        selected = message.key in selectedKeys, starred = MessageActionStore.reference(message) in starred,
                        actionPopup = {
                            if (selectedMessage?.key == message.key) MessageActionPopup(message.isOutgoing,
                                starred = MessageActionStore.reference(message) in starred, reminderEnabled = !state.readOnly,
                                onDismiss = { selectedMessage = null },
                                onCopy = { com.meamank.pixelsms.core.util.MessageClipboard.copy(context, "Message", message.body); selectedMessage = null },
                                onForward = { forward(message.body, message.attachments.isNotEmpty()); selectedMessage = null },
                                onReminder = {
                                    selectedMessage = null
                                    val manager = androidx.core.app.NotificationManagerCompat.from(context)
                                    if (!manager.areNotificationsEnabled()) android.widget.Toast.makeText(context, "Enable PixelSMS notifications to receive reminders", android.widget.Toast.LENGTH_LONG).show()
                                    else MessageReminders.pickTime(context, message) { time ->
                                        android.widget.Toast.makeText(context, "Reminder set for ${AppDateTimeFormatter.formatDate(context, time)} ${AppDateTimeFormatter.formatTime(context, time)}", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                },
                                onStar = { starred = actionStore.toggleStar(MessageActionStore.reference(message)); selectedMessage = null },
                                onSelect = { selectedKeys = setOf(message.key); selectedMessage = null },
                                onInfo = { infoMessage = message; selectedMessage = null },
                                onDelete = { pendingDeleteMessage = message; selectedMessage = null },
                                deleteEnabled = !state.readOnly && !state.actionBusy)
                        })
                }
                item(key = "date-$day") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text(AppDateTimeFormatter.formatHistoryDate(context, dayMessages.first().timestampMillis),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state.page.initialLoading || state.page.loadingMore || (state.headerLoading && messages.isEmpty())) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
            val error = state.page.error ?: state.headerError
            if (error != null) item(key = "error") { MessageLoadErrorCard(error, onRetry) }
            if (!state.page.initialLoading && !state.headerLoading && messages.isEmpty() && error == null) {
                item(key = "empty") {
                    Text(stringResource(if (state.readOnly) R.string.messages_read_only_history
                        else if (state.notFound) R.string.messages_thread_deleted else R.string.messages_empty_history),
                        modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.page.next != null && !state.page.loadingMore && !state.page.refreshing && error == null) {
                item(key = "older") {
                    TextButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.messages_load_older))
                    }
                }
            }
        }
    }
    if (deleteThread) AlertDialog(onDismissRequest = { deleteThread = false },
        title = { Text("Delete conversation?") },
        text = { Text("All SMS and MMS in this conversation will be permanently deleted from this phone.") },
        confirmButton = { TextButton(onClick = { deleteThread = false; onDeleteThread() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleteThread = false }) { Text("Cancel") } })
    pendingDeleteMessage?.let { message ->
        AlertDialog(onDismissRequest = { pendingDeleteMessage = null }, title = { Text("Delete message?") },
            text = { Text("This message will be permanently deleted from this phone.") },
            confirmButton = { TextButton(onClick = {
                state.page.items.firstOrNull { it.identity == message.key }?.let(onDeleteMessage)
                pendingDeleteMessage = null
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDeleteMessage = null }) { Text("Cancel") } })
    }
    infoMessage?.let { MessageDetailsSheet(it, conversation?.address.orEmpty()) { infoMessage = null } }
    if (scheduleOpen) {
        ScheduleSendDialog(
            onDismiss = { scheduleOpen = false },
            onConfirm = { scheduledAt ->
                if (draft.isNotBlank() && recipients.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    val scheduled = com.meamank.pixelsms.data.messages.ScheduledMessage(
                        id = java.util.UUID.randomUUID().toString(),
                        recipients = recipients,
                        body = draft,
                        subscriptionId = subscriptionId,
                        scheduledAtMillis = scheduledAt,
                        createdAtMillis = now,
                    )
                    val store = com.meamank.pixelsms.data.messages.ScheduledMessageStore.get(context)
                    store.add(scheduled)
                    com.meamank.pixelsms.data.messages.ScheduledSendScheduler.schedule(context, scheduled)
                    draftStore.clearConversation(threadId)
                    draft = ""
                    scheduleOpen = false
                    val label = AppDateTimeFormatter.formatDate(context, scheduledAt) + " " +
                        AppDateTimeFormatter.formatTime(context, scheduledAt)
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.messages_scheduled_toast, label),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }
    if (confirmDeleteSelected) AlertDialog(onDismissRequest = { confirmDeleteSelected = false },
        title = { Text("Delete ${selectedKeys.size} messages?") }, text = { Text("These messages will be permanently deleted from this phone.") },
        confirmButton = { TextButton(onClick = {
            onDeleteMessages(selectedMessages); selectedKeys = emptySet(); confirmDeleteSelected = false
        }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("Cancel") } })


}

@Composable
private fun ConversationTopBar(conversation: MessageConversation?, onBack: () -> Unit,
    enabled: Boolean, onDelete: () -> Unit, onMarkUnread: () -> Unit,
    archived: Boolean = false, onArchive: () -> Unit = {}, onUnarchive: () -> Unit = {},
    blocked: Boolean = false, onBlock: () -> Unit = {}, onUnblock: () -> Unit = {},
    muted: Boolean = false, onMute: () -> Unit = {}, onUnmute: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val numberCopied = stringResource(R.string.messages_number_copied)
    TopAppBar(
        actions = {
            Box {
                IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.more_vert), "More options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Mark unread") }, enabled = enabled && conversation != null,
                        onClick = { menu = false; onMarkUnread() })
                    val copyableAddress = conversation?.addresses?.singleOrNull()
                        ?.takeIf { BlockedSenderRules.keyOf(it)?.startsWith("phone:") == true }
                    if (copyableAddress != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.messages_copy_number)) },
                            onClick = {
                                menu = false
                                com.meamank.pixelsms.core.util.MessageClipboard.copy(
                                    context,
                                    "Phone number",
                                    copyableAddress,
                                )
                                android.widget.Toast.makeText(
                                    context,
                                    numberCopied,
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(if (archived) R.string.messages_unarchive else R.string.messages_menu_archive))
                        },
                        enabled = enabled && conversation != null,
                        onClick = {
                            menu = false
                            if (archived) onUnarchive() else onArchive()
                        },
                    )
                    if (conversation?.addresses?.size == 1) {
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(
                                    if (blocked) R.string.messages_unblock_sender
                                    else R.string.messages_block_sender,
                                ))
                            },
                            enabled = enabled,
                            onClick = {
                                menu = false
                                if (blocked) onUnblock() else onBlock()
                            },
                        )
                    }
                    if (conversation?.addresses?.size == 1) {
                        DropdownMenuItem(
                            text = {
                                Text(stringResource(
                                    if (muted) R.string.messages_unmute_sender
                                    else R.string.messages_mute_sender,
                                ))
                            },
                            enabled = enabled,
                            onClick = {
                                menu = false
                                if (muted) onUnmute() else onMute()
                            },
                        )
                    }
                    DropdownMenuItem(text = { Text("Delete conversation") }, enabled = enabled && conversation != null,
                        onClick = { menu = false; onDelete() })
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back), stringResource(R.string.sms_compose_back))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (conversation != null) ConversationAvatar(conversation.address, conversation.sender, conversation.photoUri)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(conversation?.sender ?: stringResource(R.string.messages_conversation),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(conversation?.category?.label ?: stringResource(R.string.messages_sms_mms),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    )
}
