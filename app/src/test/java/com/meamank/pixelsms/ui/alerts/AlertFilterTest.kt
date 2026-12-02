package com.meamank.pixelsms.ui.alerts

import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertFilterTest {
    private fun reminder(
        id: Long,
        type: ReminderType,
    ) = ReminderEntity(
        id = id,
        type = type,
        rawSmsId = id,
        createdAt = 0L,
    )

    @Test
    fun `bills include everything except deliveries and travel`() {
        assertTrue(AlertFilter.BILLS.matches(ReminderType.CREDIT_CARD))
        assertTrue(AlertFilter.BILLS.matches(ReminderType.EMI))
        assertTrue(AlertFilter.BILLS.matches(ReminderType.DEPOSIT))
        assertTrue(AlertFilter.BILLS.matches(ReminderType.INSURANCE))
        assertTrue(AlertFilter.BILLS.matches(ReminderType.SUBSCRIPTION))
        assertTrue(AlertFilter.BILLS.matches(ReminderType.OTHER))
        assertFalse(AlertFilter.BILLS.matches(ReminderType.DELIVERY))
        assertFalse(AlertFilter.BILLS.matches(ReminderType.TRAVEL))
    }

    @Test
    fun `delivery and travel filters are exclusive`() {
        assertTrue(AlertFilter.DELIVERIES.matches(ReminderType.DELIVERY))
        assertFalse(AlertFilter.DELIVERIES.matches(ReminderType.CREDIT_CARD))
        assertTrue(AlertFilter.TRAVEL.matches(ReminderType.TRAVEL))
        assertFalse(AlertFilter.TRAVEL.matches(ReminderType.DELIVERY))
        assertTrue(AlertFilter.ALL.matches(ReminderType.DELIVERY))
        assertTrue(AlertFilter.ALL.matches(ReminderType.TRAVEL))
    }

    @Test
    fun `chip counts follow the same rules as filtering`() {
        val counts =
            AlertFilter.counts(
                listOf(
                    reminder(1, ReminderType.CREDIT_CARD),
                    reminder(2, ReminderType.EMI),
                    reminder(3, ReminderType.DELIVERY),
                    reminder(4, ReminderType.DELIVERY),
                    reminder(5, ReminderType.TRAVEL),
                ),
            )

        assertEquals(5, counts[AlertFilter.ALL])
        assertEquals(2, counts[AlertFilter.BILLS])
        assertEquals(2, counts[AlertFilter.DELIVERIES])
        assertEquals(1, counts[AlertFilter.TRAVEL])
    }
}
