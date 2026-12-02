package com.meamank.pixelsms.ui.alerts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.domain.model.ReminderType

/**
 * Filter chips over the reminder list. [ALL] is the unfiltered fallback the
 * shared pill guard expects when a chosen chip is hidden.
 *
 * BILLS is deliberately "everything that is not a delivery or a journey":
 * a credit-card statement, EMI, deposit contribution, insurance premium,
 * subscription and a utility bill all belong to the same "pay this" group.
 */
enum class AlertFilter {
    ALL,
    BILLS,
    DELIVERIES,
    TRAVEL,
    ;

    fun matches(type: ReminderType): Boolean =
        when (this) {
            ALL -> true
            BILLS -> type != ReminderType.DELIVERY && type != ReminderType.TRAVEL
            DELIVERIES -> type == ReminderType.DELIVERY
            TRAVEL -> type == ReminderType.TRAVEL
        }

    companion object {
        /** Active-alert count per chip, including [ALL]. */
        fun counts(reminders: List<ReminderEntity>): Map<AlertFilter, Int> =
            entries.associateWith { filter -> reminders.count { filter.matches(it.type) } }
    }
}

@Composable
internal fun AlertFilter.displayName(): String =
    when (this) {
        AlertFilter.ALL -> stringResource(R.string.reminders_filter_all)
        AlertFilter.BILLS -> stringResource(R.string.reminders_filter_bills)
        AlertFilter.DELIVERIES -> stringResource(R.string.reminders_filter_deliveries)
        AlertFilter.TRAVEL -> stringResource(R.string.reminders_filter_travel)
    }
