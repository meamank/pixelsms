package com.meamank.pixelsms.data.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScheduledMessageStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences
        get() = context.getSharedPreferences("message-scheduled", android.content.Context.MODE_PRIVATE)

    @Before fun clearScheduled() {
        preferences.edit().clear().commit()
    }

    @After fun clearAfterTest() {
        preferences.edit().clear().commit()
    }

    private fun message(id: String, at: Long, body: String = "Scheduled body") = ScheduledMessage(
        id = id,
        recipients = listOf("+12025550123"),
        body = body,
        subscriptionId = 7,
        scheduledAtMillis = at,
        createdAtMillis = 1,
    )

    @Test fun pendingMessagesPersistAndRemainSorted() {
        val store = ScheduledMessageStore(context)
        store.add(message("b", 2_000))
        store.add(message("a", 1_000))
        val reopened = ScheduledMessageStore(context)
        assertEquals(listOf("a", "b"), reopened.all().map { it.id })
        assertEquals(listOf("a", "b"), reopened.pending().map { it.id })
        assertNotNull(reopened.find("a"))
        reopened.markSent("a")
        assertNull(reopened.find("a"))
        assertEquals(listOf("b"), ScheduledMessageStore(context).all().map { it.id })
    }

    @Test fun failuresAreRetainedWithAReasonUntilDismissed() {
        val store = ScheduledMessageStore(context)
        store.add(message("fail", 1_000))
        store.markFailed("fail", "PixelSMS is no longer the default SMS app.")
        val failed = ScheduledMessageStore(context).find("fail")
        assertEquals(ScheduledMessageState.FAILED, failed?.state)
        assertEquals("PixelSMS is no longer the default SMS app.", failed?.error)
        assertEquals(0, ScheduledMessageStore(context).pending().size)
        store.remove("fail")
        assertNull(ScheduledMessageStore(context).find("fail"))
    }

    @Test fun invalidMessagesCannotBeStored() {
        val store = ScheduledMessageStore(context)
        assertThrows(IllegalArgumentException::class.java) {
            store.add(message("empty", 1_000, body = "  "))
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.add(message("no-recipients", 1_000).copy(recipients = emptyList()))
        }
    }
}
