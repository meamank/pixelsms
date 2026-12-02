package com.meamank.pixelsms.data.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedSenderRulesTest {
    @Test fun phoneFormatsShareTheLastTenDigits() {
        val key = BlockedSenderRules.keyOf("+91 98765 43210")!!
        assertEquals("phone:9876543210", key)
        assertEquals(key, BlockedSenderRules.keyOf("9876543210"))
        assertEquals(key, BlockedSenderRules.keyOf("098765 43210"))
        assertTrue(BlockedSenderRules.matches(key, "9876543210"))
        assertFalse(BlockedSenderRules.matches(key, "9876543211"))
    }

    @Test fun shortCodesAndSenderIdsMatchExactlyIgnoringCase() {
        assertEquals("id:57575", BlockedSenderRules.keyOf("57575"))
        assertFalse(BlockedSenderRules.matches(BlockedSenderRules.keyOf("57575"), "57576"))
        assertEquals("id:vm-hdfcbk", BlockedSenderRules.keyOf("VM-HDFCBK"))
        assertTrue(BlockedSenderRules.matches(BlockedSenderRules.keyOf("VM-HDFCBK"), "vm-hdfcbk"))
        assertEquals("phone:59039149", BlockedSenderRules.keyOf("59039149"))
    }

    @Test fun malformedAddressesAreRejected() {
        for (bad in listOf(null, "", "   ", "line\nbreak", "a".repeat(65))) {
            assertNull(BlockedSenderRules.keyOf(bad))
        }
    }

    @Test fun entriesRoundTripAndRejectMismatchedKeys() {
        val entry = BlockedSender("phone:9876543210", "+91 98765 43210")
        assertEquals(entry, BlockedSenderRules.decode(BlockedSenderRules.encode(entry)))
        assertNull(BlockedSenderRules.decode("phone:9876543210\t9999999999"))
        assertNull(BlockedSenderRules.decode(""))
        assertNull(BlockedSenderRules.decode("no-tab"))
    }
}
