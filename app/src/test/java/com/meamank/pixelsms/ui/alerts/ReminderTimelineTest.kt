package com.meamank.pixelsms.ui.alerts

import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReminderTimelineTest {
    private val zone = ZoneId.of("UTC")
    private val now = at(2026, 11, 19, hour = 10)

    private fun at(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
    ): Long = LocalDate.of(year, month, day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun reminder(
        id: Long,
        due: Long?,
        createdAt: Long = at(2026, 11, 1),
        type: ReminderType = ReminderType.CREDIT_CARD,
    ) = ReminderEntity(
        id = id,
        type = type,
        dueDate = due,
        rawSmsId = id,
        createdAt = createdAt,
    )

    @Test
    fun `splits active reminders into calendar-day sections`() {
        val groups =
            ReminderTimeline.group(
                reminders =
                    listOf(
                        reminder(1, at(2026, 11, 19)),
                        reminder(2, at(2026, 11, 20)),
                        reminder(3, at(2026, 11, 22)),
                        reminder(4, at(2026, 11, 30)),
                        reminder(5, null),
                    ),
                nowMs = now,
                zone = zone,
            )

        assertEquals(
            listOf(
                ReminderTimeSection.TODAY,
                ReminderTimeSection.TOMORROW,
                ReminderTimeSection.THIS_WEEK,
                ReminderTimeSection.LATER,
                ReminderTimeSection.NO_DATE,
            ),
            groups.map { it.section },
        )
        assertEquals(listOf(1L), groups[0].reminders.map { it.id })
        assertEquals(listOf(2L), groups[1].reminders.map { it.id })
        assertEquals(listOf(3L), groups[2].reminders.map { it.id })
        assertEquals(listOf(4L), groups[3].reminders.map { it.id })
        assertEquals(listOf(5L), groups[4].reminders.map { it.id })
    }

    @Test
    fun `late-evening due dates still use their calendar day`() {
        assertEquals(
            ReminderTimeSection.TOMORROW,
            ReminderTimeline.sectionOf(reminder(1, at(2026, 11, 20, hour = 23)), LocalDate.of(2026, 11, 19), zone),
        )
    }

    @Test
    fun `defensive past date stays in Today`() {
        assertEquals(
            ReminderTimeSection.TODAY,
            ReminderTimeline.sectionOf(reminder(1, at(2026, 11, 18)), LocalDate.of(2026, 11, 19), zone),
        )
    }

    @Test
    fun `undated reminders are listed newest message first`() {
        val groups =
            ReminderTimeline.group(
                reminders =
                    listOf(
                        reminder(1, null, createdAt = at(2026, 11, 1)),
                        reminder(2, null, createdAt = at(2026, 11, 10)),
                        reminder(3, null, createdAt = at(2026, 11, 5)),
                    ),
                nowMs = now,
                zone = zone,
            )

        assertEquals(listOf(2L, 3L, 1L), groups.single().reminders.map { it.id })
    }

    @Test
    fun `dated reminders inside a section are ordered by due time`() {
        val groups =
            ReminderTimeline.group(
                reminders =
                    listOf(
                        reminder(1, at(2026, 11, 24)),
                        reminder(2, at(2026, 11, 21)),
                        reminder(3, at(2026, 11, 22)),
                    ),
                nowMs = now,
                zone = zone,
            )

        assertEquals(listOf(2L, 3L, 1L), groups.single().reminders.map { it.id })
    }
}
