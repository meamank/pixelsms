package com.meamank.pixelsms.data.sms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import com.meamank.pixelsms.ui.messages.OtpExtractor
import com.meamank.pixelsms.data.contacts.ContactDirectory
import com.meamank.pixelsms.data.messages.TelephonyMessageRepository
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.meamank.pixelsms.MainActivity
import com.meamank.pixelsms.R

class IncomingSmsNotifier(context: Context) {
    private val applicationContext = context.applicationContext
    private val notificationManager = NotificationManagerCompat.from(applicationContext)

    fun dismissMessage(messageUri: Uri) {
        notificationManager.cancel(messageUri.toString(), NOTIFICATION_ID)
    }

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.sms_notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = applicationContext.getString(R.string.sms_notification_channel_description)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    /** False means notifications are unavailable; the SMS has already been saved. */
    fun showIncomingMessage(
        messageUri: Uri,
        address: String,
        body: String,
        receivedTimestampMillis: Long,
        retryIntent: PendingIntent? = null
    ): Boolean {
        createChannel()

        if (com.meamank.pixelsms.data.messages.MutedSenderStore.get(applicationContext)
                .isMuted(address)
        ) {
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (!notificationManager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            notificationManager.getNotificationChannel(CHANNEL_ID)?.importance ==
            NotificationManager.IMPORTANCE_NONE
        ) {
            return false
        }

        return try {
            notificationManager.notify(
                messageUri.toString(),
                NOTIFICATION_ID,
                buildNotification(messageUri, address, body, receivedTimestampMillis, retryIntent)
            )
            true
        } catch (_: SecurityException) {
            // Permission may have been revoked after the check.
            false
        }
    }

    internal fun buildNotification(
        messageUri: Uri,
        address: String,
        body: String,
        receivedTimestampMillis: Long,
        retryIntent: PendingIntent? = null
    ): Notification {
        // The activity validates this exact provider URI, resolves its thread, and only navigates.
        val openAppIntent = Intent(applicationContext, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            data = messageUri
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sms_notification)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText(applicationContext.getString(R.string.sms_notification_new_message))
            .build()

        val isMessage = TelephonyMessageRepository.isMessageUri(messageUri)
        val otp = if (messageUri.authority == "sms") OtpExtractor.extract(body) else null
        // Prefer the address-book name for personal senders; sender ids and
        // short codes fall through to the raw address.
        val senderName = ContactDirectory.get(applicationContext).contactForNow(address)?.name ?: address
        val builder =
            NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_sms_notification)
                .setContentTitle(otp ?: senderName)
                .setContentText(
                    if (otp != null) {
                        applicationContext.getString(R.string.sms_notification_otp_from, senderName)
                    } else {
                        body
                    },
                )
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setWhen(receivedTimestampMillis)
                .setShowWhen(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicNotification)
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setAllowSystemGeneratedContextualActions(false)

        // Real SMS/MMS rows get message actions; pending-MMS notice URIs do not.
        if (isMessage) {
            if (otp != null) {
                // The OTP layout carries its own Copy/Delete buttons so they
                // are present in the heads-up banner as well as the shade.
                // Standard actions would not guarantee banner buttons (and
                // would duplicate the custom row in the expanded shade).
                val copy = SmsNotificationActions.copyIntent(applicationContext, messageUri)
                val delete = SmsNotificationActions.deleteIntent(applicationContext, messageUri)
                fun compact() =
                    RemoteViews(applicationContext.packageName, R.layout.notification_otp).apply {
                        setTextViewText(R.id.otp_code, otp)
                        setTextViewText(
                            R.id.otp_sender,
                            applicationContext.getString(R.string.sms_notification_otp_from, senderName),
                        )
                        setOnClickPendingIntent(R.id.otp_copy, copy)
                        setOnClickPendingIntent(R.id.otp_delete, delete)
                    }
                builder
                    .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                    .setCustomContentView(compact())
                    .setCustomBigContentView(compact())
                    .setCustomHeadsUpContentView(compact())
            } else {
                builder.addAction(
                    R.drawable.done_all,
                    applicationContext.getString(R.string.sms_notification_mark_read),
                    SmsNotificationActions.markReadIntent(applicationContext, messageUri),
                )
                builder.addAction(
                    R.drawable.delete,
                    applicationContext.getString(R.string.sms_notification_delete),
                    SmsNotificationActions.deleteIntent(applicationContext, messageUri),
                )
            }
        }
        if (retryIntent != null) {
            builder.addAction(
                0,
                applicationContext.getString(R.string.mms_retry),
                retryIntent,
            )
        }
        return builder.build()
    }

    private companion object {
        const val CHANNEL_ID = "incoming_sms"
        const val NOTIFICATION_ID = 1
    }
}
