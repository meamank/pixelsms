package com.meamank.pixelsms.ui.alerts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.db.ReminderEntity

enum class ReminderSort {
    DUE_DATE,
    NEWEST,
    AMOUNT,
    NAME,
    ;

    fun comparator(): Comparator<ReminderEntity> =
        when (this) {
            DUE_DATE -> compareBy<ReminderEntity> { it.dueDate ?: Long.MAX_VALUE }
                .thenBy { it.createdAt }
            NEWEST -> compareByDescending { it.createdAt }
            AMOUNT -> compareByDescending<ReminderEntity> { it.totalDue ?: Double.NEGATIVE_INFINITY }
                .thenBy { it.dueDate ?: Long.MAX_VALUE }
            NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.displayName() }
        }
}

@Composable
internal fun ReminderSort.displayName(): String = stringResource(
    when (this) {
        ReminderSort.DUE_DATE -> R.string.reminders_sort_due
        ReminderSort.NEWEST -> R.string.reminders_sort_newest
        ReminderSort.AMOUNT -> R.string.reminders_sort_amount
        ReminderSort.NAME -> R.string.reminders_sort_name
    },
)

internal fun ReminderEntity.displayName(): String =
    bankName?.takeIf { it.isNotBlank() } ?: type.name

object ReminderSearch {
    fun matches(reminder: ReminderEntity, query: String): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true
        return listOfNotNull(
            reminder.bankName,
            reminder.label,
            reminder.accountLast4,
            reminder.type.name,
            reminder.totalDue?.toString(),
            reminder.minDue?.toString(),
        ).any { it.contains(term, ignoreCase = true) }
    }
}
