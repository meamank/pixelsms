package com.meamank.pixelsms.data.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArchiveStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences
        get() = context.getSharedPreferences("message-archive", android.content.Context.MODE_PRIVATE)

    @Before fun clearArchive() {
        preferences.edit().clear().commit()
    }

    @After fun clearAfterTest() {
        preferences.edit().clear().commit()
    }

    @Test fun entriesPersistAndNewerMessagesRevive() {
        val first = ArchiveStore(context)
        first.archive(threadId = 900_001, latestMessageMillis = 1_000, nowMillis = 5_000)
        assertTrue(first.isArchived(900_001, 5_000))
        assertFalse(first.isArchived(900_001, 5_001))
        assertEquals(5_000L, first.entryFor(900_001)?.archivedAtMillis)

        // A new instance reads the same preference file, like a process restart.
        val reopened = ArchiveStore(context)
        assertTrue(reopened.isArchived(900_001, 4_000))
        reopened.unarchive(900_001)
        assertFalse(ArchiveStore(context).isArchived(900_001, 4_000))
    }

    @Test fun pruneDropsOnlyRevivedThreads() {
        val store = ArchiveStore(context)
        store.archive(threadId = 900_002, latestMessageMillis = 1_000, nowMillis = 5_000)
        store.archive(threadId = 900_003, latestMessageMillis = 1_000, nowMillis = 5_000)
        store.prune(
            listOf(
                StoredThread(900_002, listOf("+12025550123"), "old", 1_000, false, false),
                StoredThread(900_003, listOf("+12025550124"), "new", 6_000, false, false),
            ),
        )
        assertTrue(store.isArchived(900_002, 1_000))
        assertFalse(store.isArchived(900_003, 1_000))
        assertFalse(store.isArchived(900_002, 6_000))
    }

    @Test fun unarchiveAllClearsEverything() {
        val store = ArchiveStore(context)
        store.archive(900_004, 1_000, 5_000)
        store.archive(900_005, 1_000, 5_000)
        store.unarchiveAll()
        assertFalse(store.isArchived(900_004, 1_000))
        assertFalse(ArchiveStore(context).isArchived(900_005, 1_000))
    }
}
