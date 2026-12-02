package com.meamank.pixelsms.ui.messages

data class MessageConversation(
    val id: Long,
    val sender: String,
    val address: String,
    val preview: String,
    val timestampMillis: Long,
    val category: MessageCategory?,
    val isUnread: Boolean,
    /** Contact thumbnail for a one-to-one thread, when the address book has one. */
    val photoUri: String? = null,
    /** Every participant address, used for group replies. */
    val addresses: List<String> = emptyList(),
)

private fun sampleTimestamp(daysAgo: Int, hour: Int, minute: Int): Long =
    java.util.Calendar.getInstance().apply {
        add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
        set(java.util.Calendar.HOUR_OF_DAY, hour)
        set(java.util.Calendar.MINUTE, minute)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

val sampleConversations = listOf(
    MessageConversation(
        id = 1L,
        sender = "Ananya Sharma",
        address = "+919876543210",
        preview = "Are we still meeting for dinner? I'll book a table once you confirm.",
        timestampMillis = sampleTimestamp(0, 18, 10),
        category = MessageCategory.Personal,
        isUnread = true
    ),
    MessageConversation(
        id = 2L,
        sender = "HDFC Bank",
        address = "VM-HDFCBK",
        preview = "Rs.2,450.00 debited from A/c XX4821 via UPI to AMAZON. " +
                "Available balance: Rs.52,140.50.",
        timestampMillis = sampleTimestamp(0, 16, 35),
        category = MessageCategory.Transactions,
        isUnread = true
    ),
    MessageConversation(
        id = 3L,
        sender = "Dad",
        address = "+919876543211",
        preview = "Reached home safely. Call me when you're free.",
        timestampMillis = sampleTimestamp(0, 14, 20),
        category = MessageCategory.Personal,
        isUnread = false
    ),
    MessageConversation(
        id = 4L,
        sender = "ICICI Bank Credit Card",
        address = "VM-ICICIB",
        preview = "Your credit card XX9012 statement is ready. Total due: Rs.12,850.00. " +
                "Minimum due: Rs.650.00. Pay by 28 Oct 2026.",
        timestampMillis = sampleTimestamp(0, 11, 5),
        category = MessageCategory.Transactions,
        isUnread = false
    ),
    MessageConversation(
        id = 5L,
        sender = "Myntra End of Season Sale",
        address = "AD-MYNTRA",
        preview = "Your wishlist deserves an upgrade! Get up to 60% off selected styles. " +
                "Extra discounts on eligible orders. Terms apply.",
        timestampMillis = sampleTimestamp(0, 9, 15),
        category = MessageCategory.Promotions,
        isUnread = false
    ),
    MessageConversation(
        id = 6L,
        sender = "ICICI Bank",
        address = "VM-ICICIB",
        preview = "Your A/c XX7903 has been credited with Rs.5,000.00. " +
                "Available balance: Rs.16,280.00.",
        timestampMillis = sampleTimestamp(1, 19, 40),
        category = MessageCategory.Transactions,
        isUnread = true
    ),
    MessageConversation(
        id = 7L,
        sender = "Apartment Residents Committee",
        address = "+919876543212",
        preview = "Reminder: maintenance work is scheduled for Saturday morning. " +
                "Please move vehicles away from the entrance before 8 AM.",
        timestampMillis = sampleTimestamp(1, 17, 25),
        category = MessageCategory.Personal,
        isUnread = false
    ),
    MessageConversation(
        id = 8L,
        sender = "Domino's",
        address = "AD-DOMINO",
        preview = "Pizza night? Get a special discount on your next order. " +
                "Offer valid at participating stores. Terms apply.",
        timestampMillis = sampleTimestamp(1, 12, 30),
        category = MessageCategory.Promotions,
        isUnread = true
    )
)
