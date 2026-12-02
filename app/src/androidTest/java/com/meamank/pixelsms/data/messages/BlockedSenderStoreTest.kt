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
class BlockedSenderStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences
        get() = context.getSharedPreferences("message-blocklist", android.content.Context.MODE_PRIVATE)

    @Before fun clearBlocklist() {
        preferences.edit().clear().commit()
    }

    @After fun clearAfterTest() {
        preferences.edit().clear().commit()
    }

    @Test fun blockedNumbersPersistAndMatchAcrossFormatting() {
        val store = BlockedSenderStore(context)
        assertTrue(store.add("+91 98765 43210"))
        assertTrue(store.isBlocked("9876543210"))
        assertTrue(store.isBlocked("098765 43210"))
        assertFalse(store.add("9876543210"))
        assertEquals(1, store.entries().size)

        val reopened = BlockedSenderStore(context)
        assertTrue(reopened.isBlocked("9876543210"))
        reopened.removeByAddress("9876543210")
        assertFalse(BlockedSenderStore(context).isBlocked("9876543210"))
    }

    @Test fun senderIdsAreCaseInsensitiveAndGroupsAreOnlyBlockedWhenAllAre() {
        val store = BlockedSenderStore(context)
        assertTrue(store.add("VM-HDFCBK"))
        assertTrue(store.isBlocked("vm-hdfcbk"))
        assertTrue(store.add("9876543210"))
        assertTrue(store.isThreadBlocked(listOf("9876543210")))
        assertFalse(store.isThreadBlocked(listOf("9876543210", "+12025550123")))
        assertFalse(store.isThreadBlocked(emptyList()))
        store.removeAll()
        assertTrue(store.entries().isEmpty())
        assertFalse(store.isBlocked("VM-HDFCBK"))
    }

    @Test fun invalidAddressesAreNotStored() {
        val store = BlockedSenderStore(context)
        assertFalse(store.add("   "))
        assertFalse(store.add("bad\nsender"))
        assertTrue(store.entries().isEmpty())
    }

}
