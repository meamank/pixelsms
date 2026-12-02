package com.meamank.pixelsms.data.mms

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.work.*
import com.meamank.pixelsms.R
import com.meamank.pixelsms.data.sms.IncomingSmsNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Durable jobs are established before accepting a carrier envelope. */
internal object MmsWork {
    fun scheduleRecovery(context: Context): Operation =
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "mms-recovery", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<MmsRecoveryWorker>(15, TimeUnit.MINUTES).build()
        )

    fun enqueue(context: Context, interruptBackoff: Boolean = true) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mms-drain", if (interruptBackoff) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<MmsReceiveWorker>()
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS).build()
        )
    }

    fun resume(context: Context) {
        scheduleRecovery(context)
        if (MmsAccess.canReceive(context)) enqueue(context)
    }

    /** Called only after an explicit user retry; never reuses a stale transfer callback. */
    fun retryFailed(context: Context, id: String) {
        check(MmsAccess.canReceive(context))
        val states = MmsReceiveStateStore(context)
        val old = states.read(id)
        require(old.phase == MmsPhase.FAILED)
        states.write(id, MmsReceiveState(messageUri = old.messageUri))
        enqueue(context)
    }
}

class MmsRecoveryWorker(context: Context, parameters: WorkerParameters) : Worker(context, parameters) {
    override fun doWork(): Result {
        if (MmsAccess.canReceive(applicationContext)) MmsWork.enqueue(applicationContext, interruptBackoff = false)
        return Result.success()
    }
}

class MmsReceiveWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        processingLock.withLock {
            if (!MmsAccess.canReceive(applicationContext)) return@withLock Result.success()
            val pushes = MmsPushStore(applicationContext)
            val states = MmsReceiveStateStore(applicationContext)
            val processor = MmsReceiveProcessor(
                pushes, states, IncomingMmsStore(applicationContext), AndroidMmsTransport(applicationContext),
                { MmsAccess.canReceive(applicationContext) }, ::notify,
                isBlocked = com.meamank.pixelsms.data.messages.BlockedSenderStore
                    .get(applicationContext)::isBlocked,
            )
            var pending = false
            for (id in pushes.pendingIds()) {
                ensureActive()
                try {
                    // Advance local steps immediately; yield as soon as a carrier callback is needed.
                    var more = true
                    var steps = 0
                    while (more && steps++ < 8) {
                        ensureActive()
                        val before = states.read(id)
                        more = processor.process(id)
                        if (!more || states.read(id) == before) break
                    }
                    pending = more || pending
                } catch (exception: kotlinx.coroutines.CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    // A broken envelope must not prevent other queued messages being processed.
                    Log.e("MmsReceiveWorker", "MMS processing failed (${exception.javaClass.simpleName})")
                    pending = true
                }
            }
            if (pending) Result.retry() else Result.success()
        }
    }

    private fun notify(id: String, uri: Uri?, notice: MmsNotice?, received: Boolean) {
        try {
            val state = MmsReceiveStateStore(applicationContext).read(id)
            val failed = state.phase == MmsPhase.FAILED
            val retryAllowed = failed && state.error == "download-failed"
            IncomingSmsNotifier(applicationContext).showIncomingMessage(
                uri ?: Uri.parse("content://${applicationContext.packageName}/mms-pending/$id"),
                notice?.sender ?: applicationContext.getString(R.string.mms_unknown_sender),
                applicationContext.getString(when {
                    received -> R.string.mms_received
                    failed -> when (state.error) {
                        "expired" -> R.string.mms_expired
                        "too-large" -> R.string.mms_too_large
                        "missing-sim" -> R.string.mms_missing_sim
                        "invalid-pdu", "unsupported-pdu", "invalid-notification" -> R.string.mms_unsupported
                        else -> R.string.mms_failed
                    }
                    else -> R.string.mms_pending
                }),
                notice?.receivedAt ?: System.currentTimeMillis(),
                if (retryAllowed) MmsRetryReceiver.pendingIntent(applicationContext, id) else null
            )
        } catch (exception: Exception) {
            Log.w("MmsReceiveWorker", "MMS notification failed (${exception.javaClass.simpleName})")
        }
    }

    private companion object { val processingLock = Mutex() }
}
