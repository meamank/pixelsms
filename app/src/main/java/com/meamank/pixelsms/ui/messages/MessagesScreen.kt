package com.meamank.pixelsms.ui.messages

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.data.messages.StoredThread
import com.meamank.pixelsms.data.messages.ThreadKey
import com.meamank.pixelsms.ui.components.SwipeDismissSnackbarHost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.appDetailsSettingsIntent
import com.meamank.pixelsms.core.util.findActivity
import com.meamank.pixelsms.core.util.hasPermission
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.contacts.ContactKeys
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.messages.ArchiveStore
import com.meamank.pixelsms.data.messages.BlockedSenderStore
import com.meamank.pixelsms.data.messages.DraftStore

@Composable
fun MessagesScreen(
    state: MessagePageState<StoredThread, ThreadKey>,
    onConversationClick: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier,
    accessBanner: @Composable () -> Unit = {},
    readOnly: Boolean = false,
    searchState: MessagesViewModel.SearchState = MessagesViewModel.SearchState(),
    onSearch: (String) -> Unit = {},
    onNewMessage: () -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    onArchive: () -> Unit = {},
    onBlocked: () -> Unit = {},
    onScheduled: () -> Unit = {},
    onToggleRead: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteThread: (Long) -> Unit = {},
    onMarkThreadsRead: (Set<Long>) -> Unit = {},
    onSettings: () -> Unit = {}
){
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val contacts = remember(context) { ContactDirectory.get(context) }
    val contactsVersion by contacts.version.collectAsStateWithLifecycle()
    val archive = remember(context) { ArchiveStore.get(context) }
    val archiveVersion by archive.version.collectAsStateWithLifecycle()
    val blocked = remember(context) { BlockedSenderStore.get(context) }
    val blockedVersion by blocked.version.collectAsStateWithLifecycle()
    val drafts = remember(context) { DraftStore.get(context) }
    val draftVersion by drafts.version.collectAsStateWithLifecycle()
    val financeSettings = remember(context) { FinanceContainer.get(context).settings }
    val showRichAvatars by financeSettings.showRichAvatars.collectAsStateWithLifecycle()
    val messagingSettings = remember(context) {
        com.meamank.pixelsms.data.prefs.MessagingSettings.get(context)
    }
    val categorizeMessages by messagingSettings.categorizeMessages.collectAsStateWithLifecycle()
    val conversations = remember(
        state.items,
        configuration,
        contactsVersion,
        draftVersion,
        categorizeMessages,
        showRichAvatars,
    ) {
        state.items.map { thread ->
            var conversation = SmsUiMapper.conversation(
                thread, context, contacts, categorize = categorizeMessages,
            )
            if (!showRichAvatars) conversation = conversation.copy(photoUri = null)
            val draft = drafts.conversationDraft(thread.id)
            if (draft == null) conversation else conversation.copy(preview = draft.asPreview(context))
        }
    }
    // Entries whose thread gained a newer message are stale; clean them up so
    // the preference set does not grow forever.
    LaunchedEffect(state.items, archiveVersion) { archive.prune(state.items) }
    val contactsPrefs = remember(context) {
        context.getSharedPreferences(CONTACTS_PREFERENCES, Context.MODE_PRIVATE)
    }
    val activity = remember(context) { context.findActivity() }
    var contactsAsked by remember {
        mutableStateOf(contactsPrefs.getBoolean(CONTACTS_PROMPTED, false))
    }
    var contactsGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.READ_CONTACTS)) }
    var contactsDismissed by rememberSaveable { mutableStateOf(false) }
    val contactsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            contactsGranted = granted
            contactsAsked = true
            contactsPrefs.edit().putBoolean(CONTACTS_PROMPTED, true).apply()
            if (granted) contacts.reload()
        }
    val contactsBlocked =
        contactsAsked &&
            activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
    val hasPhoneThreads = remember(state.items) {
        state.items.any { thread -> thread.addresses.any(ContactKeys::isLookupNumber) }
    }
    // One automatic ask, only once the inbox actually contains a phone number
    // a contact could match. The banner below is the fallback after a denial.
    LaunchedEffect(hasPhoneThreads, contactsGranted, contactsAsked) {
        if (hasPhoneThreads && !contactsGranted && !contactsAsked) {
            contactsAsked = true
            contactsPrefs.edit().putBoolean(CONTACTS_PROMPTED, true).apply()
            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }
    // Grants or revocations made through Android settings while the app was
    // in the background must refresh the directory without a restart.
    LifecycleResumeEffect(Unit) {
        val granted = context.hasPermission(Manifest.permission.READ_CONTACTS)
        if (granted != contactsGranted) {
            contactsGranted = granted
            contacts.reload()
            if (!granted) contactsDismissed = false
        }
        onPauseOrDispose { }
    }
    val requestContacts: () -> Unit = {
        if (contactsBlocked) {
            context.startActivity(context.appDetailsSettingsIntent())
        } else {
            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }
    val selectedCategory = rememberSaveable { mutableStateOf(MessageCategory.All) }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf(searchState.query) }
    var selectedConversations by remember {
        mutableStateOf<Map<Long, MessageConversation>>(emptyMap())
    }
    val selectedIds = selectedConversations.keys
    val activeCategory = if (categorizeMessages) selectedCategory.value else MessageCategory.All
    val searchResults = remember(
        searchState.items,
        configuration,
        contactsVersion,
        blockedVersion,
        draftVersion,
        categorizeMessages,
        showRichAvatars,
    ) {
        searchState.items.map { thread ->
            var conversation = SmsUiMapper.conversation(
                thread, context, contacts, categorize = categorizeMessages,
            )
            if (!showRichAvatars) conversation = conversation.copy(photoUri = null)
            val draft = drafts.conversationDraft(thread.id)
            if (draft == null) conversation
            else conversation.copy(preview = draft.asPreview(context))
        }.filterNot { blocked.isThreadBlocked(it.addresses) }
    }
    // Category membership and ordering are computed once per data change and
    // then reused for that filter. Switching to Promotions (or any chip) no
    // longer re-sorts the list or reshuffles its rows on every visit.
    val filteredByCategory = remember(
        conversations,
        unreadOnly,
        archiveVersion,
        blockedVersion,
    ) {
        mutableMapOf<MessageCategory, List<MessageConversation>>()
    }
    val filteredConversations = filteredByCategory.getOrPut(activeCategory) {
        conversations.filter { conversation ->
            (activeCategory == MessageCategory.All ||
                conversation.category == activeCategory) &&
                (!unreadOnly || conversation.isUnread) &&
                !archive.isArchived(conversation.id, conversation.timestampMillis) &&
                !blocked.isThreadBlocked(conversation.addresses)
        }.sortedByDescending { it.timestampMillis }
    }
    val visibleConversations = if (query.isNotBlank()) searchResults else filteredConversations
    val knownById = remember(conversations, searchResults) {
        (conversations + searchResults).associateBy { it.id }
    }
    val toggleSelection: (MessageConversation) -> Unit = { conversation ->
        selectedConversations = if (conversation.id in selectedConversations) {
            selectedConversations - conversation.id
        } else {
            selectedConversations + (conversation.id to conversation)
        }
    }
    val rowClick: (Long) -> Unit = { id ->
        if (selectedConversations.isEmpty()) {
            onConversationClick(id)
        } else {
            knownById[id]?.let(toggleSelection)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<MessageConversation?>(null) }
    var bulkDelete by remember { mutableStateOf<List<MessageConversation>?>(null) }
    val archiveSelected: () -> Unit = {
        val items = selectedConversations.values.toList()
        if (items.isNotEmpty()) {
            items.forEach { archive.archive(it.id, it.timestampMillis) }
            selectedConversations = emptyMap()
            scope.launch {
                val message = if (items.size == 1) {
                    context.getString(R.string.messages_archived_toast)
                } else {
                    context.resources.getQuantityString(
                        R.plurals.messages_archived_count,
                        items.size,
                        items.size,
                    )
                }
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = context.getString(R.string.messages_undo),
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    items.forEach { archive.unarchive(it.id) }
                }
            }
        }
    }
    val archiveSwipe: (MessageConversation) -> Unit = { conversation ->
        archive.archive(conversation.id, conversation.timestampMillis)
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = context.getString(R.string.messages_archived_toast),
                actionLabel = context.getString(R.string.messages_undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) archive.unarchive(conversation.id)
        }
    }
    val feedbackUnavailable = stringResource(R.string.messages_feedback_unavailable)
    val inviteChooserTitle = stringResource(R.string.messages_menu_invite_friends)
    val inviteText = stringResource(R.string.messages_invite_text)
    val feedbackSubject = stringResource(R.string.messages_feedback_subject)
    val shareInvite: () -> Unit = {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, inviteText)
        }
        runCatching { context.startActivity(Intent.createChooser(send, inviteChooserTitle)) }
    }
    val sendFeedback: () -> Unit = {
        val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_SUBJECT, feedbackSubject)
        }
        try {
            context.startActivity(mail)
        } catch (_: Exception) {
            scope.launch { snackbarHostState.showSnackbar(feedbackUnavailable) }
        }
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SwipeDismissSnackbarHost(snackbarHostState, Modifier.padding(bottom = 72.dp)) },
        topBar = {
            if (selectedConversations.isNotEmpty()) {
                SelectionTopBar(
                    count = selectedConversations.size,
                    hasUnread = selectedConversations.values.any { it.isUnread },
                    onClose = { selectedConversations = emptyMap() },
                    onMarkRead = {
                        onMarkThreadsRead(selectedConversations.keys)
                        selectedConversations = emptyMap()
                    },
                    onSelectAll = {
                        selectedConversations = visibleConversations.associateBy { it.id }
                    },
                    onArchive = archiveSelected,
                    onDelete = { bulkDelete = selectedConversations.values.toList() },
                )
            } else {
                var menu by remember { mutableStateOf(false) }
                MessagesTopBar {
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = stringResource(R.string.messages_more_options),
                            )
                        }
                        MessagesOverflowMenu(
                            expanded = menu,
                            unreadOnly = unreadOnly,
                            actionsEnabled = !readOnly,
                            onDismiss = { menu = false },
                            onToggleUnreadOnly = { unreadOnly = !unreadOnly },
                            onMarkAllRead = {
                                menu = false
                                onMarkAllRead()
                            },
                            onRefresh = {
                                menu = false
                                onRetry()
                            },
                            onArchive = {
                                menu = false
                                onArchive()
                            },
                            onBlocked = {
                                menu = false
                                onBlocked()
                            },
                            onScheduled = {
                                menu = false
                                onScheduled()
                            },
                            onInviteFriends = {
                                menu = false
                                shareInvite()
                            },
                            onFeedback = {
                                menu = false
                                sendFeedback()
                            },
                            onSettings = {
                                menu = false
                                onSettings()
                            },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (!readOnly && selectedIds.isEmpty()) ExtendedFloatingActionButton(onClick = onNewMessage, icon = {
                Icon(painterResource(R.drawable.chat), null)
            }, text = { Text("New message") })
        }
    ){innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                space = 8.dp
            ),
            horizontalAlignment = Alignment.CenterHorizontally
        ){
            accessBanner()
            if (!contactsGranted && contactsAsked && !contactsDismissed) {
                ContactsAccessBanner(
                    needsSettings = contactsBlocked,
                    onAllow = requestContacts,
                    onDismiss = { contactsDismissed = true },
                )
            }
            LaunchedEffect(query, readOnly) { onSearch(query) }
            MessageSearchField(query, { query = it })
            if (query.isNotBlank()) {
                Text(if (searchState.loadedOnly) "Searching loaded conversations only"
                    else if (searchState.loading) "Searching message history…"
                    else if (searchState.error) "Search failed. Edit your search to try again."
                    else if (searchState.items.size >= 100) "Showing the first 100 matching conversations"
                    else "${searchState.items.size} matching conversations", style = MaterialTheme.typography.bodySmall)
                ConversationList(
                    searchResults,
                    rowClick,
                    Modifier.weight(1f).fillMaxWidth(),
                    loading = searchState.loading,
                    emptyText = "No matching messages",
                    selectedIds = selectedIds,
                    onRowLongClick = toggleSelection,
                )
                return@Column
            }
            if (categorizeMessages) {
                MessageCategoryFilters(
                    selectedCategory = selectedCategory.value,
                    onSelectedCategory = { category ->
                        selectedCategory.value = category
                    },
                )
            }
            // A filter may have no matches in the already-loaded window even though
            // older conversations do. Keep paging until it finds something or the
            // inbox is exhausted, so a category/unread filter is not a dead end.
            LaunchedEffect(
                activeCategory,
                unreadOnly,
                archiveVersion,
                state.items.size,
                state.next,
                state.loadingMore,
                state.error,
            ) {
                if ((activeCategory != MessageCategory.All || unreadOnly) &&
                    filteredConversations.isEmpty() &&
                    state.next != null && !state.loadingMore && !state.initialLoading && state.error == null
                ) {
                    onLoadMore()
                }
            }
            ConversationList(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                filteredConversations = filteredConversations,
                onConversationClick = rowClick,
                listState = listState,
                loading = state.initialLoading || state.loadingMore,
                refreshing = state.refreshing,
                error = state.error,
                hasMore = state.next != null,
                onLoadMore = onLoadMore,
                onRetry = onRetry,
                onToggleRead = if (readOnly) null else { conversation ->
                    onToggleRead(conversation.id, conversation.isUnread)
                },
                onArchive = if (readOnly) null else archiveSwipe,
                onDelete = if (readOnly) null else { conversation ->
                    pendingDelete = conversation
                },
                selectedIds = selectedIds,
                onRowLongClick = toggleSelection,
                emptyText = when {
                    unreadOnly -> stringResource(R.string.messages_empty_unread)
                    selectedCategory.value != MessageCategory.All ->
                        stringResource(R.string.messages_empty_category)
                    conversations.isNotEmpty() &&
                        conversations.all { blocked.isThreadBlocked(it.addresses) } ->
                        stringResource(R.string.messages_empty_all_blocked)
                    conversations.isNotEmpty() -> stringResource(R.string.messages_empty_all_archived)
                    readOnly -> stringResource(R.string.messages_read_only_empty)
                    else -> stringResource(R.string.messages_empty_inbox)
                }
            )
        }
    }
    pendingDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.messages_delete_conversation_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.messages_delete_conversation_body,
                        conversation.sender,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteThread(conversation.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.messages_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    bulkDelete?.let { items ->
        AlertDialog(
            onDismissRequest = { bulkDelete = null },
            title = {
                Text(
                    stringResource(
                        if (items.size == 1) R.string.messages_delete_conversation_title
                        else R.string.messages_delete_conversations_title,
                    ),
                )
            },
            text = {
                Text(
                    if (items.size == 1) {
                        stringResource(
                            R.string.messages_delete_conversation_body,
                            items.first().sender,
                        )
                    } else {
                        pluralStringResource(
                            R.plurals.messages_delete_conversations_body,
                            items.size,
                            items.size,
                        )
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    items.forEach { onDeleteThread(it.id) }
                    selectedConversations = emptyMap()
                    bulkDelete = null
                }) {
                    Text(
                        text = stringResource(R.string.messages_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { bulkDelete = null }) {
                    Text(stringResource(R.string.reminders_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    count: Int,
    hasUnread: Boolean,
    onClose: () -> Unit,
    onMarkRead: () -> Unit,
    onSelectAll: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.messages_selected_count, count),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.messages_clear_selection),
                )
            }
        },
        actions = {
            if (hasUnread) {
                IconButton(onClick = onMarkRead) {
                    Icon(
                        Icons.Outlined.DoneAll,
                        contentDescription = stringResource(R.string.messages_mark_read),
                    )
                }
            }
            IconButton(onClick = onSelectAll) {
                Icon(
                    Icons.Outlined.SelectAll,
                    contentDescription = stringResource(R.string.messages_select_all),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(
                        painterResource(R.drawable.more_vert),
                        contentDescription = stringResource(R.string.messages_more_options),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.messages_menu_archive)) },
                        leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                        onClick = {
                            menu = false
                            onArchive()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.messages_delete)) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesTopBar(actions: @Composable RowScope.() -> Unit) {
    TopAppBar(
        title = {
            Text(
                text = "Messages",
                style = MaterialTheme.typography.headlineMedium
            )
        },
        actions = actions,
    )
}

@Composable
private fun MessagesOverflowMenu(
    expanded: Boolean,
    unreadOnly: Boolean,
    actionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onToggleUnreadOnly: () -> Unit,
    onMarkAllRead: () -> Unit,
    onRefresh: () -> Unit,
    onArchive: () -> Unit,
    onBlocked: () -> Unit,
    onScheduled: () -> Unit,
    onInviteFriends: () -> Unit,
    onFeedback: () -> Unit,
    onSettings: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.messages_menu_unread_only)) },
            onClick = onToggleUnreadOnly,
            leadingIcon = { Icon(Icons.Outlined.MarkEmailUnread, contentDescription = null) },
            trailingIcon = {
                Checkbox(
                    checked = unreadOnly,
                    onCheckedChange = null,
                    modifier = Modifier.size(20.dp),
                )
            },
        )
        MessagesMenuItem(
            labelRes = R.string.messages_menu_mark_all_read,
            icon = Icons.Outlined.DoneAll,
            onClick = onMarkAllRead,
            enabled = actionsEnabled,
        )
        MessagesMenuItem(
            labelRes = R.string.messages_menu_refresh,
            icon = Icons.Outlined.Refresh,
            onClick = onRefresh,
            enabled = actionsEnabled,
        )
        MessagesMenuItem(R.string.messages_menu_archive, Icons.Outlined.Archive, onArchive)
        MessagesMenuItem(R.string.messages_menu_blocked, Icons.Outlined.Block, onBlocked)
        MessagesMenuItem(R.string.messages_menu_scheduled, Icons.Outlined.Schedule, onScheduled)
        MessagesMenuItem(R.string.messages_menu_invite_friends, Icons.Outlined.PersonAdd, onInviteFriends)
        MessagesMenuItem(R.string.messages_menu_feedback, Icons.Outlined.Feedback, onFeedback)
        MessagesMenuItem(R.string.messages_menu_settings, Icons.Outlined.Settings, onSettings)
    }
}

@Composable
private fun MessagesMenuItem(
    labelRes: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null) },
        enabled = enabled,
    )
}

@Composable
private fun MessageSearchField(query: String, onQueryChange: (String) -> Unit) {
    TextField(value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search messages") }, singleLine = true, shape = RoundedCornerShape(50),
        leadingIcon = { Icon(painterResource(R.drawable.search), null) },
        trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { onQueryChange("") }) { Text("Clear") } },
        colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
}

enum class MessageCategory(
    val label: String
){
    All("All"),
    Personal("Personal"),
    Transactions("Transactions"),
    Promotions("Promotions")
}

@Composable
private fun MessageCategoryFilters(
    selectedCategory: MessageCategory,
    onSelectedCategory: (MessageCategory) -> Unit,
    modifier: Modifier = Modifier
){
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(MessageCategory.entries, key = { it.name }) { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { onSelectedCategory(category) },
                label = {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                },
                shapes = FilterChipDefaults.shapes(),
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                border = null,
            )
        }
    }
}

@Composable
fun ConversationList(
    filteredConversations: List<MessageConversation>,
    onConversationClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    loading: Boolean = false,
    refreshing: Boolean = false,
    error: MessageLoadError? = null,
    hasMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    onRetry: () -> Unit = {},
    emptyText: String = "",
    loadingText: String? = null,
    rowAction: (@Composable (MessageConversation) -> Unit)? = null,
    onToggleRead: ((MessageConversation) -> Unit)? = null,
    onArchive: ((MessageConversation) -> Unit)? = null,
    onDelete: ((MessageConversation) -> Unit)? = null,
    selectedIds: Set<Long> = emptySet(),
    onRowLongClick: ((MessageConversation) -> Unit)? = null,
){
    LaunchedEffect(listState, hasMore, loading, error, filteredConversations.size) {
        if (hasMore && !loading && error == null && filteredConversations.isNotEmpty()) {
            snapshotFlow {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 6
            }.distinctUntilChanged().collect { if (it) onLoadMore() }
        }
    }
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {

        itemsIndexed(
            items = filteredConversations,
            key = {_, conversation -> conversation.id}
        ){index, conversation ->

            val rowShape = when{
                filteredConversations.size == 1 ->
                    RoundedCornerShape(26.dp)

                index == 0 ->
                    RoundedCornerShape(
                        topStart = 26.dp,
                        topEnd = 26.dp,
                        bottomStart = 5.dp,
                        bottomEnd = 5.dp
                    )

                index == filteredConversations.lastIndex ->
                    RoundedCornerShape(
                        topStart = 5.dp,
                        topEnd = 5.dp,
                        bottomStart = 26.dp,
                        bottomEnd = 26.dp
                    )
                else -> RoundedCornerShape(5.dp)
            }

            val row: @Composable () -> Unit = {
                ConversationRow(
                    conversation = conversation,
                    shape = rowShape,
                    onClick = {
                        onConversationClick(conversation.id)
                    },
                    onLongClick = onRowLongClick?.let { action ->
                        { action(conversation) }
                    },
                    selected = conversation.id in selectedIds,
                    trailingContent = rowAction?.let { action ->
                        { action(conversation) }
                    },
                )
            }
            if (onToggleRead != null || onArchive != null || onDelete != null) {
                SwipeActionRow(
                    unread = conversation.isUnread,
                    shape = rowShape,
                    onToggleRead = { onToggleRead?.invoke(conversation) },
                    onArchive = { onArchive?.invoke(conversation) },
                    onDelete = { onDelete?.invoke(conversation) },
                ) { row() }
            } else {
                row()
            }

        }
        if (loading || refreshing) item(key = "loading") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator()
                loadingText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (error != null) item(key = "error") { MessageLoadErrorCard(error, onRetry) }
        if (filteredConversations.isEmpty() && !loading && error == null) item(key = "empty") {
            Text(emptyText, modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (hasMore && !loading && !refreshing && error == null) item(key = "more") {
            Button(onClick = onLoadMore, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(stringResource(R.string.messages_load_more))
            }
        }
    }
}

private const val CONTACTS_PREFERENCES = "messages-preferences"
private const val CONTACTS_PROMPTED = "contacts_permission_prompted"

@Composable
internal fun MessageLoadErrorCard(error: MessageLoadError, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (error == MessageLoadError.ACCESS) R.string.messages_access_error else R.string.messages_load_error))
        Button(onClick = onRetry) { Text(stringResource(R.string.messages_retry)) }
    }
}
