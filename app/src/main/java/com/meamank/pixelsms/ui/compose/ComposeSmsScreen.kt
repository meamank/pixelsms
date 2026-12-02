package com.meamank.pixelsms.ui.compose

import android.Manifest
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.appDetailsSettingsIntent
import com.meamank.pixelsms.core.util.findActivity
import com.meamank.pixelsms.core.util.hasPermission
import com.meamank.pixelsms.data.contacts.ContactPicker
import com.meamank.pixelsms.data.messages.DraftStore
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import com.meamank.pixelsms.data.sms.SmsComposeRequest
import com.meamank.pixelsms.ui.messages.ConversationComposer
import com.meamank.pixelsms.ui.messages.SelectedAttachment
import com.meamank.pixelsms.ui.messages.SelectedAttachmentListSaver
import com.meamank.pixelsms.ui.messages.isSmsRecipientList
import com.meamank.pixelsms.ui.messages.ScheduleSendDialog
import com.meamank.pixelsms.ui.messages.parseRecipients
import com.meamank.pixelsms.ui.messages.rememberAttachmentPicker
import com.meamank.pixelsms.ui.messages.toDraft
import com.meamank.pixelsms.ui.messages.toOutgoing
import com.meamank.pixelsms.ui.messages.toSelected
import com.meamank.pixelsms.ui.messages.SmsSendViewModel
import com.meamank.pixelsms.ui.messages.SmsSimSelector
import kotlinx.coroutines.launch

@Composable
fun ComposeSmsScreen(
    request: SmsComposeRequest,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSubmitted: (android.net.Uri) -> Unit = { onBack() }
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = remember(context) { context.findActivity() }
    val sender: SmsSendViewModel = viewModel(factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SmsSendViewModel(context) as T
    })
    val sendState by sender.state.collectAsStateWithLifecycle()
    var subscriptionId by remember { mutableIntStateOf(android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId()) }
    var canSend by remember { mutableStateOf(SmsAccessChecker(context).checkAccess().canSendMessages) }
    LifecycleResumeEffect(Unit) {
        canSend = SmsAccessChecker(context).checkAccess().canSendMessages
        onPauseOrDispose { }
    }
    val draftStore = remember(context) { DraftStore.get(context) }
    val restoredDraft = remember {
        if (request.recipient.isBlank() && request.body.isBlank()) draftStore.composeDraft() else null
    }
    var recipient by rememberSaveable {
        mutableStateOf(restoredDraft?.recipient?.takeIf { it.isNotBlank() } ?: request.recipient)
    }
    var draft by rememberSaveable {
        mutableStateOf(restoredDraft?.body?.takeIf { it.isNotBlank() } ?: request.body)
    }
    var pickedContactName by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerError by rememberSaveable { mutableStateOf<String?>(null) }
    var contactsRequested by rememberSaveable { mutableStateOf(false) }
    var scheduleOpen by rememberSaveable { mutableStateOf(false) }
    var attachments by rememberSaveable(stateSaver = SelectedAttachmentListSaver) {
        mutableStateOf(restoredDraft?.attachments.orEmpty().map { it.toSelected() })
    }
    val latestRecipient by rememberUpdatedState(recipient)
    val latestDraft by rememberUpdatedState(draft)
    val latestAttachments by rememberUpdatedState(attachments)
    LaunchedEffect(recipient, draft, attachments) {
        if (recipient.isBlank() && draft.isBlank() && attachments.isEmpty()) {
            draftStore.clearCompose()
        } else {
            kotlinx.coroutines.delay(350)
            draftStore.saveCompose(recipient, draft, attachments.map { it.toDraft() })
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (latestRecipient.isBlank() && latestDraft.isBlank() && latestAttachments.isEmpty()) {
                draftStore.clearCompose()
            } else {
                draftStore.saveCompose(
                    latestRecipient,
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
    val recipients = parseRecipients(recipient)
    val recipientCount = recipients.size

    val contactPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data?.data
            if (result.resultCode != Activity.RESULT_OK || data == null) return@rememberLauncherForActivityResult
            scope.launch {
                val picked = ContactPicker.resolve(context, data)
                if (picked == null) {
                    pickerError = context.getString(R.string.sms_compose_contact_lookup_failed)
                } else {
                    recipient = if (recipient.isBlank()) picked.displayNumber
                    else "${recipient.trim().trimEnd(',')}, ${picked.displayNumber}"
                    pickedContactName = picked.name
                    pickerError = null
                }
            }
        }
    val contactsPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                pickerError = null
                contactPicker.launch(ContactPicker.intent())
            } else {
                pickerError = context.getString(R.string.sms_compose_contacts_denied)
            }
        }
    val contactsBlocked =
        contactsRequested &&
            activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)
    val openContactPicker: () -> Unit = {
        when {
            context.hasPermission(Manifest.permission.READ_CONTACTS) -> {
                pickerError = null
                contactPicker.launch(ContactPicker.intent())
            }
            contactsBlocked -> {
                pickerError = context.getString(R.string.sms_compose_contacts_denied)
                context.startActivity(context.appDetailsSettingsIntent())
            }
            else -> {
                pickerError = null
                contactsRequested = true
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    LaunchedEffect(sendState.submitted?.sequence) {
        sendState.submitted?.let {
            if (draft == it.body) draft = ""
            recipient = ""
            attachments = emptyList()
            draftStore.clearCompose()
            sender.clearResult()
            onSubmitted(it.uri)
        }
    }
    Scaffold(
        modifier = modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sms_compose_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.sms_compose_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Box(modifier = Modifier.navigationBarsPadding()) {
                ConversationComposer(
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSend = {
                        sender.send(
                            recipients = recipients,
                            body = draft,
                            attachments = attachments.map { it.toOutgoing() },
                            subscriptionId = subscriptionId,
                        )
                    },
                    inputEnabled = !sendState.sending,
                    sendEnabled = !sendState.sending && isSmsRecipientList(recipient) &&
                        subscriptionId >= 0 && subscriptionId != Int.MAX_VALUE && canSend,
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
                    scheduleEnabled = draft.isNotBlank() && isSmsRecipientList(recipient) &&
                        subscriptionId >= 0 && subscriptionId != Int.MAX_VALUE && canSend &&
                        !sendState.sending,
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = recipient,
                enabled = !sendState.sending,
                onValueChange = {
                    recipient = it
                    pickedContactName = null
                    pickerError = null
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.sms_compose_recipient)) },
                singleLine = true,
                isError = recipient.isNotBlank() && !isSmsRecipientList(recipient),
                supportingText = {
                    when {
                        recipient.isNotBlank() && !isSmsRecipientList(recipient) ->
                            Text(stringResource(R.string.sms_compose_recipient_invalid))
                        pickedContactName != null && recipientCount == 1 ->
                            Text(pickedContactName.orEmpty())
                        recipientCount > 1 -> Text("$recipientCount recipients · group MMS")
                    }
                },
                trailingIcon = {
                    IconButton(onClick = openContactPicker, enabled = !sendState.sending) {
                        Icon(
                            imageVector = Icons.Outlined.Contacts,
                            contentDescription = stringResource(R.string.sms_compose_pick_contact),
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
            pickerError?.let { message ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (contactsBlocked) {
                        TextButton(onClick = { context.startActivity(context.appDetailsSettingsIntent()) }) {
                            Text(stringResource(R.string.sms_compose_open_settings))
                        }
                    }
                }
            }
            if (!canSend) TextButton(onClick = {
                context.startActivity(android.content.Intent(context, com.meamank.pixelsms.MainActivity::class.java))
            }) { Text("Open PixelSMS setup") }
            SmsSimSelector({ subscriptionId = it }, enabled = !sendState.sending)
            sendState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(
                text = if (canSend)
                    "Text messages are sent as SMS and picture messages as MMS. Carrier charges may apply."
                    else "Open PixelSMS and complete SMS setup before sending.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (scheduleOpen) {
        ScheduleSendDialog(
            onDismiss = { scheduleOpen = false },
            onConfirm = { scheduledAt ->
                if (draft.isNotBlank() && recipients.isNotEmpty()) {
                    val scheduled = com.meamank.pixelsms.data.messages.ScheduledMessage(
                        id = java.util.UUID.randomUUID().toString(),
                        recipients = recipients,
                        body = draft,
                        subscriptionId = subscriptionId,
                        scheduledAtMillis = scheduledAt,
                        createdAtMillis = System.currentTimeMillis(),
                    )
                    val store = com.meamank.pixelsms.data.messages.ScheduledMessageStore.get(context)
                    store.add(scheduled)
                    com.meamank.pixelsms.data.messages.ScheduledSendScheduler.schedule(context, scheduled)
                    draftStore.clearCompose()
                    recipient = ""
                    draft = ""
                    attachments = emptyList()
                    scheduleOpen = false
                    val label = com.meamank.pixelsms.core.util.AppDateTimeFormatter.formatDate(context, scheduledAt) +
                        " " + com.meamank.pixelsms.core.util.AppDateTimeFormatter.formatTime(context, scheduledAt)
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.messages_scheduled_toast, label),
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                    onBack()
                }
            },
        )
    }
}
