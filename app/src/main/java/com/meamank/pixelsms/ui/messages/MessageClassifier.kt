package com.meamank.pixelsms.ui.messages

/**
 * Conservative display hints, not a transaction parser.
 *
 * Order matters: genuine alerts and one-time codes win over marketing words, so a
 * bank SMS that mentions a "cashback credited" stays in Transactions and an OTP is
 * never filed under Promotions. Only senders that look like real phone numbers
 * count as Personal - short codes (57575, 59039149) are service or marketing
 * senders and must fall through to the text rules.
 */
object MessageClassifier {
    private val transaction = Regex(
        "\\b(debited|credited|transaction|txn|spent|withdrawn|deposited|payment|paid|sent|received|refund|balance|statement|due|a/c)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** OTPs and verification codes are neither transactions nor promotions. */
    private val oneTimeCode = Regex(
        "\\b(otp|one[\\s-]*time[\\s-]*password|verification code|code is|do not share)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** TRAI/DLT promotional headers use a -P suffix; -S/-T/-G are service classes. */
    private val promotionalSender = Regex("(?:^|[-_])P$|\\bPROMO\\b", RegexOption.IGNORE_CASE)

    /**
     * Scoped marketing vocabulary. Bare financial words ("loan", "insurance",
     * "statement", "account") are deliberately absent: on real inboxes those are
     * mostly service alerts, and the transaction rule already claims them.
     */
    private val promotion = Regex(
        "\\b(offer|sale|discount|cashback|coupon|voucher|promo|deal|gift|redeem|exclusive|hurry|unsubscribe|shop|buy|book|win|won|prize|rewards?|freebie|giveaway)\\b" +
            "|\\d+\\s*%\\s*(off|discount)|flat\\s+\\d|save\\s+up\\s+to|valid\\s+(till|until)|last\\s+chance" +
            "|apply\\s+now|book\\s+now|buy\\s+now|shop\\s+now|order\\s+now|recharge\\s+now|download\\s+now" +
            "|t&c|terms\\s+apply",
        RegexOption.IGNORE_CASE,
    )

    private val promotionHindi = Regex("ऑफर|छूट|सेल|कैशबैक|फ्री|मुफ़्त|इनाम|जीत|सीमित")

    fun category(addresses: List<String>, preview: String?): MessageCategory? {
        val text = preview.orEmpty()
        return when {
            addresses.isNotEmpty() && addresses.all(::isPhoneNumber) -> MessageCategory.Personal
            // A one-time code is never a completed transaction, even when the alert
            // mentions the txn it authorises or "don't share OTP" safety tips.
            oneTimeCode.containsMatchIn(text) -> null
            transaction.containsMatchIn(text) -> MessageCategory.Transactions
            addresses.any { promotionalSender.containsMatchIn(it) } -> MessageCategory.Promotions
            promotion.containsMatchIn(text) || promotionHindi.containsMatchIn(text) -> MessageCategory.Promotions
            else -> null
        }
    }

    /** A real phone number (10+ digits), unlike a 5-8 digit short code or alphanumeric header. */
    private fun isPhoneNumber(address: String): Boolean {
        val digits = address.filterNot { it in " ()-." }.removePrefix("+")
        return digits.length >= 10 && digits.all { it in '0'..'9' }
    }
}
