package com.meamank.pixelsms.data.mms

/** One binary part of an outgoing MMS; the text part is supplied separately. */
internal data class OutgoingMmsPart(
    val mimeType: String,
    val name: String?,
    val bytes: ByteArray,
)
