package com.meamank.pixelsms.ui.alerts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.alerts.ReminderDueScheduler
import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.domain.model.MoneyFormat
import com.meamank.pixelsms.domain.model.ReminderType
import com.meamank.pixelsms.ui.components.AvatarDefaults
import com.meamank.pixelsms.ui.components.EmptyState
import com.meamank.pixelsms.ui.components.SenderAvatar
import com.meamank.pixelsms.ui.components.SwipeDismissSnackbarHost
import com.meamank.pixelsms.ui.finance.reminderGlyph
import com.meamank.pixelsms.ui.navigation.ScrollToTop
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Reminders / Alerts: actionable bill, EMI, delivery and journey notices
 * extracted from SMS, grouped by how soon they matter, with the complete
 * archive behind an "Older alerts" disclosure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onOpenMessage: (threadId: Long, messageId: Long) -> Unit,
    viewModel: RemindersViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var olderExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ReminderEntity?>(null) }
    var confirmClearOlder by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(ReminderSort.DUE_DATE) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }

    val dismissedMessage = stringResource(R.string.reminders_dismissed)
    val restoredMessage = stringResource(R.string.reminders_restored)
    val deletedMessage = stringResource(R.string.reminders_deleted)
    val clearedMessage = stringResource(R.string.reminders_older_cleared)
    val undoLabel = stringResource(R.string.reminders_undo)
    val sourceDeleted = stringResource(R.string.source_message_deleted)
    val savedMessage = stringResource(R.string.reminders_saved)

    fun openSource(reminder: ReminderEntity) {
        scope.launch {
            val ref = viewModel.sourceMessageFor(reminder.rawSmsId)
            if (ref == null) {
                snackbarHostState.showSnackbar(sourceDeleted)
            } else {
                onOpenMessage(ref.threadId, ref.messageId)
            }
        }
    }

    fun editOrOpen(reminder: ReminderEntity) {
        if (reminder.rawSmsId == 0L) {
            editingReminder = reminder
            showEditor = true
        } else {
            openSource(reminder)
        }
    }

    fun dismissWithUndo(reminder: ReminderEntity) {
        viewModel.dismiss(reminder.id)
        scope.launch {
            val result =
                snackbarHostState.showSnackbar(
                    message = dismissedMessage,
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) viewModel.restore(reminder.id)
        }
    }

    Scaffold(
        snackbarHost = { SwipeDismissSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    RemindersTitle(
                        onClick = { scope.launch { listState.animateScrollToItem(ScrollToTop.TOP_INDEX) } },
                    )
                },
                actions = {
                    ReminderSortAction(selected = sort, onSelect = { sort = it })
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingReminder = null
                    showEditor = true
                },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.reminders_new)) },
            )
        },
    ) { padding ->
        val searchedActive = remember(state.active, query) {
            state.active.filter { ReminderSearch.matches(it, query) }
        }
        val searchedOlder = remember(state.older, query) {
            state.older.filter { ReminderSearch.matches(it, query) }
        }
        val counts = remember(searchedActive) { AlertFilter.counts(searchedActive) }
        val active = remember(searchedActive, state.filter) {
            searchedActive.filter { state.filter.matches(it.type) }
        }
        val older = remember(searchedOlder, state.filter) {
            searchedOlder.filter { state.filter.matches(it.type) }
        }
        val sortedActive = remember(active, sort) { active.sortedWith(sort.comparator()) }
        val sortedOlder = remember(older, sort) { older.sortedWith(sort.comparator()) }
        val groups = remember(sortedActive, state.todayStartMs, sort) {
            if (sort == ReminderSort.DUE_DATE) {
                ReminderTimeline.group(sortedActive, state.todayStartMs)
            } else {
                emptyList()
            }
        }
        val globalEmpty = state.loaded && state.active.isEmpty() && state.older.isEmpty()
        val searchEmpty = query.isNotBlank() && searchedActive.isEmpty() && searchedOlder.isEmpty()

        LazyColumn(
            modifier = Modifier.padding(padding),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "search") {
                ReminderSearchField(query = query, onQueryChange = { query = it })
            }
            item(key = "filters") {
                AlertFilterRow(
                    selected = state.filter,
                    counts = counts,
                    onSelect = viewModel::setFilter,
                )
            }

            if (searchEmpty) {
                item(key = "no_matches") {
                    EmptyState(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.reminders_no_matches),
                        subtitle = stringResource(R.string.reminders_no_matches_subtitle),
                        modifier = Modifier.fillParentMaxHeight(0.55f),
                    )
                }
            } else if (globalEmpty) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Outlined.NotificationsNone,
                        title = stringResource(R.string.reminders_empty_title),
                        subtitle = stringResource(R.string.reminders_empty_subtitle),
                        modifier = Modifier.fillParentMaxHeight(0.72f),
                    )
                }
            } else {
                if (sort == ReminderSort.DUE_DATE) {
                    groups.forEach { group ->
                        item(key = "section_${group.section.name}") {
                            TimelineHeader(section = group.section, count = group.reminders.size)
                        }
                        items(group.reminders, key = { "reminder_${it.id}" }) { reminder ->
                            ReminderCard(
                                reminder = reminder,
                                currency = reminder.currency ?: state.currency,
                                richAvatars = state.showRichAvatars,
                                todayStartMs = state.todayStartMs,
                                archived = false,
                                manual = reminder.rawSmsId == 0L,
                                onOpen = { editOrOpen(reminder) },
                                onDismiss = { dismissWithUndo(reminder) },
                                onRestore = {},
                                onDelete = { pendingDelete = reminder },
                            )
                        }
                    }
                } else {
                    items(sortedActive, key = { "active_reminder_${it.id}" }) { reminder ->
                        ReminderCard(
                            reminder = reminder,
                            currency = reminder.currency ?: state.currency,
                            richAvatars = state.showRichAvatars,
                            todayStartMs = state.todayStartMs,
                            archived = false,
                            manual = reminder.rawSmsId == 0L,
                            onOpen = { editOrOpen(reminder) },
                            onDismiss = { dismissWithUndo(reminder) },
                            onRestore = {},
                            onDelete = { pendingDelete = reminder },
                        )
                    }
                }

                if (sortedActive.isEmpty() && !globalEmpty) {
                    item(key = "caught_up") {
                        EmptyState(
                            icon = Icons.Outlined.NotificationsNone,
                            title = stringResource(R.string.reminders_caught_up_title),
                            subtitle = stringResource(R.string.reminders_caught_up_subtitle),
                            modifier = Modifier.fillParentMaxHeight(0.45f),
                        )
                    }
                }

                if (sortedOlder.isNotEmpty()) {
                    item(key = "older_header") {
                        OlderHeader(
                            count = sortedOlder.size,
                            expanded = olderExpanded,
                            onToggle = { olderExpanded = !olderExpanded },
                        )
                    }
                    if (olderExpanded) {
                        item(key = "older_clear") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = { confirmClearOlder = true }) {
                                    Text(
                                        text = stringResource(R.string.reminders_clear_older),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                        items(sortedOlder, key = { "older_reminder_${it.id}" }) { reminder ->
                            ReminderCard(
                                reminder = reminder,
                                currency = reminder.currency ?: state.currency,
                                richAvatars = state.showRichAvatars,
                                todayStartMs = state.todayStartMs,
                                archived = true,
                                manual = reminder.rawSmsId == 0L,
                                onOpen = { editOrOpen(reminder) },
                                onDismiss = {},
                                onRestore = {
                                    viewModel.restore(reminder.id)
                                    scope.launch { snackbarHostState.showSnackbar(restoredMessage) }
                                },
                                onDelete = { pendingDelete = reminder },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { reminder ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.reminders_delete_title)) },
            text = { Text(stringResource(R.string.reminders_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        viewModel.deleteForever(reminder.id)
                        scope.launch { snackbarHostState.showSnackbar(deletedMessage) }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.reminders_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.reminders_cancel))
                }
            },
        )
    }

    if (confirmClearOlder) {
        AlertDialog(
            onDismissRequest = { confirmClearOlder = false },
            title = { Text(stringResource(R.string.reminders_clear_older_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.reminders_clear_older_message,
                        state.older.size,
                        state.older.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearOlder = false
                        viewModel.clearOlder()
                        scope.launch { snackbarHostState.showSnackbar(clearedMessage) }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.reminders_clear_older_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearOlder = false }) {
                    Text(stringResource(R.string.reminders_cancel))
                }
            },
        )
    }

    if (showEditor) {
        ReminderEditorDialog(
            existing = editingReminder,
            onDismiss = {
                showEditor = false
                editingReminder = null
            },
            onSave = { title, dueDate, notes, amount ->
                viewModel.saveManualReminder(editingReminder, title, dueDate, notes, amount) {
                    ReminderDueScheduler.checkNow(context)
                    scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                }
                showEditor = false
                editingReminder = null
            },
        )
    }
}

@Composable
private fun ReminderSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        placeholder = { Text(stringResource(R.string.reminders_search)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.reminders_clear_search),
                    )
                }
            }
        } else {
            null
        },
    )
}

@Composable
private fun ReminderSortAction(
    selected: ReminderSort,
    onSelect: (ReminderSort) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Outlined.Sort,
                contentDescription = stringResource(R.string.reminders_sort),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReminderSort.entries.forEach { sort ->
                DropdownMenuItem(
                    text = { Text(sort.displayName()) },
                    leadingIcon = if (selected == sort) {
                        { Icon(Icons.Outlined.Check, contentDescription = null) }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(sort)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun RemindersTitle(onClick: () -> Unit) {
    Text(
        text = stringResource(R.string.reminders_title),
        style = MaterialTheme.typography.headlineMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .minimumInteractiveComponentSize()
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = stringResource(R.string.action_scroll_to_top),
                    role = Role.Button,
                    onClick = onClick,
                ),
    )
}

@Composable
private fun AlertFilterRow(
    selected: AlertFilter,
    counts: Map<AlertFilter, Int>,
    onSelect: (AlertFilter) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AlertFilter.entries, key = { it.name }) { filter ->
            val count = counts[filter] ?: 0
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = { Text(filter.displayName()) },
                trailingIcon =
                    if (count > 0) {
                        { Badge { Text(count.toString()) } }
                    } else {
                        null
                    },
            )
        }
    }
}

@Composable
private fun TimelineHeader(
    section: ReminderTimeSection,
    count: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = section.displayName(),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OlderHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = null, role = Role.Button, onClick = onToggle)
                .padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.reminders_older_title, count),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class DuePillStyle(
    val label: String,
    val container: Color,
    val content: Color,
)

@Composable
private fun ReminderCard(
    reminder: ReminderEntity,
    currency: String,
    richAvatars: Boolean,
    todayStartMs: Long,
    archived: Boolean,
    manual: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val dueStyle = reminderDueStyle(reminder, archived, todayStartMs)
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = stringResource(
                        if (manual) R.string.reminders_edit else R.string.reminders_open_message,
                    ),
                    role = Role.Button,
                    onClick = onOpen,
                ),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                SenderAvatar(
                    name = reminder.bankName?.takeIf { it.isNotBlank() }
                        ?: reminderTitle(reminder),
                    richAvatars = richAvatars,
                    isKnownSender = !reminder.bankName.isNullOrBlank(),
                    glyph = reminderGlyph(reminder.type),
                    size = AvatarDefaults.compactSize,
                    sender = reminder.bankName,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = reminderTitle(reminder),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = reminderSubtitle(reminder),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    reminder.totalDue?.let { total ->
                        Text(
                            text = MoneyFormat.format(total, currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    reminder.minDue?.let { minimum ->
                        Text(
                            text = stringResource(
                                R.string.reminders_min_due,
                                MoneyFormat.format(minimum, currency),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    dueStyle?.let { style ->
                        Spacer(Modifier.height(6.dp))
                        Surface(shape = CircleShape, color = style.container) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = style.content,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onOpen,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text(
                        stringResource(
                            if (manual) R.string.reminders_edit else R.string.reminders_open_message,
                        ),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (archived) {
                        TextButton(onClick = onRestore) {
                            Text(stringResource(R.string.reminders_restore))
                        }
                        TextButton(onClick = onDelete) {
                            Text(
                                text = stringResource(R.string.reminders_delete),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(R.string.reminders_dismiss))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun reminderTitle(reminder: ReminderEntity): String =
    reminder.bankName?.takeIf { it.isNotBlank() } ?: reminder.type.displayName()

@Composable
private fun reminderSubtitle(reminder: ReminderEntity): String {
    val manual = reminder.rawSmsId == 0L
    val type =
        if (manual) stringResource(R.string.reminders_manual)
        else reminder.type.displayName()
    val account =
        reminder.accountLast4
            ?.takeIf { it.isNotBlank() }
            ?.let { stringResource(R.string.finance_masked_account, it) }
    val reference =
        reminder.label?.takeIf {
            it.isNotBlank() &&
                it != reminder.bankName &&
                (manual || reminder.type == ReminderType.DELIVERY || reminder.type == ReminderType.TRAVEL)
        }
    return listOfNotNull(type, account, reference).joinToString(" · ")
}

@Composable
private fun reminderDueStyle(
    reminder: ReminderEntity,
    archived: Boolean,
    todayStartMs: Long,
): DuePillStyle? {
    val due = reminder.dueDate ?: return null
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val today = remember(todayStartMs, zone) { Instant.ofEpochMilli(todayStartMs).atZone(zone).toLocalDate() }
    val dueDay = remember(due, zone) { Instant.ofEpochMilli(due).atZone(zone).toLocalDate() }
    val days = ChronoUnit.DAYS.between(today, dueDay)
    val dateText =
        AppDateTimeFormatter.formatDate(
            context = context,
            timestampMillis = due,
            includeYear = dueDay.year != today.year,
        )
    val label =
        when {
            days == 0L -> stringResource(R.string.reminders_due_today)
            days == 1L -> stringResource(R.string.reminders_due_tomorrow)
            days < 0L -> stringResource(R.string.reminders_was_due_on, dateText)
            else -> stringResource(R.string.reminders_due_on, dateText)
        }
    val (container, content) =
        when {
            archived -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
            days <= 0L -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
            days == 1L -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            days <= 7L -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
        }
    return DuePillStyle(label = label, container = container, content = content)
}

@Composable
private fun ReminderTimeSection.displayName(): String =
    when (this) {
        ReminderTimeSection.TODAY -> stringResource(R.string.reminders_today)
        ReminderTimeSection.TOMORROW -> stringResource(R.string.reminders_tomorrow)
        ReminderTimeSection.THIS_WEEK -> stringResource(R.string.reminders_this_week)
        ReminderTimeSection.LATER -> stringResource(R.string.reminders_later)
        ReminderTimeSection.NO_DATE -> stringResource(R.string.reminders_no_date)
    }

@Composable
private fun ReminderType.displayName(): String =
    when (this) {
        ReminderType.CREDIT_CARD -> stringResource(R.string.reminders_type_credit_card)
        ReminderType.EMI -> stringResource(R.string.reminders_type_emi)
        ReminderType.DEPOSIT -> stringResource(R.string.reminders_type_deposit)
        ReminderType.INSURANCE -> stringResource(R.string.reminders_type_insurance)
        ReminderType.SUBSCRIPTION -> stringResource(R.string.reminders_type_subscription)
        ReminderType.DELIVERY -> stringResource(R.string.reminders_type_delivery)
        ReminderType.TRAVEL -> stringResource(R.string.reminders_type_travel)
        ReminderType.OTHER -> stringResource(R.string.reminders_type_other)
    }
