package com.meamank.pixelsms.data.messages

import android.net.Uri

/**
 * One attachment chosen for an outgoing message. The URI is only read while
 * composing the message; the bytes are copied into the MMS provider so the
 * sent bubble does not depend on the original document grant.
 */
data class OutgoingAttachment(
    val uri: Uri,
    val mimeType: String,
    val name: String?,
)

/** Attachments per message; keeps a single MMS within carrier limits. */
const val MAX_MESSAGE_ATTACHMENTS = 10

/** Recipients per group MMS. */
const val MAX_MESSAGE_RECIPIENTS = 20
