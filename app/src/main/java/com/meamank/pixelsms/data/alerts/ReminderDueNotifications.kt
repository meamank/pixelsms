package com.meamank.pixelsms.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meamank.pixelsms.MainActivity
import com.meamank.pixelsms.R
import com.meamank.pixelsms.core.util.AppDateTimeFormatter
import com.meamank.pixelsms.data.db.ReminderEntity
import com.meamank.pixelsms.data.finance.FinanceContainer
import com.meamank.pixelsms.domain.model.MoneyFormat
import com.meamank.pixelsms.domain.model.ReminderType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/** One notification per reminder per due date, retained for a month. */
class ReminderDueNotificationStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun wasNotified(key: String): Boolean =
        preferences.getStringSet(KEY, emptySet()).orEmpty().contains(key)

    fun markNotified(key: String) {
        val current = preferences.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        current += key
        preferences.edit().putStringSet(KEY, current).apply()
    }

    fun prune(nowMillis: Long) {
        val cutoff = nowMillis - TimeUnit.DAYS.toMillis(45)
        val kept = preferences.getStringSet(KEY, emptySet()).orEmpty().filter { key ->
            val due = key.substringAfter(':', "").toLongOrNull()
            due == null || due >= cutoff
        }.toSet()
        preferences.edit().putStringSet(KEY, kept).apply()
    }

    private companion object {
        const val PREFERENCES = "reminder-due-notifications"
        const val KEY = "notified"
    }
}

object ReminderDueScheduler {
    private const val PERIODIC_WORK = "reminder-due-check"
    private const val IMMEDIATE_WORK = "reminder-due-check-now"

    fun ensure(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderDueWorker>(6, TimeUnit.HOURS).build(),
        )
        checkNow(context)
    }

    fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderDueWorker>().build(),
        )
    }
}

class ReminderDueWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return Result.success()

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val due = FinanceContainer.get(context).database.reminderDao().getDueBetween(from, to)
        val store = ReminderDueNotificationStore(context)
        for (reminder in due) {
            val key = "${reminder.id}:${reminder.dueDate}"
            if (store.wasNotified(key)) continue
            ReminderDueNotifier.notify(context, reminder, today, zone)
            store.markNotified(key)
        }
        store.prune(System.currentTimeMillis())
        return Result.success()
    }
}

private object ReminderDueNotifier {
    private const val CHANNEL_ID = "reminder_due"

    fun notify(
        context: Context,
        reminder: ReminderEntity,
        today: LocalDate,
        zone: ZoneId,
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.reminder_notification_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        val due = reminder.dueDate ?: return
        val dueDay = Instant.ofEpochMilli(due).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, dueDay)
        val dueLabel = when (days) {
            0L -> context.getString(R.string.reminder_notification_due_today)
            1L -> context.getString(R.string.reminder_notification_due_tomorrow)
            else -> context.getString(
                R.string.reminder_notification_due_on,
                AppDateTimeFormatter.formatDate(context, due),
            )
        }
        val title = when {
            reminder.rawSmsId == 0L -> context.getString(
                R.string.reminder_notification_manual,
                reminder.bankName?.takeIf { it.isNotBlank() }
                    ?: context.getString(R.string.reminders_manual),
            )
            reminder.type == ReminderType.DELIVERY ->
                context.getString(R.string.reminder_notification_delivery)
            reminder.type == ReminderType.TRAVEL ->
                context.getString(R.string.reminder_notification_travel)
            else -> context.getString(R.string.reminder_notification_bill)
        }
        val currency = reminder.currency ?: FinanceContainer.get(context).deviceCurrency
        val amount = reminder.totalDue?.let { MoneyFormat.format(it, currency) }
        val text = listOfNotNull(
            reminder.bankName?.takeIf { reminder.rawSmsId != 0L && it.isNotBlank() },
            amount,
            dueLabel,
        ).joinToString(" · ")
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                data = Uri.parse("pixelsms://reminders")
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        runCatching {
            manager.notify("reminder-due-${reminder.id}", (reminder.id % Int.MAX_VALUE).toInt(), notification)
        }
    }
}
