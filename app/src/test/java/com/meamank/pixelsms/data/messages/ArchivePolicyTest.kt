package com.meamank.pixelsms.data.messages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivePolicyTest {
    @Test fun newerMessagesReviveAnArchivedThread() {
        val entry = ArchiveEntry(threadId = 7, archivedAtMillis = 1_000)
        assertTrue(ArchivePolicy.isArchived(entry, latestMessageMillis = 1_000))
        assertTrue(ArchivePolicy.isArchived(entry, latestMessageMillis = 999))
        assertFalse(ArchivePolicy.isArchived(entry, latestMessageMillis = 1_001))
        assertFalse(ArchivePolicy.isArchived(null, latestMessageMillis = 1))
    }

    @Test fun archivingNeverPredatesTheLatestMessage() {
        assertEquals(1_000L, ArchivePolicy.archivedAt(latestMessageMillis = 500, nowMillis = 1_000))
        assertEquals(2_000L, ArchivePolicy.archivedAt(latestMessageMillis = 2_000, nowMillis = 1_000))
    }

    @Test fun entriesRoundTripAndRejectMalformedValues() {
        val entry = ArchiveEntry(threadId = 42, archivedAtMillis = 1_700_000_000_000)
        assertEquals(entry, ArchivePolicy.decode(ArchivePolicy.encode(entry)))
        for (bad in listOf("", "42", ":100", "0:100", "-3:100", "42:", "42:x", "42:1x", "x:1")) {
            assertNull(bad, ArchivePolicy.decode(bad))
        }
    }
}
