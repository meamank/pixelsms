package com.meamank.pixelsms.domain.model

/** How the accounts and credit-card sections present their rows. */
enum class FinanceView {
    /** Elevated Material cards - the original layout. */
    CARDS,

    /** Compact, flat rows - easier to scan long lists. */
    LIST,
}
