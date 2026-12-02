package com.meamank.pixelsms.ui.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import com.meamank.pixelsms.ui.compose.ComposeSmsActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.ui.messages.ConversationScreen
import com.meamank.pixelsms.ui.messages.ArchivedScreen
import com.meamank.pixelsms.ui.messages.BlockedScreen
import com.meamank.pixelsms.ui.messages.MessagesScreen
import com.meamank.pixelsms.ui.messages.ScheduledScreen
import com.meamank.pixelsms.ui.messages.MessagesViewModel
import com.meamank.pixelsms.ui.messages.ConversationViewModel
import com.meamank.pixelsms.ui.messages.ConversationUiState
import com.meamank.pixelsms.ui.messages.MessageLoadError
import com.meamank.pixelsms.ui.messages.DefaultSmsBanner
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import com.meamank.pixelsms.ui.onboarding.SmsOnboardingController
import com.meamank.pixelsms.ui.onboarding.SmsOnboardingScreen
import com.meamank.pixelsms.ui.onboarding.SmsSetupStep
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.messages.ArchiveStore
import com.meamank.pixelsms.data.messages.BlockedSenderStore
import com.meamank.pixelsms.data.messages.MutedSenderStore
import com.meamank.pixelsms.ui.finance.AccountDetailScreen
import com.meamank.pixelsms.ui.finance.AccountDetailViewModel
import com.meamank.pixelsms.ui.finance.AccountDetailViewModelFactory
import com.meamank.pixelsms.ui.finance.FinanceScreen
import com.meamank.pixelsms.ui.alerts.RemindersScreen
import com.meamank.pixelsms.ui.alerts.RemindersViewModel
import com.meamank.pixelsms.ui.settings.SettingsScreen
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel

enum class AppDestination(
    val label: String,
    @DrawableRes val selectedIconRes: Int,
    @DrawableRes val unselectedIconRes: Int
){
    Messages(label = "Messages", selectedIconRes = R.drawable.chat_filled, unselectedIconRes = R.drawable.chat),
    Reminders(label = "Reminders", selectedIconRes = R.drawable.reminder_filled, unselectedIconRes = R.drawable.reminder),
    Finances(label = "Finances", selectedIconRes = R.drawable.wallet_filled, unselectedIconRes = R.drawable.wallet)
}

@Composable
internal fun PixelSmsApp(
    onboarding: SmsOnboardingController,
    messagesViewModel: MessagesViewModel,
    conversationViewModel: ConversationViewModel,
    modifier: Modifier = Modifier,
    pendingMessage: Uri? = null,
    resolveMessageThread: suspend (Uri) -> Long? = { null },
    onMessageHandled: () -> Unit = {},
    financeViewModel: com.meamank.pixelsms.ui.finance.FinanceViewModel,
    financeContainer: FinanceContainer,
    remindersViewModel: RemindersViewModel,
    openFinance: Boolean = false,
    onFinanceOpened: () -> Unit = {},
    openReminders: Boolean = false,
    onRemindersOpened: () -> Unit = {},
){
    if (!onboarding.state.showApp) {
        LaunchedEffect(Unit) {
            messagesViewModel.clearAccess()
            conversationViewModel.clearAccess()
        }
        SmsOnboardingScreen(onboarding.state, onboarding::primaryAction, onboarding::skipNotifications, modifier)
        return
    }
    var selectedDestination by rememberSaveable { mutableStateOf(AppDestination.Messages) }
    var selectedConversationId by rememberSaveable { mutableStateOf<Long?>(null)}
    var openAccountNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var openAccountBank by rememberSaveable { mutableStateOf<String?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showArchive by rememberSaveable { mutableStateOf(false) }
    var showBlocked by rememberSaveable { mutableStateOf(false) }
    var showScheduled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openFinance) { if(openFinance) { selectedConversationId=null;openAccountNumber=null;openAccountBank=null;showSettings=false;showArchive=false;showBlocked=false;showScheduled=false;selectedDestination=AppDestination.Finances;onFinanceOpened() } }
    LaunchedEffect(openReminders) { if(openReminders) { selectedConversationId=null;openAccountNumber=null;openAccountBank=null;showSettings=false;showArchive=false;showBlocked=false;showScheduled=false;selectedDestination=AppDestination.Reminders;onRemindersOpened() } }
    val screenStateHolder = rememberSaveableStateHolder()
    val context = LocalContext.current
    val inboxListState = rememberLazyListState()
    val readOnly = onboarding.state.step == SmsSetupStep.READ_ONLY
    LaunchedEffect(readOnly) {
        if (readOnly) {
            messagesViewModel.pauseReadOnly()
            conversationViewModel.stop()
        }
    }
    LaunchedEffect(pendingMessage, readOnly) {
        if (pendingMessage != null && !readOnly) {
            showSettings = false
            showArchive = false
            showBlocked = false
            showScheduled = false
            try {
                resolveMessageThread(pendingMessage)?.let { selectedConversationId = it }
            } catch (exception: kotlinx.coroutines.CancellationException) { throw exception }
            catch (_: Exception) { /* Deleted message or revoked access: keep current screen. */ }
            onMessageHandled()
        }
    }
    val accessBanner: @Composable () -> Unit = {
        if (readOnly) DefaultSmsBanner(onboarding::primaryAction, onboarding.state.busy)
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (selectedConversationId == null && openAccountNumber == null && !showSettings && !showArchive && !showBlocked && !showScheduled){
                NavigationBar{
                    AppDestination.entries.forEach { destination ->
                        val isSelected = selectedDestination == destination
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                selectedDestination = destination
                                if (destination != AppDestination.Finances) {
                                    openAccountNumber = null
                                    openAccountBank = null
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(if (isSelected) destination.selectedIconRes else destination.unselectedIconRes),
                                    contentDescription = null
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }

        }
    ) {innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)

        ) {
            if (showSettings) {
                SettingsScreen(onBack = { showSettings = false })
            } else {
            val threadId = selectedConversationId
            if (threadId != null){
                screenStateHolder.SaveableStateProvider("thread-$threadId") {
                    LifecycleStartEffect(threadId, readOnly) {
                        if (readOnly) conversationViewModel.pauseReadOnly(threadId,
                            messagesViewModel.state.value.items.firstOrNull { it.id == threadId })
                        else conversationViewModel.start(threadId)
                        onStopOrDispose { conversationViewModel.stop() }
                    }
                    val state by conversationViewModel.state.collectAsStateWithLifecycle()
                    val current = state.takeIf { it.threadId == threadId } ?: ConversationUiState(readOnly = readOnly)
                    val archive = remember(context) { ArchiveStore.get(context) }
                    val archiveVersion by archive.version.collectAsStateWithLifecycle()
                    val archived = remember(current.conversation, archiveVersion) {
                        current.conversation?.let(archive::isArchived) == true
                    }
                    val blockedStore = remember(context) { BlockedSenderStore.get(context) }
                    val blockedVersion by blockedStore.version.collectAsStateWithLifecycle()
                    val blockAddress = current.conversation?.addresses?.singleOrNull()
                    val blocked = remember(blockAddress, blockedVersion) {
                        blockAddress?.let(blockedStore::isBlocked) == true
                    }
                    val mutedStore = remember(context) { MutedSenderStore.get(context) }
                    val mutedVersion by mutedStore.version.collectAsStateWithLifecycle()
                    val muted = remember(blockAddress, mutedVersion) {
                        blockAddress?.let(mutedStore::isMuted) == true
                    }
                    LaunchedEffect(current.page.error, current.headerError) {
                        if (current.page.error == MessageLoadError.ACCESS || current.headerError == MessageLoadError.ACCESS) onboarding.refresh()
                    }
                    LaunchedEffect(current.closeRequested) {
                        if (current.closeRequested) { selectedConversationId = null; conversationViewModel.consumeClose() }
                    }
                    ConversationScreen(threadId, current, onBack = { selectedConversationId = null },
                        onLoadOlder = conversationViewModel::loadOlder,
                        onRetry = { onboarding.refresh(); if (!readOnly) conversationViewModel.retry() },
                        accessBanner = accessBanner,
                        onDeleteThread = conversationViewModel::deleteThread,
                        onMarkUnread = conversationViewModel::markUnread,
                        archived = archived,
                        onArchive = {
                            current.conversation?.let { conversation ->
                                archive.archive(conversation.id, conversation.timestampMillis)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_archived_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                selectedConversationId = null
                            }
                        },
                        onUnarchive = {
                            current.conversation?.let {
                                archive.unarchive(it.id)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_unarchived_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        blocked = blocked,
                        onBlock = {
                            blockAddress?.let { address ->
                                blockedStore.add(address)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_blocked_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                selectedConversationId = null
                            }
                        },
                        onUnblock = {
                            blockAddress?.let { address ->
                                blockedStore.removeByAddress(address)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_unblocked_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        muted = muted,
                        onMute = {
                            blockAddress?.let { address ->
                                mutedStore.mute(address)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_muted_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onUnmute = {
                            blockAddress?.let { address ->
                                mutedStore.unmuteByAddress(address)
                                android.widget.Toast.makeText(
                                    context,
                                    context.getString(R.string.messages_unmuted_toast),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        onDeleteMessage = conversationViewModel::deleteMessage,
                        onDeleteMessages = conversationViewModel::deleteMessages)
                }
            }else{
                when(selectedDestination){
                    AppDestination.Messages -> {
                        LifecycleStartEffect(readOnly) {
                            if (readOnly) messagesViewModel.pauseReadOnly() else messagesViewModel.start()
                            onStopOrDispose { messagesViewModel.stop() }
                        }
                        val state by messagesViewModel.state.collectAsStateWithLifecycle()
                        val search by messagesViewModel.search.collectAsStateWithLifecycle()
                        LaunchedEffect(state.error) { if (state.error == MessageLoadError.ACCESS) onboarding.refresh() }
                        screenStateHolder.SaveableStateProvider("messages") {
                        if (showArchive) {
                            ArchivedScreen(
                                state = state,
                                onBack = { showArchive = false },
                                onConversationClick = { selectedConversationId = it },
                                onLoadMore = messagesViewModel::loadMore,
                                onRetry = { onboarding.refresh(); messagesViewModel.retry() },
                            )
                        } else if (showBlocked) {
                            BlockedScreen(onBack = { showBlocked = false })
                        } else if (showScheduled) {
                            ScheduledScreen(onBack = { showScheduled = false })
                        } else {
                            MessagesScreen(
                                state = state,
                                listState = inboxListState,
                                onLoadMore = messagesViewModel::loadMore,
                                onRetry = { onboarding.refresh(); messagesViewModel.retry() },
                                accessBanner = accessBanner,
                                readOnly = readOnly,
                                searchState = search,
                                onSearch = { messagesViewModel.search(it, readOnly) },
                                onNewMessage = { context.startActivity(Intent(context, ComposeSmsActivity::class.java)
                                    .setAction(Intent.ACTION_SENDTO).setData(Uri.parse("smsto:"))) },
                                onMarkAllRead = messagesViewModel::markAllRead,
                                onArchive = { showArchive = true },
                                onBlocked = { showBlocked = true },
                                onScheduled = { showScheduled = true },
                                onToggleRead = messagesViewModel::toggleRead,
                                onDeleteThread = messagesViewModel::deleteThread,
                                onMarkThreadsRead = messagesViewModel::markThreadsRead,
                                onSettings = { showSettings = true },
                                onConversationClick = { conversationId ->
                                    selectedConversationId = conversationId
                                },
                            )
                        }
                        }
                    }
                    AppDestination.Finances -> {
                        val accountNumber = openAccountNumber
                        if (accountNumber != null) {
                            val bank = openAccountBank.orEmpty()
                            val factory =
                                remember(accountNumber, bank) {
                                    AccountDetailViewModelFactory(financeContainer, accountNumber, bank)
                                }
                            val accountViewModel: AccountDetailViewModel =
                                viewModel(key = "account-$accountNumber-$bank", factory = factory)
                            AccountDetailScreen(
                                onBack = {
                                    openAccountNumber = null
                                    openAccountBank = null
                                },
                                onOpenMessage = { threadId, _ ->
                                    openAccountNumber = null
                                    openAccountBank = null
                                    selectedConversationId = threadId
                                },
                                viewModel = accountViewModel,
                            )
                        } else {
                            FinanceScreen(
                                onOpenAccount = { accountNumber, bank ->
                                    openAccountNumber = accountNumber
                                    openAccountBank = bank
                                },
                                onOpenMessage = { threadId, _ -> selectedConversationId = threadId },
                                viewModel = financeViewModel,
                            )
                        }
                    }
                    AppDestination.Reminders -> {
                        RemindersScreen(
                            onOpenMessage = { threadId, _ -> selectedConversationId = threadId },
                            viewModel = remindersViewModel,
                        )
                    }
                }
            }
            }

        }
    }
}
