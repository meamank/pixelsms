package com.meamank.pixelsms.data.sms

/** Editable text copied from an external SMS compose request; never an instruction to send. */
data class SmsComposeRequest(
    val recipient: String,
    val body: String
)
