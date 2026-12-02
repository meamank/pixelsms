package com.meamank.pixelsms.ui.alerts

import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderSearchSortTest {
    private fun reminder(
        id: Long,
        title: String,
        due: Long?,
        amount: Double? = null,
        notes: String? = null,
    ) = ReminderEntity(
        id = id,
        type = ReminderType.OTHER,
        bankName = title,
        dueDate = due,
        totalDue = amount,
        label = notes,
        rawSmsId = 0,
        createdAt = id,
    )

    @Test fun searchMatchesTitleNotesTypeAndAmount() {
        val bill = reminder(1, "Electricity bill", 100, 500.0, "Flat 4")
        assertTrue(ReminderSearch.matches(bill, "electric"))
        assertTrue(ReminderSearch.matches(bill, "flat"))
        assertTrue(ReminderSearch.matches(bill, "OTHER"))
        assertTrue(ReminderSearch.matches(bill, "500"))
        assertFalse(ReminderSearch.matches(bill, "water"))
        assertTrue(ReminderSearch.matches(bill, "  "))
    }

    @Test fun sortsByDateNewestAmountAndName() {
        val first = reminder(1, "Zeta", 300, 100.0)
        val second = reminder(2, "alpha", 100, 900.0)
        val third = reminder(3, "Beta", 200, null)
        val all = listOf(first, second, third)

        assertEquals(listOf(2L, 3L, 1L), all.sortedWith(ReminderSort.DUE_DATE.comparator()).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), all.sortedWith(ReminderSort.NEWEST.comparator()).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), all.sortedWith(ReminderSort.AMOUNT.comparator()).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), all.sortedWith(ReminderSort.NAME.comparator()).map { it.id })
    }
}
