package com.meamank.pixelsms.ui.finance

/** Navigation target for the SMS a finance card was derived from. */
data class MessageRef(
    val threadId: Long,
    val messageId: Long,
)

/**
 * Resolves a stored raw message into its conversation target.
 *
 * Returns null when the source message no longer exists (deleted), so the
 * caller can disable the click-through instead of crashing.
 */
object SourceMessageResolver {
    fun resolve(message: FinanceSourceMessage?): MessageRef? =
        message?.let { MessageRef(threadId = it.threadId, messageId = it.id) }
}
