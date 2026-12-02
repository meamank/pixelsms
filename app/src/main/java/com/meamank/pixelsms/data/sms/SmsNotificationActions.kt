package com.meamank.pixelsms.data.sms

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.meamank.pixelsms.data.messages.TelephonyMessageRepository
import com.meamank.pixelsms.ui.messages.OtpExtractor

/**
 * Immutable notification actions for an incoming message.
 *
 * Copy reads the OTP from the provider at the moment of use. Mark-read and
 * delete only touch the incoming row identified by the notification URI -
 * never an outgoing message, never another thread. The same actions work for
 * SMS and downloaded MMS; pending/notice URIs are not message rows and get no
 * actions at all.
 */
object SmsNotificationActions {
    const val COPY_OTP = "com.meamank.pixelsms.action.COPY_OTP"
    const val MARK_READ = "com.meamank.pixelsms.action.MARK_READ"
    const val DELETE = "com.meamank.pixelsms.action.DELETE"

    fun copyIntent(
        context: Context,
        uri: Uri,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, OtpCopyActivity::class.java)
                .setAction(COPY_OTP)
                .setData(uri)
                // Copy needs a focused window for reliable clipboard access, but it
                // must not drag the PixelSMS task forward. The activity declares an
                // empty task affinity, so this NEW_TASK launch creates a standalone,
                // transparent, recents-excluded task that closes immediately.
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS,
                ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun markReadIntent(
        context: Context,
        uri: Uri,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SmsNotificationActionReceiver::class.java).setAction(MARK_READ).setData(uri),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun deleteIntent(
        context: Context,
        uri: Uri,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, SmsNotificationActionReceiver::class.java).setAction(DELETE).setData(uri),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Marks the incoming row read; true when the action is valid and may dismiss the notification. */
    internal fun markRead(
        resolver: ContentResolver,
        uri: Uri,
        canWrite: () -> Boolean,
    ): Boolean {
        if (!isIncoming(resolver, uri, canWrite)) return false
        resolver.update(
            uri,
            ContentValues().apply {
                put("read", 1)
                put("seen", 1)
            },
            incomingSelection(uri),
            null,
        )
        return true
    }

    /** Deletes the incoming row; true when the action is valid and may dismiss the notification. */
    internal fun delete(
        resolver: ContentResolver,
        uri: Uri,
        canWrite: () -> Boolean,
    ): Boolean {
        if (!isIncoming(resolver, uri, canWrite)) return false
        resolver.delete(uri, incomingSelection(uri), null)
        return true
    }

    /** The OTP from an incoming SMS, read fresh at the moment the user taps Copy. */
    internal fun readCode(
        resolver: ContentResolver,
        uri: Uri,
        canRead: () -> Boolean,
    ): String? {
        if (uri.authority != "sms" || !TelephonyMessageRepository.isMessageUri(uri) || !canRead()) return null
        return resolver.query(uri, arrayOf("body", "type"), null, null, null)?.use {
            if (it.moveToFirst() && it.getInt(1) == 1) OtpExtractor.extract(it.getString(0).orEmpty()) else null
        }
    }

    private fun isMessage(uri: Uri): Boolean = TelephonyMessageRepository.isMessageUri(uri)

    /** The URI must be a real message row AND the inbox row for it. */
    private fun isIncoming(
        resolver: ContentResolver,
        uri: Uri,
        canWrite: () -> Boolean,
    ): Boolean {
        if (!isMessage(uri) || !canWrite()) return false
        val column = if (uri.authority == "sms") "type" else "msg_box"
        return resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            cursor.moveToFirst() && cursor.getInt(0) == 1
        } == true
    }

    private fun incomingSelection(uri: Uri): String = if (uri.authority == "sms") "type = 1" else "msg_box = 1"
}
