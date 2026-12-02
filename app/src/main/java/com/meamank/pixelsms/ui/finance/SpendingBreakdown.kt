package com.meamank.pixelsms.ui.finance

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.db.TransactionEntity
import com.meamank.pixelsms.domain.model.MerchantCategory
import com.meamank.pixelsms.domain.model.TransactionType

/** One spending category's total for the month - always in one [currency]. */
data class CategorySpend(
    val category: MerchantCategory,
    val amount: Double,
    val currency: String,
)

/**
 * Pure aggregation behind the Overview "Spend Breakdown".
 *
 * Deliberately mirrors [MonthSummary]'s arithmetic: the same exclusion rules
 * (self-transfers and card-bill rows move no spending), the same single
 * currency (other currencies are never converted or added), and debit rows
 * only - a refund is not a spending category.
 */
object SpendingBreakdown {
    /**
     * How many segments the stacked bar draws before the tail is folded into
     * one "Other" segment: four named categories plus "Other" reads cleanly
     * on a phone, and every rupee is still represented.
     */
    const val BAR_SEGMENTS = 5

    /**
     * Debit totals per [MerchantCategory] in [monthTransactions], largest
     * first, in [currency]. Empty when the month has no countable spending.
     */
    fun byCategory(
        monthTransactions: List<TransactionEntity>,
        cards: MonthSummary.CardIdentity,
        currency: String,
    ): List<CategorySpend> {
        val debits =
            monthTransactions.filter {
                it.type == TransactionType.DEBIT &&
                    it.currency == currency &&
                    it.amount > 0.0 &&
                    !MonthSummary.isExcluded(it, cards)
            }
        if (debits.isEmpty()) return emptyList()
        return debits
            .groupBy { it.category }
            .map { (category, rows) -> CategorySpend(category, rows.sumOf { it.amount }, currency) }
            .sortedByDescending { it.amount }
    }

    /**
     * The [segments] shown by the bar: the largest categories plus a single
     * "Other" slice for the tail. When "Other" is itself one of the kept
     * categories its total absorbs the folded rows, so the bar never shows
     * "Other" twice and the shares still add up to 100%.
     */
    fun barSegments(
        categories: List<CategorySpend>,
        segments: Int = BAR_SEGMENTS,
    ): List<CategorySpend> {
        if (categories.size <= segments) return categories
        val keep = segments - 1
        val top = categories.take(keep)
        val folded = categories.drop(keep).sumOf { it.amount }
        val existingOther = top.firstOrNull { it.category == MerchantCategory.OTHER }?.amount ?: 0.0
        val currency = categories.first().currency
        return (top.filter { it.category != MerchantCategory.OTHER } +
            CategorySpend(MerchantCategory.OTHER, existingOther + folded, currency))
            .sortedByDescending { it.amount }
    }
}

/** User-facing label for a spending category (bar legend and transaction rows). */
@Composable
internal fun MerchantCategory.displayName(): String =
    when (this) {
        MerchantCategory.FOOD -> stringResource(R.string.category_food)
        MerchantCategory.SHOPPING -> stringResource(R.string.category_shopping)
        MerchantCategory.TRANSPORTATION -> stringResource(R.string.category_transportation)
        MerchantCategory.TRAVEL_HOTEL -> stringResource(R.string.category_travel_hotel)
        MerchantCategory.ENTERTAINMENT -> stringResource(R.string.category_entertainment)
        MerchantCategory.EDUCATION -> stringResource(R.string.category_education)
        MerchantCategory.HOSPITAL -> stringResource(R.string.category_hospital)
        MerchantCategory.UTILITY_BILL -> stringResource(R.string.category_utility_bill)
        MerchantCategory.INVESTMENT -> stringResource(R.string.category_investment)
        MerchantCategory.TRANSFER -> stringResource(R.string.category_transfer)
        MerchantCategory.RECHARGE -> stringResource(R.string.category_recharge)
        MerchantCategory.OTHER -> stringResource(R.string.category_other)
    }
