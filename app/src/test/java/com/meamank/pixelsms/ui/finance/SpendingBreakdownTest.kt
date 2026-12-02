package com.meamank.pixelsms.ui.finance

import com.meamank.pixelsms.data.db.AccountEntity
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import com.meamank.pixelsms.domain.model.MerchantCategory
import com.meamank.pixelsms.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test

class SpendingBreakdownTest {
    private val card =
        AccountEntity(
            id = 99,
            accountNumber = "3002",
            bankName = "AMEX",
            type = AccountType.CREDIT_CARD,
            lastUpdated = 1L,
        )
    private val cards = MonthSummary.cardIdentity(listOf(card))

    @Test
    fun `empty month has no breakdown`() {
        assertEquals(emptyList<CategorySpend>(), SpendingBreakdown.byCategory(emptyList(), cards, CurrencyCatalog.INR_CODE))
    }

    @Test
    fun `debits are summed per category and sorted largest first`() {
        val result =
            SpendingBreakdown.byCategory(
                listOf(
                    tx(id = 1, amount = 500.0, category = MerchantCategory.FOOD),
                    tx(id = 2, amount = 1_000.0, category = MerchantCategory.SHOPPING),
                    tx(id = 3, amount = 250.0, category = MerchantCategory.FOOD),
                ),
                cards,
                CurrencyCatalog.INR_CODE,
            )

        assertEquals(
            listOf(
                CategorySpend(MerchantCategory.SHOPPING, 1_000.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.FOOD, 750.0, CurrencyCatalog.INR_CODE),
            ),
            result,
        )
    }

    @Test
    fun `credits transfers other currencies and card-bill rows are not spending`() {
        val result =
            SpendingBreakdown.byCategory(
                listOf(
                    tx(id = 1, amount = 1_000.0, category = MerchantCategory.SHOPPING),
                    // Refund, not a category.
                    tx(id = 2, amount = 999.0, type = TransactionType.CREDIT, category = MerchantCategory.SHOPPING),
                    // Money moved, not spent.
                    tx(id = 3, amount = 100.0, category = MerchantCategory.TRANSFER),
                    // No exchange rates: reported nowhere in a rupee total.
                    tx(id = 4, amount = 20.0, currency = "USD", category = MerchantCategory.SHOPPING),
                    // Card-bill figure that leaked in as a debit with no merchant.
                    tx(id = 5, amount = 40.0, accountId = 99, merchant = null, category = MerchantCategory.OTHER),
                    // A real card purchase IS spending.
                    tx(id = 6, amount = 300.0, accountId = 99, merchant = "Amazon", category = MerchantCategory.SHOPPING),
                ),
                cards,
                CurrencyCatalog.INR_CODE,
            )

        assertEquals(1_300.0, result.sumOf { it.amount }, 0.001)
        assertEquals(1, result.size)
        assertEquals(MerchantCategory.SHOPPING, result.first().category)
    }

    @Test
    fun `bar keeps at most five segments and folds the tail into Other`() {
        val categories =
            listOf(
                CategorySpend(MerchantCategory.FOOD, 700.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.SHOPPING, 600.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.TRANSPORTATION, 500.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.TRAVEL_HOTEL, 400.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.ENTERTAINMENT, 300.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.EDUCATION, 200.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.HOSPITAL, 100.0, CurrencyCatalog.INR_CODE),
            )

        val segments = SpendingBreakdown.barSegments(categories)

        assertEquals(SpendingBreakdown.BAR_SEGMENTS, segments.size)
        assertEquals(
            categories.sumOf { it.amount },
            segments.sumOf { it.amount },
            0.001,
        )
        assertEquals(CategorySpend(MerchantCategory.OTHER, 600.0, CurrencyCatalog.INR_CODE), segments.single { it.category == MerchantCategory.OTHER })
    }

    @Test
    fun `existing Other absorbs the folded tail instead of appearing twice`() {
        val categories =
            listOf(
                CategorySpend(MerchantCategory.FOOD, 700.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.OTHER, 600.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.SHOPPING, 500.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.TRAVEL_HOTEL, 400.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.TRANSPORTATION, 300.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.ENTERTAINMENT, 200.0, CurrencyCatalog.INR_CODE),
            )

        val segments = SpendingBreakdown.barSegments(categories)

        assertEquals(1, segments.count { it.category == MerchantCategory.OTHER })
        assertEquals(CategorySpend(MerchantCategory.OTHER, 1_100.0, CurrencyCatalog.INR_CODE), segments.single { it.category == MerchantCategory.OTHER })
        assertEquals(
            categories.sumOf { it.amount },
            segments.sumOf { it.amount },
            0.001,
        )
    }

    @Test
    fun `fewer categories than the bar width are returned untouched`() {
        val categories =
            listOf(
                CategorySpend(MerchantCategory.FOOD, 10.0, CurrencyCatalog.INR_CODE),
                CategorySpend(MerchantCategory.SHOPPING, 5.0, CurrencyCatalog.INR_CODE),
            )

        assertEquals(categories, SpendingBreakdown.barSegments(categories))
    }

    private fun tx(
        id: Long,
        amount: Double,
        type: TransactionType = TransactionType.DEBIT,
        category: MerchantCategory,
        currency: String = CurrencyCatalog.INR_CODE,
        accountId: Long? = null,
        merchant: String? = "Merchant",
    ) = TransactionEntity(
        id = id,
        amount = amount,
        currency = currency,
        type = type,
        merchantName = merchant,
        accountNumber = "1234",
        bankName = "HDFC Bank",
        accountId = accountId,
        timestamp = id,
        category = category,
        rawSmsId = id,
    )
}
