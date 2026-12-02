package com.meamank.pixelsms.data.sms
import org.junit.Assert.*
import org.junit.Test
class SmsDeliveryStateTest {
    @Test fun onlyConfirmedCompleteReportsMeanDelivered() {
        var value = SmsSendAttempt("test", 1, 2, deliveryRequested = true)
        value = value.recordDelivery(0, 0).recordDelivery(1, 32)
        assertFalse(value.deliveryComplete)
        assertTrue(value.recordDelivery(1, 0).deliveryComplete)
        assertFalse(value.recordDelivery(1, 1).deliveryComplete)
        assertTrue(value.recordDelivery(1, 64).deliveryFailed)
    }
    @Test fun terminalReportsIgnoreDuplicatesAndPendingReportsCanAdvance() {
        val value = SmsSendAttempt("test", 1, 1, deliveryRequested = true).recordDelivery(0, 32).recordDelivery(0, 0)
        assertEquals(value, value.recordDelivery(0, 64))
        assertTrue(value.deliveryComplete)
    }
}
