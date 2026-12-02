package com.meamank.pixelsms.ui.finance

/**
 * The bits of a source SMS the finance screens need: its thread (for
 * click-through navigation) and its full body (for the expanded row).
 */
data class FinanceSourceMessage(
    val id: Long,
    val threadId: Long,
    val body: String?,
)

/**
 * Narrow read-only message lookup used by the finance screens to trace a
 * card back to its source SMS. Keeps the ViewModels decoupled from the full
 * message provider and trivially fakeable in tests.
 */
fun interface MessageLookup {
    suspend fun byId(id: Long): FinanceSourceMessage?
}
