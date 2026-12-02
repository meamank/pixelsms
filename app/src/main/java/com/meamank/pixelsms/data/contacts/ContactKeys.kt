package com.meamank.pixelsms.data.contacts

/**
 * Phone-number matching rules for the contact directory.
 *
 * SMS senders and address-book entries often disagree about formatting:
 * `+91 98765 43210`, `098765 43210` and `9876543210` are the same person, while
 * a short code like `57575` or a DLT sender id like `VM-HDFCBK` is not a
 * contact at all. Matching therefore ignores punctuation and compares the last
 * ten digits, which covers the common country-code/trunk-prefix mismatch
 * without letting short codes collide with real numbers.
 *
 * Kept free of Android types so the rules are unit-testable.
 */
object ContactKeys {
    /** Below this many digits an address is a short code, never a contact. */
    private const val MIN_LOOKUP_DIGITS = 7

    /** Digits compared once a number carries a country/trunk prefix. */
    private const val SHORT_NUMBER_DIGITS = 10

    /** Digits of a phone-like address, or null for short codes and sender ids. */
    fun digitsOf(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val digits = buildString(raw.length) {
            for (char in raw) if (char in '0'..'9') append(char)
        }
        return digits.takeIf { it.length >= MIN_LOOKUP_DIGITS }
    }

    /** True when [raw] looks like a phone number that could belong to a contact. */
    fun isLookupNumber(raw: String?): Boolean = digitsOf(raw) != null

    /**
     * Keys a stored address-book number is indexed under: the full digit
     * string and, when prefixed, its last ten digits.
     */
    fun indexKeys(raw: String?): List<String> = keys(digitsOf(raw))

    /**
     * Keys tried for an incoming sender, in priority order: an exact match
     * first, then the national number.
     */
    fun lookupKeys(raw: String?): List<String> = keys(digitsOf(raw))

    private fun keys(digits: String?): List<String> {
        if (digits == null) return emptyList()
        if (digits.length <= SHORT_NUMBER_DIGITS) return listOf(digits)
        return listOf(digits, digits.takeLast(SHORT_NUMBER_DIGITS))
    }
}
