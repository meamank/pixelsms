package com.meamank.pixelsms.ui.messages

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meamank.pixelsms.data.messages.*
import com.meamank.pixelsms.ui.theme.PixelSmsTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BubbleInteractionTest {
    @get:Rule val compose = createComposeRule()
    @Test fun longPressOpensActionsAndInfoOpensMetadataBottomSheet() {
        show()
        compose.onNodeWithText("Synthetic bubble").performClick()
        compose.onNodeWithContentDescription("Message details").assertDoesNotExist()
        compose.onNodeWithText("Synthetic bubble").performTouchInput { longClick() }
        for (name in listOf("Copy text", "Forward", "Set reminder", "Star", "Select messages", "Message details"))
            compose.onNodeWithContentDescription(name).assertIsDisplayed()
        capture("bubble-toolbar.png")
        compose.onNodeWithContentDescription("Message details").performClick()
        compose.onNodeWithText("Message Details").assertIsDisplayed()
        compose.onNodeWithText("SIM: Jio").assertIsDisplayed()
        compose.onNodeWithText("To: +12025550123").assertIsDisplayed()
        compose.onNodeWithText("Delivery Status: Delivered").assertIsDisplayed()
        capture("message-details.png")
    }
    @Test fun sentAndDeliveredTicksHaveDistinctAccessibleStates() {
        compose.setContent { PixelSmsTheme { MessageBubble(ConversationMessage(1,77,"Test",1000,true,
            delivery=MessageDelivery.SENT, simName="Jio")) } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Sent").assertExists()
        compose.onNodeWithContentDescription("Delivered").assertDoesNotExist()
        compose.onNodeWithText("Jio").assertIsDisplayed()
    }
    @Test fun selectingMessageShowsContextActionsAndClearSelectionWorks() {
        show(); compose.onNodeWithText("Synthetic bubble").performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Select messages").performClick()
        compose.onNodeWithText("1 selected").assertIsDisplayed()
        compose.onNodeWithContentDescription("Delete selected").performClick()
        compose.onNodeWithText("Delete 1 messages?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithContentDescription("Clear selection").performClick()
        compose.onNodeWithText("1 selected").assertDoesNotExist()
    }
    private fun capture(name: String) {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        java.io.File(instrumentation.targetContext.cacheDir, name).outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun show() {
        val message=StoredMessage(900000099,77,MessageTransport.SMS,"Synthetic bubble",1700000000000,true,true,
            MessageDelivery.DELIVERED,subscriptionId=7,simName="Jio",sentTimestampMillis=1700000001000,address="+12025550123")
        compose.setContent { PixelSmsTheme { ConversationScreen(77,ConversationUiState(
            page=MessagePageState(items=listOf(message),initialLoading=false),
            conversation=StoredThread(77,listOf("+12025550123"),"Synthetic bubble",1700000000000,false,false),
            headerLoading=false,threadId=77),{},{},{}) } }
        compose.waitForIdle()
    }
}
