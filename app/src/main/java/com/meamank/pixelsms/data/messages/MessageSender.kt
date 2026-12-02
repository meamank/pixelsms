package com.meamank.pixelsms.data.messages

import android.content.Context
import android.net.Uri
import com.meamank.pixelsms.data.mms.MmsSender
import com.meamank.pixelsms.data.sms.SmsSender

/**
 * Routes a composed message: a single recipient with no attachment stays an
 * SMS, while attachments or multiple recipients become one MMS. This keeps a
 * group reply in a single thread instead of fanning out separate SMS threads.
 */
class MessageSender(context: Context) {
    private val applicationContext = context.applicationContext
    private val sms = SmsSender(applicationContext)
    private val mms = MmsSender(applicationContext)

    suspend fun send(
        recipients: List<String>,
        body: String,
        attachments: List<OutgoingAttachment>,
        subscriptionId: Int,
    ): Uri =
        if (recipients.size == 1 && attachments.isEmpty()) {
            sms.sendMessage(recipients.single(), body, subscriptionId)
        } else {
            mms.sendMessage(recipients, body, attachments, subscriptionId)
        }
}
