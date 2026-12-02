package com.meamank.pixelsms.domain.model

/** Pills on the Finance dashboard; the last selection is persisted. */
enum class FinanceTab {
    /** Dashboard: balance hero, account/card carousels, spending and recent activity. */
    OVERVIEW,
    ACCOUNTS,
    CREDIT_CARDS,
    TRANSACTIONS,

    /** Prepaid recharge transactions only. */
    RECHARGES,
}
