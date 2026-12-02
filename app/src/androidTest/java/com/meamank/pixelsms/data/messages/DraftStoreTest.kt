package com.meamank.pixelsms.data.messages

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DraftStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences
        get() = context.getSharedPreferences("message-drafts", android.content.Context.MODE_PRIVATE)

    @Before fun clearDrafts() {
        preferences.edit().clear().commit()
    }

    @After fun clearAfterTest() {
        preferences.edit().clear().commit()
    }

    @Test fun conversationDraftSurvivesANewStoreInstance() {
        val attachment = DraftAttachment("content://media/1", "image/jpeg", "photo.jpg")
        DraftStore(context).saveConversation(
            threadId = 700_001,
            body = "See you at 5\nSecond line",
            attachments = listOf(attachment),
            nowMillis = 1_000,
        )

        val reopened = DraftStore(context)
        val draft = reopened.conversationDraft(700_001)
        assertEquals("See you at 5\nSecond line", draft?.body)
        assertEquals(listOf(attachment), draft?.attachments)
        assertEquals("See you at 5", draft?.previewSnippet())
        assertNull(reopened.composeDraft())

        reopened.clearConversation(700_001)
        assertNull(DraftStore(context).conversationDraft(700_001))
    }

    @Test fun composeDraftKeepsRecipientAndClearsWhenBlank() {
        val store = DraftStore(context)
        store.saveCompose("+1 202-555-0123", "Unsent hello", emptyList(), 1_000)
        assertEquals("+1 202-555-0123", DraftStore(context).composeDraft()?.recipient)

        store.saveCompose("", "   ", emptyList(), 2_000)
        assertNull(store.composeDraft())
        assertNull(DraftStore(context).composeDraft())
    }

    @Test fun clearingOneDraftKeepsTheOther() {
        val store = DraftStore(context)
        store.saveConversation(700_002, "Thread draft", emptyList(), 1_000)
        store.saveCompose("", "New message draft", emptyList(), 1_000)
        store.clearConversation(700_002)
        assertNull(store.conversationDraft(700_002))
        assertEquals("New message draft", store.composeDraft()?.body)
        store.clearCompose()
        assertNull(store.composeDraft())
    }
}
