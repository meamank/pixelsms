package com.meamank.pixelsms.ui.messages

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.meamank.pixelsms.MainActivity
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.messages.TelephonyMessageRepository
import com.meamank.pixelsms.data.sms.SmsAccessChecker
import java.util.Calendar
import java.util.concurrent.TimeUnit

object MessageReminders {
    fun pickTime(context: Context, message: ConversationMessage, onScheduled: (Long) -> Unit) {
        val date = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                date.set(year, month, day, hour, minute, 0); date.set(Calendar.MILLISECOND, 0)
                if (date.timeInMillis <= System.currentTimeMillis()) {
                    android.widget.Toast.makeText(context, "Choose a future date and time", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    schedule(context, message, date.timeInMillis)
                    onScheduled(date.timeInMillis)
                }
            }, date.get(Calendar.HOUR_OF_DAY), date.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(context)).show()
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis()
        }.show()
    }
    fun schedule(context: Context, message: ConversationMessage, at: Long) {
        require(at > System.currentTimeMillis())
        val uri = "content://${message.transport.name.lowercase(java.util.Locale.ROOT)}/${message.id}"
        val request = OneTimeWorkRequestBuilder<MessageReminderWorker>()
            .setInputData(workDataOf("uri" to uri, "date" to message.timestampMillis))
            .setInitialDelay(at - System.currentTimeMillis(), TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("remind-${MessageActionStore.reference(message)}", ExistingWorkPolicy.REPLACE, request)
    }
}

class MessageReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val uri = inputData.getString("uri")?.let(Uri::parse) ?: return Result.failure()
        if (!TelephonyMessageRepository.isMessageUri(uri)) return Result.failure()
        val context = applicationContext
        // Confirm the referenced row still exists when read access is available; never cache its body.
        if (SmsAccessChecker(context).checkAccess().canReadMessages) {
            try {
                val exists = context.contentResolver.query(uri, arrayOf("date"), null, null, null)?.use {
                    it.moveToFirst() && it.getLong(0) * (if (uri.authority == "mms") 1000L else 1L) == inputData.getLong("date", -1)
                } == true
                if (!exists) return Result.success()
            } catch (_: SecurityException) { /* Generic reminder can still lead to access repair. */ }
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return Result.success()
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return Result.success()
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("message_reminders", "Message reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).setData(uri)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, "message_reminders")
            .setSmallIcon(R.drawable.ic_sms_notification).setContentTitle("Message reminder")
            .setContentText("Open PixelSMS to view your saved message reminder.").setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).build()
        try { manager.notify("reminder-$uri", 2, notification) } catch (_: SecurityException) { }
        return Result.success()
    }
}
