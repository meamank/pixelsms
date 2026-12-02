package com.meamank.pixelsms.ui.messages

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meamank.pixelsms.data.messages.*
import com.meamank.pixelsms.ui.theme.PixelSmsTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** UI fixtures only. No phone inbox access or SMS role changes. */
@RunWith(AndroidJUnit4::class)
class RealMessageScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun inboxClickUsesAndroidThreadIdAndShowsNoSampleConversations() {
        var opened: Long? = null
        compose.setContent {
            PixelSmsTheme {
                MessagesScreen(MessagePageState(items = listOf(StoredThread(7001, listOf("BANK-TEST"),
                    "Synthetic transaction", 1700000000000, true, false)), initialLoading = false),
                    onConversationClick = { opened = it }, onLoadMore = {}, onRetry = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("BANK-TEST").performClick()
        compose.runOnIdle { assertEquals(7001L, opened) }
        compose.onNodeWithText("Ananya Sharma").assertDoesNotExist()
    }

    @Test fun sameNumericIdInSmsAndMmsDoesNotCollideInHistory() {
        show(ConversationUiState(page = MessagePageState(items = listOf(
            message(5, "MMS body", 2000).copy(transport = MessageTransport.MMS),
            message(5, "SMS body", 1000)), initialLoading = false), conversation = thread,
            headerLoading = false, threadId = 77))
        compose.onNodeWithText("MMS body").assertIsDisplayed()
        compose.onNodeWithText("SMS body").assertIsDisplayed()
    }

    @Test fun failedOutgoingMessageIsNotPresentedAsSuccessfullySent() {
        compose.setContent {
            PixelSmsTheme { MessageBubble(ConversationMessage(1, 77, "Synthetic failed reply", 1000,
                isOutgoing = true, delivery = MessageDelivery.FAILED)) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Failed to send").assertIsDisplayed()
    }

    @Test fun appendingOlderHistoryKeepsTheVisibleMessagePosition() {
        fun page(count: Int) = ConversationUiState(
            page = MessagePageState(items = (0 until count).map {
                message(it.toLong(), "Message $it", 1700000000000 - it * 60000L)
            }, initialLoading = false), conversation = thread, headerLoading = false, threadId = 77)
        val state = mutableStateOf(page(30))
        compose.setContent { PixelSmsTheme { ConversationScreen(77, state.value, {}, {}, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("conversation-history").performScrollToNode(hasText("Message 20"))
        val previous = compose.onNodeWithText("Message 20").fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { state.value = page(60) }
        compose.waitForIdle()
        val current = compose.onNodeWithText("Message 20").fetchSemanticsNode().boundsInRoot.top
        assertEquals(previous, current, 1f)
    }

    @Test fun providerErrorsOfferRetryInsteadOfAnEmptyInbox() {
        var retries = 0
        compose.setContent {
            PixelSmsTheme { MessagesScreen(MessagePageState(initialLoading = false, error = MessageLoadError.LOAD),
                onConversationClick = {}, onLoadMore = {}, onRetry = { retries++ }) }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Messages couldn’t be loaded. Try again.").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
        compose.onNodeWithText("No conversations yet").assertDoesNotExist()
    }

    private fun show(state: ConversationUiState) {
        compose.setContent { PixelSmsTheme { ConversationScreen(77, state, {}, {}, {}) } }
        compose.waitForIdle()
    }
    companion object {
        private val thread = StoredThread(77, listOf("+12025550123"), null, 2000, false, false)
        private fun message(id: Long, text: String, time: Long) = StoredMessage(id, 77,
            MessageTransport.SMS, text, time, true, false, MessageDelivery.RECEIVED)
    }
}
