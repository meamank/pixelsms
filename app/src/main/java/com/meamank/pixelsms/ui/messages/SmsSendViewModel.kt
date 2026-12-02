package com.meamank.pixelsms.ui.messages

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meamank.pixelsms.data.messages.MAX_MESSAGE_ATTACHMENTS
import com.meamank.pixelsms.data.messages.MAX_MESSAGE_RECIPIENTS
import com.meamank.pixelsms.data.messages.MessageSender
import com.meamank.pixelsms.data.messages.OutgoingAttachment
import com.meamank.pixelsms.data.mms.MmsAttachmentException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SendRequest(
    val recipients: List<String>,
    val body: String,
    val attachments: List<OutgoingAttachment>,
    val subscriptionId: Int,
)

data class SmsSubmission(
    val sequence: Long,
    val recipients: List<String>,
    val body: String,
    val attachmentCount: Int,
    val uri: Uri,
)

data class SmsSendState(
    val sending: Boolean = false,
    val error: String? = null,
    val submitted: SmsSubmission? = null,
)

/**
 * One explicit send at a time. A single recipient without attachments goes
 * through SMS; anything else is submitted as one MMS so a group stays a group.
 * Submission survives rotation; only an explicit user action starts a send.
 */
class SmsSendViewModel internal constructor(
    private val submit: suspend (SendRequest) -> Uri,
) : ViewModel() {
    constructor(context: Context) : this({ request ->
        MessageSender(context.applicationContext).send(
            request.recipients,
            request.body,
            request.attachments,
            request.subscriptionId,
        )
    })

    private val mutableState = MutableStateFlow(SmsSendState())
    val state = mutableState.asStateFlow()
    private var sequence = 0L

    fun send(
        recipients: List<String>,
        body: String,
        attachments: List<OutgoingAttachment> = emptyList(),
        subscriptionId: Int,
    ) {
        if (mutableState.value.sending || mutableState.value.submitted != null) return
        val addresses = recipients.map { it.trim() }.filter(String::isNotBlank).distinct()
        if (addresses.isEmpty() || addresses.any { !isSmsRecipient(it) }) {
            mutableState.value = SmsSendState(error = "Enter at least one valid phone number.")
            return
        }
        if (addresses.size > MAX_MESSAGE_RECIPIENTS) {
            mutableState.value = SmsSendState(
                error = "A message can have at most $MAX_MESSAGE_RECIPIENTS recipients.",
            )
            return
        }
        if (attachments.size > MAX_MESSAGE_ATTACHMENTS) {
            mutableState.value = SmsSendState(
                error = "Attach at most $MAX_MESSAGE_ATTACHMENTS items.",
            )
            return
        }
        if (body.isBlank() && attachments.isEmpty()) return
        if (subscriptionId < 0 || subscriptionId == Int.MAX_VALUE) {
            mutableState.value = SmsSendState(error = "Choose a SIM in your phone settings, then try again.")
            return
        }
        mutableState.value = SmsSendState(sending = true)
        viewModelScope.launch {
            try {
                val uri = submit(SendRequest(addresses, body, attachments, subscriptionId))
                mutableState.value = SmsSendState(
                    submitted = SmsSubmission(++sequence, addresses, body, attachments.size, uri),
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                mutableState.value = SmsSendState(
                    error = "Make PixelSMS default and allow SMS and MMS access before sending.",
                )
            } catch (exception: MmsAttachmentException) {
                mutableState.value = SmsSendState(
                    error = exception.message ?: "These attachments could not be sent.",
                )
            } catch (exception: IllegalArgumentException) {
                mutableState.value = SmsSendState(
                    error = exception.message ?: "Check the recipient and try again.",
                )
            } catch (_: Exception) {
                // A radio submission might have happened before an error. Never automatically resend.
                mutableState.value = SmsSendState(
                    error = "Could not confirm submission. Check the conversation before trying again.",
                )
            }
        }
    }

    fun clearResult() {
        if (!mutableState.value.sending) mutableState.value = SmsSendState()
    }
}

/**
 * Cheap recipient validation for the UI. Formatting characters are ignored,
 * and a group is anything with more than one address.
 */
fun isSmsRecipient(address: String): Boolean {
    val digits = address.filterNot { it in " ()-." }.removePrefix("+")
    return digits.isNotEmpty() && digits.all { it in '0'..'9' }
}

/** Splits a comma/semicolon separated recipient field, dropping duplicates. */
fun parseRecipients(text: String): List<String> =
    text.split(',', ';')
        .map { it.trim() }
        .filter(String::isNotBlank)
        .distinct()

fun isSmsRecipientList(text: String): Boolean {
    val recipients = parseRecipients(text)
    return recipients.isNotEmpty() &&
        recipients.size <= MAX_MESSAGE_RECIPIENTS &&
        recipients.all(::isSmsRecipient)
}
