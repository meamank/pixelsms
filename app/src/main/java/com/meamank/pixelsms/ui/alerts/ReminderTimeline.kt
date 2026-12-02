package com.meamank.pixelsms.ui.alerts

import com.meamank.pixelsms.data.db.ReminderEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The time buckets the active reminder list is grouped into. */
enum class ReminderTimeSection {
    TODAY,
    TOMORROW,
    THIS_WEEK,
    LATER,
    NO_DATE,
}

data class ReminderTimeGroup(
    val section: ReminderTimeSection,
    val reminders: List<ReminderEntity>,
)

/**
 * Splits active reminders into Today / Tomorrow / This week / Later / No date.
 *
 * Buckets are calendar days in the device zone, not rolling 24-hour windows:
 * something due at 9pm tomorrow is "Tomorrow" even though it is less than
 * 24 hours away from a 10pm check. Undated alerts go last, newest message
 * first, because they carry no deadline to sort by.
 */
object ReminderTimeline {
    fun group(
        reminders: List<ReminderEntity>,
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReminderTimeGroup> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val bySection = LinkedHashMap<ReminderTimeSection, MutableList<ReminderEntity>>()
        for (reminder in reminders) {
            bySection.getOrPut(sectionOf(reminder, today, zone)) { mutableListOf() } += reminder
        }
        return ReminderTimeSection.entries.mapNotNull { section ->
            val items = bySection[section] ?: return@mapNotNull null
            ReminderTimeGroup(
                section = section,
                reminders =
                    if (section == ReminderTimeSection.NO_DATE) {
                        items.sortedByDescending { it.createdAt }
                    } else {
                        items.sortedBy { it.dueDate }
                    },
            )
        }
    }

    fun sectionOf(
        reminder: ReminderEntity,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReminderTimeSection {
        val due = reminder.dueDate ?: return ReminderTimeSection.NO_DATE
        val dueDay = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
        return when (ChronoUnit.DAYS.between(today, dueDay)) {
            in Long.MIN_VALUE..0L -> ReminderTimeSection.TODAY
            1L -> ReminderTimeSection.TOMORROW
            in 2L..7L -> ReminderTimeSection.THIS_WEEK
            else -> ReminderTimeSection.LATER
        }
    }
}
