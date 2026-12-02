package com.meamank.pixelsms.ui.messages

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meamank.pixelsms.data.messages.*
import com.meamank.pixelsms.ui.theme.PixelSmsTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fake banner actions only; the phone's SMS role is never changed. */
@RunWith(AndroidJUnit4::class)
class NonDefaultModeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun loadedInboxStaysVisibleAlongsideMakeDefaultBanner() {
        var requests = 0
        compose.setContent { PixelSmsTheme {
            MessagesScreen(MessagePageState(items = listOf(thread), initialLoading = false), {}, {}, {},
                readOnly = true, accessBanner = { DefaultSmsBanner({ requests++ }) })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("PixelSMS isn’t your default SMS app").assertIsDisplayed()
        compose.onNodeWithText("BANK-TEST").assertIsDisplayed()
        compose.onNodeWithText("Make default").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
        compose.onNodeWithText("Step 1 of 3").assertDoesNotExist()
    }

    @Test fun loadedHistoryRemainsVisibleAndComposerIsHidden() {
        val message = StoredMessage(1, 77, MessageTransport.SMS, "Loaded history", 1000,
            true, false, MessageDelivery.RECEIVED)
        compose.setContent { PixelSmsTheme {
            ConversationScreen(77, ConversationUiState(
                page = MessagePageState(items = listOf(message), initialLoading = false),
                conversation = thread.copy(addresses = listOf("+12025550123")),
                headerLoading = false, threadId = 77, readOnly = true), {}, {}, {},
                accessBanner = { DefaultSmsBanner({}) })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("Loaded history").assertIsDisplayed()
        compose.onNodeWithText("Make default").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test fun emptySessionExplainsThatMessagesMustBeLoadedAgain() {
        compose.setContent { PixelSmsTheme {
            MessagesScreen(MessagePageState(initialLoading = false), {}, {}, {},
                readOnly = true, accessBanner = { DefaultSmsBanner({}) })
        } }
        compose.waitForIdle()
        compose.onNodeWithText("No messages loaded in this session. Make PixelSMS default to load your conversations.")
            .assertIsDisplayed()
        compose.onNodeWithText("Make default").assertIsEnabled()
    }

    companion object { private val thread = StoredThread(77, listOf("BANK-TEST"), "Loaded preview", 1000, false, false) }
}
