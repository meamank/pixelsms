package com.meamank.pixelsms.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.data.prefs.SettingsRepository
import com.meamank.pixelsms.data.repository.FinanceRepository
import com.meamank.pixelsms.di.IoDispatcher
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import com.meamank.pixelsms.domain.model.ReminderType
import com.meamank.pixelsms.ui.finance.MessageLookup
import com.meamank.pixelsms.ui.finance.MessageRef
import com.meamank.pixelsms.ui.finance.SourceMessageResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class RemindersUiState(
    /** Actionable alerts, soonest effective date first. */
    val active: List<ReminderEntity> = emptyList(),
    /** Dismissed + expired alerts - the complete archive, newest first. */
    val older: List<ReminderEntity> = emptyList(),
    val filter: AlertFilter = AlertFilter.ALL,
    val showRichAvatars: Boolean = true,
    /** Fallback ISO code for legacy reminder rows with no stored currency. */
    val currency: String = CurrencyCatalog.INR_CODE,
    /** Start of today, the active/Older cutoff and the timeline's reference day. */
    val todayStartMs: Long = 0L,
    val loaded: Boolean = false,
) {
    val filteredActive: List<ReminderEntity> get() = active.filter { filter.matches(it.type) }
    val filteredOlder: List<ReminderEntity> get() = older.filter { filter.matches(it.type) }
    val counts: Map<AlertFilter, Int> get() = AlertFilter.counts(active)
}

/**
 * Reads the reminder pipeline's active/Older buckets and exposes the actions
 * the Alerts screen performs on them: dismiss (always reversible in Older),
 * restore, delete-forever and clear-all-older.
 */
class RemindersViewModel(
    private val financeRepository: FinanceRepository,
    private val settingsRepository: SettingsRepository,
    private val messageLookup: MessageLookup,
    private val currency: String,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val zone: ZoneId = ZoneId.systemDefault()
    private val todayStartMs: Long =
        LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

    private val filterFlow = MutableStateFlow(AlertFilter.ALL)
    val filter: StateFlow<AlertFilter> = filterFlow

    fun setFilter(filter: AlertFilter) {
        filterFlow.value = filter
    }

    val uiState: StateFlow<RemindersUiState> =
        combine(
            financeRepository.observeUpcomingReminders(todayStartMs),
            financeRepository.observePastReminders(todayStartMs),
            settingsRepository.showRichAvatars,
            filterFlow,
        ) { active, older, richAvatars, filter ->
            RemindersUiState(
                active = active,
                older = older,
                filter = filter,
                showRichAvatars = richAvatars,
                currency = currency,
                todayStartMs = todayStartMs,
                loaded = true,
            )
        }.flowOn(ioDispatcher)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                RemindersUiState(currency = currency, todayStartMs = todayStartMs),
            )

    /**
     * Creates or edits a manual reminder. Manual rows use rawSmsId=0 and the
     * OTHER type, with the title in [ReminderEntity.bankName] and notes in
     * [ReminderEntity.label]. Editing clears dismissal so the row returns to
     * the active list.
     */
    fun saveManualReminder(
        existing: ReminderEntity?,
        title: String,
        dueDateMs: Long,
        notes: String?,
        amount: Double?,
        onSaved: () -> Unit = {},
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || dueDateMs <= 0L) return
        viewModelScope.launch(ioDispatcher) {
            val row = existing?.copy(
                type = ReminderType.OTHER,
                bankName = cleanTitle,
                dueDate = dueDateMs,
                totalDue = amount,
                minDue = null,
                label = notes?.trim()?.takeIf(String::isNotEmpty),
                currency = existing.currency ?: currency,
                rawSmsId = 0,
                dismissedAt = null,
            ) ?: ReminderEntity(
                type = ReminderType.OTHER,
                bankName = cleanTitle,
                dueDate = dueDateMs,
                totalDue = amount,
                currency = currency,
                label = notes?.trim()?.takeIf(String::isNotEmpty),
                rawSmsId = 0,
                createdAt = System.currentTimeMillis(),
            )
            financeRepository.saveReminder(row)
            withContext(kotlinx.coroutines.Dispatchers.Main) { onSaved() }
        }
    }

    /** Moves the alert (and its duplicate group) to Older; reversible via [restore]. */
    fun dismiss(reminderId: Long) {
        viewModelScope.launch(ioDispatcher) {
            financeRepository.dismissReminder(reminderId, System.currentTimeMillis())
        }
    }

    /** Returns a dismissed alert to the active list while it is still in its window. */
    fun restore(reminderId: Long) {
        viewModelScope.launch(ioDispatcher) {
            financeRepository.restoreReminder(reminderId)
        }
    }

    /** Permanently deletes the alert group - the Older section's destructive action. */
    fun deleteForever(reminderId: Long) {
        viewModelScope.launch(ioDispatcher) {
            financeRepository.deleteReminderForever(reminderId)
        }
    }

    /** Permanently deletes every row currently in Older at today's cutoff. */
    fun clearOlder() {
        viewModelScope.launch(ioDispatcher) {
            financeRepository.clearOlderReminders(todayStartMs)
        }
    }

    /** Conversation target for the SMS behind [rawSmsId]; null when it was deleted. */
    suspend fun sourceMessageFor(rawSmsId: Long): MessageRef? =
        withContext(ioDispatcher) {
            SourceMessageResolver.resolve(messageLookup.byId(rawSmsId))
        }
}

/** Builds the reminders ViewModel against the manual [FinanceContainer] graph. */
class RemindersViewModelFactory(
    private val container: FinanceContainer,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass.isAssignableFrom(RemindersViewModel::class.java)) {
            "Unsupported ViewModel: ${modelClass.name}"
        }
        return RemindersViewModel(
            financeRepository = container.repository,
            settingsRepository = container.settings,
            messageLookup = container.messageLookup,
            currency = container.deviceCurrency,
            ioDispatcher = kotlinx.coroutines.Dispatchers.IO,
        ) as T
    }
}
