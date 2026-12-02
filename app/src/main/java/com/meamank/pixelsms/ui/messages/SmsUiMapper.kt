package com.meamank.pixelsms.ui.messages

import android.content.Context
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.messages.*

/** Inbox-style preview for an unsent draft, e.g. "Draft: see you at 5". */
internal fun Draft.asPreview(context: Context): String {
    val snippet = previewSnippet().take(120)
    return if (snippet.isBlank()) context.getString(R.string.messages_draft_attachment)
    else context.getString(R.string.messages_draft_prefix, snippet)
}

object SmsUiMapper {
    fun conversation(
        value: StoredThread,
        context: Context,
        contacts: ContactDirectory? = null,
        categorize: Boolean = true,
    ): MessageConversation {
        val addresses = value.addresses.filter(String::isNotBlank)
        val resolvedNames = addresses.map { contacts?.contactFor(it)?.name ?: it }
        val sender = resolvedNames.joinToString(", ").ifBlank { context.getString(R.string.messages_unknown_sender) }
        // A group thread has no single portrait; only a one-to-one thread can
        // borrow the contact photo.
        val photoUri = addresses.singleOrNull()?.let { contacts?.contactFor(it)?.photoUri }
        return MessageConversation(
            id = value.id,
            sender = sender,
            address = addresses.joinToString(", "),
            preview = value.snippet?.takeIf(String::isNotBlank) ?: context.getString(
                if (value.hasAttachments) R.string.messages_attachment else R.string.messages_no_preview,
            ),
            timestampMillis = value.timestampMillis,
            category = if (categorize) MessageClassifier.category(value.addresses, value.snippet) else null,
            isUnread = value.hasUnread,
            photoUri = photoUri,
            addresses = addresses,
        )
    }

    fun message(value: StoredMessage, context: Context) = ConversationMessage(
        value.id, value.threadId,
        value.body ?: if (value.delivery == MessageDelivery.DOWNLOAD_PENDING) ""
            else if (value.attachments.isEmpty()) context.getString(R.string.messages_empty_body) else "",
        value.timestampMillis, value.isOutgoing, value.transport, value.delivery, value.attachments, value.subscriptionId, value.simName,
        value.sentTimestampMillis, value.address, value.rawStatus, value.errorCode
    )
}
