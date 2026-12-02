package com.meamank.pixelsms.data.sms

import android.app.Activity

/** Transport receipts only. SMS content remains exclusively in the system provider. */
internal data class SmsSendAttempt(
    val token: String,
    val messageId: Long,
    val partCount: Int,
    val partResults: Map<Int, Int> = emptyMap(),
    val deliveryRequested: Boolean = false,
    val deliveryResults: Map<Int, Int> = emptyMap(),
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val isComplete: Boolean get() = partResults.size == partCount
    val failureCode: Int?
        get() = partResults.toSortedMap().values.firstOrNull { it != Activity.RESULT_OK }

    val deliveryComplete: Boolean get() = deliveryResults.size == partCount && deliveryResults.values.all { it == 0 }
    val deliveryFinal: Boolean get() = deliveryResults.size == partCount && deliveryResults.values.all { it < 32 }
    val deliveryFailed: Boolean get() = deliveryResults.values.any { it >= 64 }
    fun recordDelivery(partIndex: Int, status: Int): SmsSendAttempt {
        require(partIndex in 0 until partCount && status >= 0)
        val previous = deliveryResults[partIndex]
        if (previous != null && (previous < 32 || previous >= 64)) return this
        return copy(deliveryResults = deliveryResults + (partIndex to status))
    }

    fun recordResult(partIndex: Int, resultCode: Int): SmsSendAttempt {
        require(partIndex in 0 until partCount) { "Invalid SMS part index" }
        if (partIndex in partResults) return this
        return copy(partResults = partResults + (partIndex to resultCode))
    }
}
