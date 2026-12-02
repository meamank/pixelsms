package com.meamank.pixelsms.ui.messages

/** Contextual OTP hints only; never treat arbitrary account digits or amounts as a code. */
object OtpExtractor {
    private const val CODE_NAME =
        "(?:OTP|verification code|one[- ]time (?:password|code)|security code|code)"

    private val after =
        Regex(
            """\b$CODE_NAME\s*(?:is|:|-)?\s*([0-9]{4,8})\b""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * "662244 is your Amazon OTP" - the brand between "your" and the code
     * name is common; allow up to three short words without letting prose
     * such as "account number is 12345678" become a code.
     */
    private val before =
        Regex(
            """\b([0-9]{4,8})\s+(?:is|as)\s+(?:(?:your|the)\s+)?""" +
                """(?:[A-Za-z][A-Za-z0-9&.'-]*\s+){0,3}$CODE_NAME\b""",
            RegexOption.IGNORE_CASE,
        )

    fun extract(body: String): String? = (after.find(body) ?: before.find(body))?.groupValues?.get(1)
}
