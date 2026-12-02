package com.meamank.pixelsms.domain.parser

/**
 * Resolves the account/card TAIL a message refers to, so every spelling of
 * the SAME account lands on one value and one account row.
 *
 * Issuers mask the same number in many ways: `X6731`, `XX6731`,
 * `XXXXX246731` (SBI's 11-digit account), `A/c No. XXXXXXXX6731`,
 * `••••6731`, `XXXX-6731`, `4375X9012` (BIN + mask + tail), and the grouped
 * card `4315-81XX-XXXX-4001`. All of these identify the last four digits
 * (`6731`), which is the only key the app stores and matches on. Chasing
 * each template with its own regex is what produced a second account for
 * one SBI account, so the rules live here once and both parsers use them.
 *
 * The extractor is order-sensitive:
 * 1. a grouped card number (its LAST group is the tail - the first is BIN);
 * 2. a keyword-led `a/c`/`acct`/`account`/`card` tail in any mask spelling;
 * 3. a masked tail right after a bank name (`HDFC Bank XX8709`).
 *
 * A plain, unmasked run is deliberately capped at 4 digits for transactions,
 * because "JioHotstar account 7011724367" is a subscription id, not a bank
 * account. Billers that legitimately print a full account number opt into
 * [extract]'s `allowLongUnmasked`, which keeps the last four digits.
 */
internal object AccountTail {
    /** Chars stored and matched for an account: the last four digits. */
    private const val TAIL_LENGTH = 4

    /** Below three visible digits a "tail" cannot identify an account. */
    private const val MIN_TAIL = 3

    /** Mask characters issuers actually use: X, star, bullet, middot, #, ~, ellipsis. */
    private const val MASK = "[Xx*•·#~…]"

    /**
     * Grouped masked card number: `4315-81XX-XXXX-4001` /
     * `4315 81XX XXXX 4001`. The LAST group is the card's tail.
     */
    private val GROUPED =
        Regex(
            "(?<!\\d)\\d{4}[- ][\\dXx*•·#~…]{2,4}[- ][\\dXx*•·#~…]{2,4}[- ][Xx*•·#~…]*(\\d{4})(?!\\d)",
        )

    /**
     * Keyword-led tails. Each alternative names the group it fills:
     * - 1: mask then digits - `XX6731`, `XXXXX246731`, `••••8213`, `* 2763`;
     * - 2/3: inline mask - `4375X9012` (group 2 = BIN, group 3 = tail);
     * - 4: plain tail - `A/c 6731`, `card ending with 5784`.
     */
    private fun keywordRegex(plain: String) =
        Regex(
            "(?i)\\b(?:a/c|a\\\\c|acct|account|card|ac)" +
                "\\s*(?:no\\.?|number|num)?\\s*(?:ending\\s*)?(?:in\\s+|with\\s+)?" +
                "(?:last\\s+(?:4|four)\\s+digits\\s*)?" +
                // Separators between keyword and number: `A/c:`, `A/c -`,
                // `A/c No.` and `A/c.x6731`. A bare dot separates only when
                // a mask char follows, so a sentence period before a figure
                // ("a/c .9021") stays punctuation, never a tail.
                "(?:[\\s:,;\\-/]|\\.(?=$MASK))*" +
                "(?:" +
                // Mask then digits: `X6731`, `XX 6731`, `XXXX-XXXX-6731`,
                // `•••• 6731`, and the 2-3 dot ellipsis ("...6731").
                "(?:$MASK{1,}(?:[\\s\\-/.]*$MASK{1,})*|\\.{2,3})[\\s\\-/]*(\\d{3,})" +
                "|(\\d{2,6})$MASK+(\\d{3,4})" +
                "|$plain" +
                ")(?!\\d)",
        )

    /** Transaction shape: an unmasked run longer than 4 digits is not a tail. */
    private val KEYWORD = keywordRegex("(\\d{3,4})")

    /** Biller shape: a full account number yields its last four digits. */
    private val KEYWORD_LONG = keywordRegex("(\\d{3,})")

    /** `debited from HDFC Bank XX8709` - a masked tail with no keyword. */
    private val BANK_MASKED =
        Regex("(?i)\\bbank\\s+$MASK{2,}[\\s\\-]*(\\d{3,4})(?!\\d)")

    /**
     * The tail a message names, or null when it names none. `allowLongUnmasked`
     * is for billers (reminders) whose account number is often printed in
     * full; transactions keep the stricter shape so a phone/subscription id
     * cannot become an account.
     */
    fun extract(
        body: String,
        allowLongUnmasked: Boolean = false,
    ): String? {
        GROUPED.find(body)?.groupValues?.get(1)?.let { return normalize(it) }
        KEYWORD.find(body)?.groupValues?.let { groups -> tailOf(groups)?.let { return it } }
        if (allowLongUnmasked) {
            KEYWORD_LONG.find(body)?.groupValues?.let { groups -> tailOf(groups)?.let { return it } }
        }
        BANK_MASKED.find(body)?.groupValues?.get(1)?.let { return normalize(it) }
        return null
    }

    /**
     * Group 1 is a mask-first tail, group 3 the tail of an inline-mask card
     * (`4375X9012`), group 4 a plain tail. Group 2 is the BIN and is never
     * used.
     */
    private fun tailOf(groups: List<String>): String? =
        normalize(groups[1].ifEmpty { groups[3].ifEmpty { groups[4] } })

    /**
     * Keep only the visible digits and the LAST four of them: a longer mask
     * (`XXXXX246731`) and a shorter one (`XX6731`) describe one account.
     */
    private fun normalize(raw: String): String? {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < MIN_TAIL) return null
        return digits.takeLast(TAIL_LENGTH)
    }
}
