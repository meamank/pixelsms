package com.meamank.pixelsms.data.messages

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Schedules one unique WorkManager job per pending message. */
object ScheduledSendScheduler {
    internal const val KEY_ID = "scheduled_message_id"
    private const val NAME_PREFIX = "scheduled-send-"

    fun schedule(context: Context, message: ScheduledMessage) {
        val request = request(message)
        WorkManager.getInstance(context).enqueueUniqueWork(
            name(message.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(name(id))
    }

    /**
     * Re-enqueues pending records after a process restart or a backup restore.
     * KEEP preserves a job WorkManager already persisted; a due record gets a
     * zero delay and runs as soon as the app is allowed to work again.
     */
    fun ensure(context: Context) {
        val store = ScheduledMessageStore.get(context)
        val manager = WorkManager.getInstance(context)
        for (message in store.pending()) {
            manager.enqueueUniqueWork(name(message.id), ExistingWorkPolicy.KEEP, request(message))
        }
    }

    private fun request(message: ScheduledMessage): OneTimeWorkRequest {
        val delay = (message.scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(0)
        return OneTimeWorkRequestBuilder<ScheduledSendWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_ID to message.id))
            .build()
    }

    private fun name(id: String) = "$NAME_PREFIX$id"
}

class ScheduledSendWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(ScheduledSendScheduler.KEY_ID) ?: return Result.failure()
        val store = ScheduledMessageStore.get(applicationContext)
        val message = store.find(id) ?: return Result.success()
        if (message.state != ScheduledMessageState.PENDING) return Result.success()
        return try {
            MessageSender(applicationContext).send(
                recipients = message.recipients,
                body = message.body,
                attachments = emptyList(),
                subscriptionId = message.subscriptionId,
            )
            store.markSent(id)
            Result.success()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            store.markFailed(id, failureReason(exception))
            // Never retry automatically: a submission may have happened before the error.
            Result.failure()
        }
    }

    private fun failureReason(exception: Exception): String = when (exception) {
        is SecurityException -> "Make PixelSMS the default SMS app to send this message."
        is IllegalArgumentException -> exception.message ?: "Check the recipient and try again."
        else -> "The scheduled message could not be sent."
    }
}
