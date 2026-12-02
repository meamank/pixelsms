package com.meamank.pixelsms.ui.messages

import com.meamank.pixelsms.data.messages.MessageTransport
import com.meamank.pixelsms.data.messages.MessageDelivery
import com.meamank.pixelsms.data.messages.MessagePart

data class ConversationMessage(
    val id: Long,
    val conversationId: Long,
    val body: String,
    val timestampMillis: Long,
    val isOutgoing: Boolean,
    val transport: MessageTransport = MessageTransport.SMS,
    val delivery: MessageDelivery = if (isOutgoing) MessageDelivery.SENT else MessageDelivery.RECEIVED,
    val attachments: List<MessagePart> = emptyList(),
    val subscriptionId: Int = -1, val simName: String? = null,
    val sentTimestampMillis: Long? = null, val address: String? = null,
    val rawStatus: Int? = null, val errorCode: Int? = null
) {
    val key get() = "${transport.name}-$id"
}

val sampleConversationMessages: List<ConversationMessage> =
    sampleConversations.flatMap { conversation ->

        fun earlierMessage(
            sequence: Int,
            minutesBefore: Long,
            body: String,
            isOutgoing: Boolean = false
        ) = ConversationMessage(
            id = conversation.id * 100L + sequence,
            conversationId = conversation.id,
            body = body,
            timestampMillis = conversation.timestampMillis -
                    minutesBefore * 60_000L,
            isOutgoing = isOutgoing
        )

        val earlierMessages = when (conversation.id) {
            1L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 180,
                    body = "Hey! Want to try that new place for dinner?"
                ),
                earlierMessage(
                    sequence = 2,
                    minutesBefore = 170,
                    body = "Sounds good. What time were you thinking?",
                    isOutgoing = true
                ),
                earlierMessage(
                    sequence = 3,
                    minutesBefore = 160,
                    body = "Around 8? I can check if they have a table."
                ),
                earlierMessage(
                    sequence = 4,
                    minutesBefore = 145,
                    body = "Let me finish work and confirm.",
                    isOutgoing = true
                )
            )

            2L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 300,
                    body = "Rs.50,000.00 credited to A/c XX4821. " +
                            "Available balance: Rs.55,790.50."
                ),
                earlierMessage(
                    sequence = 2,
                    minutesBefore = 120,
                    body = "Rs.1,200.00 debited from A/c XX4821 via UPI " +
                            "to GREEN MART. Available balance: Rs.54,590.50."
                )
            )

            3L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 150,
                    body = "Leaving now. Should be home in a couple of hours."
                ),
                earlierMessage(
                    sequence = 2,
                    minutesBefore = 140,
                    body = "Okay, travel safely. Let me know when you reach.",
                    isOutgoing = true
                )
            )

            4L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 2_880,
                    body = "Rs.3,200.00 spent on your ICICI Bank credit " +
                            "card XX9012 at RELIANCE DIGITAL."
                ),
                earlierMessage(
                    sequence = 2,
                    minutesBefore = 1_440,
                    body = "Rs.850.00 spent on your ICICI Bank credit " +
                            "card XX9012 at CAFE COFFEE DAY."
                )
            )

            5L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 1_440,
                    body = "Fresh styles just landed! Explore new arrivals " +
                            "and save on selected brands. Terms apply."
                )
            )

            6L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 240,
                    body = "Rs.720.00 debited from A/c XX7903 via UPI " +
                            "to FRESH MARKET. Available balance: Rs.11,280.00."
                )
            )

            7L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 1_440,
                    body = "Hello residents, entrance maintenance is planned " +
                            "for this weekend. Timing details will follow."
                ),
                earlierMessage(
                    sequence = 2,
                    minutesBefore = 1_420,
                    body = "Thanks for letting us know. Please share the " +
                            "vehicle parking arrangements too.",
                    isOutgoing = true
                )
            )

            8L -> listOf(
                earlierMessage(
                    sequence = 1,
                    minutesBefore = 2_880,
                    body = "Make your evening delicious! Explore today's " +
                            "pizza combos at participating stores. Terms apply."
                )
            )

            else -> emptyList()
        }

        val latestMessage = ConversationMessage(
            id = conversation.id * 100L + 99L,
            conversationId = conversation.id,
            body = conversation.preview,
            timestampMillis = conversation.timestampMillis,
            isOutgoing = false
        )

        earlierMessages + latestMessage
    }
