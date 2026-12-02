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
class MutedSenderStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences
        get() = context.getSharedPreferences("message-muted", android.content.Context.MODE_PRIVATE)

    @Before fun clearMuted() {
        preferences.edit().clear().commit()
    }

    @After fun clearAfterTest() {
        preferences.edit().clear().commit()
    }

    @Test fun mutedSendersPersistAndMatchAcrossFormatting() {
        val store = MutedSenderStore(context)
        assertTrue(store.mute("+91 98765 43210"))
        assertTrue(store.isMuted("9876543210"))
        assertTrue(store.isMuted("098765 43210"))
        assertFalse(store.mute("9876543210"))
        assertEquals(1, store.entries().size)

        val reopened = MutedSenderStore(context)
        assertTrue(reopened.isMuted("9876543210"))
        reopened.unmuteByAddress("9876543210")
        assertFalse(MutedSenderStore(context).isMuted("9876543210"))
    }

    @Test fun senderIdsAreCaseInsensitiveAndInvalidAddressesAreIgnored() {
        val store = MutedSenderStore(context)
        assertTrue(store.mute("VM-HDFCBK"))
        assertTrue(store.isMuted("vm-hdfcbk"))
        assertFalse(store.mute("   "))
        assertFalse(store.isMuted("bad\nsender"))
        assertEquals(1, store.entries().size)

        store.unmuteByAddress("vm-hdfcbk")
        assertTrue(store.entries().isEmpty())
        assertFalse(store.isMuted("VM-HDFCBK"))
    }
}
