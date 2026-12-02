package com.meamank.pixelsms.ui.finance

import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BalanceSummaryTest {
    @Test
    fun `no accounts means no total`() {
        assertNull(BalanceSummary.of(emptyList()))
    }

    @Test
    fun `only credit cards are not a balance`() {
        val cards =
            listOf(
                account(id = 1, type = AccountType.CREDIT_CARD, balance = 5_000.0),
                account(id = 2, type = AccountType.CREDIT_CARD, balance = 9_000.0),
            )

        assertNull(BalanceSummary.of(cards))
    }

    @Test
    fun `savings and wallets in one currency are summed`() {
        val totals =
            BalanceSummary.of(
                listOf(
                    account(id = 1, type = AccountType.SAVINGS, balance = 45_230.0),
                    account(id = 2, type = AccountType.SAVINGS, balance = 68_220.0),
                    account(id = 3, type = AccountType.WALLET, balance = 1_550.0),
                ),
            )

        assertEquals(115_000.0, totals?.amount ?: -1.0, 0.001)
        assertEquals(CurrencyCatalog.INR_CODE, totals?.currency)
        assertEquals(3, totals?.accountCount)
        assertEquals(0, totals?.otherCurrencyCount)
    }

    @Test
    fun `accounts without a reported balance contribute nothing`() {
        val totals =
            BalanceSummary.of(
                listOf(
                    account(id = 1, type = AccountType.SAVINGS, balance = 1_000.0),
                    account(id = 2, type = AccountType.SAVINGS, balance = null),
                ),
            )

        assertEquals(1_000.0, totals?.amount ?: -1.0, 0.001)
        assertEquals(1, totals?.accountCount)
    }

    @Test
    fun `another currency is reported but never added in`() {
        val totals =
            BalanceSummary.of(
                listOf(
                    account(id = 1, type = AccountType.SAVINGS, balance = 10_000.0),
                    account(id = 2, type = AccountType.SAVINGS, balance = 1_000.0),
                    account(id = 3, type = AccountType.SAVINGS, balance = 500.0, currency = "USD"),
                ),
            )

        assertEquals(11_000.0, totals?.amount ?: -1.0, 0.001)
        assertEquals(CurrencyCatalog.INR_CODE, totals?.currency)
        assertEquals(2, totals?.accountCount)
        assertEquals(1, totals?.otherCurrencyCount)
    }

    @Test
    fun `currency tie goes to the most recently updated account`() {
        val totals =
            BalanceSummary.of(
                listOf(
                    account(id = 1, type = AccountType.SAVINGS, balance = 10_000.0, updated = 10L),
                    account(id = 2, type = AccountType.SAVINGS, balance = 500.0, currency = "USD", updated = 99L),
                ),
            )

        assertEquals("USD", totals?.currency)
        assertEquals(500.0, totals?.amount ?: -1.0, 0.001)
        assertEquals(1, totals?.otherCurrencyCount)
    }

    @Test
    fun `dominant currency wins over a newer single account`() {
        val totals =
            BalanceSummary.of(
                listOf(
                    account(id = 1, type = AccountType.SAVINGS, balance = 10_000.0, updated = 10L),
                    account(id = 2, type = AccountType.SAVINGS, balance = 2_000.0, updated = 11L),
                    account(id = 3, type = AccountType.SAVINGS, balance = 500.0, currency = "USD", updated = 99L),
                ),
            )

        assertEquals(CurrencyCatalog.INR_CODE, totals?.currency)
        assertEquals(12_000.0, totals?.amount ?: -1.0, 0.001)
        assertEquals(1, totals?.otherCurrencyCount)
    }

    private fun account(
        id: Long,
        type: AccountType,
        balance: Double?,
        currency: String = CurrencyCatalog.INR_CODE,
        updated: Long = 1L,
    ) = AccountEntity(
        id = id,
        accountNumber = "1234",
        bankName = "HDFC Bank",
        type = type,
        currency = currency,
        lastKnownBalance = balance,
        lastUpdated = updated,
    )
}
