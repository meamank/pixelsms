package com.meamank.pixelsms.data.sms

import android.net.Uri

internal sealed interface SmsReplyOutcome {
    data class Submitted(val messageUri: Uri) : SmsReplyOutcome
    data class OpenDraft(val request: SmsComposeRequest) : SmsReplyOutcome
}

/** Injectable transport boundary so quick replies can be tested without radio access. */
internal class SmsReplyProcessor(
    private val defaultSubscriptionId: () -> Int,
    private val sendMessage: suspend (String, String, Int) -> Uri
) {
    suspend fun process(request: SmsReplyRequest): SmsReplyOutcome {
        if (request.showUi) {
            return SmsReplyOutcome.OpenDraft(SmsComposeRequest(request.recipient, request.body))
        }
        val subscriptionId = request.subscriptionId ?: defaultSubscriptionId()
        require(subscriptionId in 0 until Int.MAX_VALUE) { "An SMS subscription must be selected" }
        return SmsReplyOutcome.Submitted(
            sendMessage(request.recipient, request.body, subscriptionId)
        )
    }
}
