package com.meamank.pixelsms.ui.finance

import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.CurrencyCatalog

/**
 * The Overview hero's "Total Estimated Balance": the sum of the last reported
 * balances of the user's deposit accounts (savings and wallets), in ONE
 * currency. Credit cards are deliberately excluded - a card's headroom is not
 * money the user holds (see [CreditCardFigures]) - and accounts with no
 * reported balance contribute nothing.
 */
data class BalanceTotals(
    val amount: Double,
    val currency: String,
    /** Accounts whose balance is included in [amount]. */
    val accountCount: Int,
    /**
     * Accounts holding a balance in another currency. Never converted or
     * added - the app has no exchange rates - but reported so a foreign
     * account is never silently missing from the total.
     */
    val otherCurrencyCount: Int,
)

/** Pure aggregation for the hero balance, kept out of the ViewModel's flow plumbing. */
object BalanceSummary {
    /**
     * Total of [accounts]' reported balances, or null when no account has a
     * known balance. The currency is the one most accounts report in (the
     * most recently updated account breaks a tie), so the figure speaks the
     * user's home currency rather than whichever account happens to be first.
     */
    fun of(accounts: List<AccountEntity>): BalanceTotals? {
        val withBalance =
            accounts.filter {
                it.type != AccountType.CREDIT_CARD &&
                    it.lastKnownBalance != null
            }
        if (withBalance.isEmpty()) return null
        val newestByCurrency =
            withBalance
                .groupBy { it.currency }
                .mapValues { (_, rows) -> rows.maxOf { it.lastUpdated } }
        val currency =
            withBalance
                .groupingBy { it.currency }
                .eachCount()
                .entries
                .maxWith(
                    compareBy<Map.Entry<String, Int>> { it.value }
                        .thenBy { newestByCurrency.getValue(it.key) },
                ).key
        val included = withBalance.filter { it.currency == currency }
        return BalanceTotals(
            amount = included.sumOf { it.lastKnownBalance ?: 0.0 },
            currency = currency,
            accountCount = included.size,
            otherCurrencyCount = withBalance.size - included.size,
        )
    }

    /** Fallback currency for an empty total - the app's historic default. */
    val DEFAULT_CURRENCY: String = CurrencyCatalog.INR_CODE
}
