package com.meamank.pixelsms.ui.messages

import org.junit.Assert.*
import org.junit.Test

class MessageClassifierTest {
    @Test fun categoriesUseConservativeSenderAndTextHints() {
        assertEquals(MessageCategory.Personal, MessageClassifier.category(listOf("+1 202-555-0123"), "payment due"))
        assertEquals(MessageCategory.Transactions, MessageClassifier.category(listOf("HDFC-BK"), "Rs.250 debited from a/c"))
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(listOf("SHOP"), "Weekend sale: 50% off"))
        assertNull(MessageClassifier.category(listOf("OTP-SVC"), "Your code is 123456"))
        assertFalse(isSmsRecipient("+12,34"))
        assertFalse(isSmsRecipient("*123#"))
        // Address-book formatting must not block a picked contact.
        assertTrue(isSmsRecipient("+91 98765 43210"))
        assertTrue(isSmsRecipient("(202) 555-0123"))
    }

    @Test fun recipientFieldsSupportGroupsAndRejectServiceSenders() {
        assertEquals(listOf("+1 202-555-0123"), parseRecipients("+1 202-555-0123"))
        assertEquals(
            listOf("+12025550123", "+1 202-555-0124"),
            parseRecipients(" +12025550123 , +1 202-555-0124; +12025550123 "),
        )
        assertTrue(isSmsRecipientList("+12025550123, +12025550124"))
        assertFalse(isSmsRecipientList(""))
        assertFalse(isSmsRecipientList("BANK"))
        assertFalse(isSmsRecipientList((1..21).joinToString(",") { "1202555%04d".format(it) }))
    }

    @Test fun shortCodesAreNotPersonalThreads() {
        // A 5-digit short code is a service/marketing sender, not a person.
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("57575"), "Flat 50% off on your next order. Shop now and save big. Offer valid today only."))
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("57575701"), "Hurry! Exclusive deal on your favourite brands. Buy now."))
        // A short code can still be an OTP sender and must stay uncategorised.
        assertNull(MessageClassifier.category(
            listOf("59039149"), "Your Stripe verification code is: 398984. Don't share this code with anyone."))
    }

    @Test fun realPhoneNumbersStayPersonalEvenWithMarketingWords() {
        assertEquals(MessageCategory.Personal, MessageClassifier.category(
            listOf("+91 91170 20804"), "Guaranteed profit! Technical buy setups ready, join now."))
    }

    @Test fun promotionalHeadersArePromotions() {
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("AB-ARWINF-P"), "Ready to recharge? Recharge with Rs. 0 platform fee. Recharge now."))
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("AX-ARTXTM-P"), "T20 Cricket Championship starts soon, LIVE on JioHotstar."))
    }

    @Test fun transactionalMessagesFromPromotionalLookingSendersStayTransactions() {
        assertEquals(MessageCategory.Transactions, MessageClassifier.category(
            listOf("AD-HDFCBK-S"), "Rs.250 debited from a/c XX1234. Avl Bal Rs.5,000."))
        assertEquals(MessageCategory.Transactions, MessageClassifier.category(
            listOf("AD-HDFCBK-S"), "Txn Rs.40.00"))
        assertEquals(MessageCategory.Transactions, MessageClassifier.category(
            listOf("BG-FLPKRT-S"), "Refund of Rs.203.0 for your Flipkart order is successfully processed."))
        assertEquals(MessageCategory.Transactions, MessageClassifier.category(
            listOf("AD-HDFCBK-T"), "Sent Rs.500.00"))
    }

    @Test fun serviceAlertsAreNotStolenByTheMarketingLexicon() {
        assertNull(MessageClassifier.category(
            listOf("AD-ICICIT-S"), "Your ICICI Bank Relationship Manager will now call you from our official service number."))
        assertNull(MessageClassifier.category(
            listOf("JM-YESBNK-S"), "Dear Cardholder, Your loan request is pending."))
        assertNull(MessageClassifier.category(
            listOf("AD-HEROMB-S"), "613147 is your One Time Password (OTP) for Hero App. Do not disclose it."))
    }

    @Test fun oneTimeCodesAreNotFiledAsTransactions() {
        assertNull(MessageClassifier.category(
            listOf("JM-HDFCBK-S"),
            "OTP is 570026 for txn of INR 309.00 at GROFERS COM on HDFC Bank card ending 5784. Do not share."))
        assertNull(MessageClassifier.category(
            listOf("JK-PHONPE-S"),
            "Payment safety tips from PhonePe: Don't share your UPI PIN, CVV, or OTP."))
    }

    @Test fun regionalMarketingCopyIsRecognised() {
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("AD-AIRTEL-S"), "इस ऑफर का लाभ उठाएं, 50% छूट के साथ।"))
        assertEquals(MessageCategory.Promotions, MessageClassifier.category(
            listOf("AD-AIRTEL-S"), "आज ही खरीदें और कैशबैक पाएं।"))
    }
}
