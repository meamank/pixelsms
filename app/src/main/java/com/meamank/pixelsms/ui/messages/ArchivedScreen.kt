package com.meamank.pixelsms.ui.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.messages.ArchiveStore
import com.meamank.pixelsms.data.messages.BlockedSenderStore
import com.meamank.pixelsms.data.messages.DraftStore
import com.meamank.pixelsms.data.messages.StoredThread
import com.meamank.pixelsms.data.messages.ThreadKey

/** Archived conversations, ordered like the inbox but with an unarchive action per row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedScreen(
    state: MessagePageState<StoredThread, ThreadKey>,
    onBack: () -> Unit,
    onConversationClick: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val archive = remember(context) { ArchiveStore.get(context) }
    val archiveVersion by archive.version.collectAsStateWithLifecycle()
    val blocked = remember(context) { BlockedSenderStore.get(context) }
    val blockedVersion by blocked.version.collectAsStateWithLifecycle()
    val drafts = remember(context) { DraftStore.get(context) }
    val draftVersion by drafts.version.collectAsStateWithLifecycle()
    val messagingSettings = remember(context) { com.meamank.pixelsms.data.prefs.MessagingSettings.get(context) }
    val categorizeMessages by messagingSettings.categorizeMessages.collectAsStateWithLifecycle()
    val showRichAvatars by FinanceContainer.get(context).settings.showRichAvatars.collectAsStateWithLifecycle()
    val contacts = remember(context) { ContactDirectory.get(context) }
    val contactsVersion by contacts.version.collectAsStateWithLifecycle()
    val archived = remember(
        state.items,
        configuration,
        contactsVersion,
        archiveVersion,
        blockedVersion,
        draftVersion,
        categorizeMessages,
        showRichAvatars,
    ) {
        state.items.filter(archive::isArchived)
            .filterNot { blocked.isThreadBlocked(it.addresses) }
            .map { thread ->
                var conversation = SmsUiMapper.conversation(
                    thread, context, contacts, categorize = categorizeMessages,
                )
                if (!showRichAvatars) conversation = conversation.copy(photoUri = null)
                val draft = drafts.conversationDraft(thread.id)
                if (draft == null) conversation
                else conversation.copy(preview = draft.asPreview(context))
            }
            .sortedByDescending { it.timestampMillis }
    }
    // Archived threads can be far back in the page history. Keep paging until
    // the first one appears (or the inbox is exhausted) so Archive is not a
    // dead end while old conversations remain unloaded.
    LaunchedEffect(
        archived.size,
        state.initialLoading,
        state.loadingMore,
        state.next,
        state.error,
    ) {
        if (archived.isEmpty() && !state.initialLoading && !state.loadingMore &&
            state.next != null && state.error == null
        ) {
            onLoadMore()
        }
    }
    // While we page through the history looking for archived threads, keep a
    // single spinner on screen. Without this the list alternates between the
    // per-page loading footer and the empty state, which reads as flicker.
    val searchingOlderPages = archived.isEmpty() && state.next != null && state.error == null
    val listState = rememberLazyListState()
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.messages_archive_title),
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
                    if (archived.isNotEmpty()) {
                        TextButton(onClick = { archive.unarchiveAll() }) {
                            Text(stringResource(R.string.messages_archive_unarchive_all))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        ConversationList(
            filteredConversations = archived,
            onConversationClick = onConversationClick,
            modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
            listState = listState,
            loading = state.initialLoading || state.loadingMore || searchingOlderPages,
            refreshing = state.refreshing,
            error = state.error,
            hasMore = state.next != null,
            onLoadMore = onLoadMore,
            onRetry = onRetry,
            emptyText = stringResource(R.string.messages_archive_empty),
            loadingText = if (searchingOlderPages) {
                stringResource(R.string.messages_archive_searching)
            } else null,
            rowAction = { conversation ->
                IconButton(onClick = { archive.unarchive(conversation.id) }) {
                    Icon(
                        Icons.Outlined.Unarchive,
                        contentDescription = stringResource(R.string.messages_archive_unarchive),
                    )
                }
            },
        )
    }
}
