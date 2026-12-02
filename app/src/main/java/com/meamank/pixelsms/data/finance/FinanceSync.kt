package com.meamank.pixelsms.data.finance

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Derives the finance tables from the SMS already on the device.
 *
 * ClearSMS re-derives rows as it ingests its own messages. PixelSMS runs the
 * same parser + ingestion at sync time: on app start, after a received SMS,
 * and whenever the messaging setup changes. The Room rows themselves are the
 * dedup ledger, so re-scanning the same message can never double-count.
 */
object FinanceSync {
    private const val WORK_NAME = "finance-sync"
    private const val PREFS = "finance-sync"
    private const val KEY_LAST_SYNC_DATE = "last_sync_date"
    private const val KEY_PARSER_VERSION = "parser_version"
    private const val RESCAN_WINDOW_MS = 24L * 60L * 60L * 1000L

    /**
     * Bumped whenever the parser's verdict changes. A stamped device clears
     * the derived finance tables and rescans its WHOLE inbox once: a newer
     * parser can RECOVER rows it used to miss ("Rs.X Dr.", a FASTag toll)
     * and also REJECT rows an older one invented (a statement's "credit
     * bureau" phrase, a job advert's "Salary Rs..."), so an in-place rescan
     * is not enough - the rejections only disappear when the tables are
     * rebuilt. The SMS provider is the source of truth; nothing in these
     * tables is user-authored. Bump this when [TransactionParser] coverage
     * changes, not for ordinary sync-window tweaks.
     *
     * 12: ACH credits attribute the account's OWN institution ("NKGSB a/c
     * X788 is CREDITED") instead of the remitter in the narration ("ACH
     * Credit : STATE BANK OF INDIA"), which is not the user's bank.
     */
    private const val PARSER_VERSION = 12

    fun enqueue(context: Context) {
        if (!com.meamank.pixelsms.data.prefs.MessagingSettings.get(context)
                .buildFinanceFromMessages.value
        ) return
        WorkManager
            .getInstance(context.applicationContext)
            .enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<FinanceSyncWorker>().build(),
            )
    }

    /** Re-enabling the rule must include messages received while it was off. */
    fun rescanAll(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_SYNC_DATE)
            .apply()
        enqueue(context)
    }

    suspend fun runNow(context: Context) {
        if (!com.meamank.pixelsms.data.prefs.MessagingSettings.get(context)
                .buildFinanceFromMessages.value
        ) return
        withContext(Dispatchers.IO) {
            val container = FinanceContainer.get(context)
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            var stored = prefs.getLong(KEY_LAST_SYNC_DATE, 0L)
            val stampedVersion = prefs.getInt(KEY_PARSER_VERSION, 0)
            val parserChanged = stampedVersion != PARSER_VERSION
            if (parserChanged) {
                // Derive-from-scratch: a newer parser may both RECOVER rows and
                // REJECT rows the old one invented (a statement's "credit
                // bureau" phrase, a job advert's "Salary Rs..."). Clearing the
                // derived tables is the only way to drop the latter; the SMS
                // provider is the source of truth, so the rescan below rebuilds
                // everything. Finance-only data, no user-authored content.
                container.database.clearAllTables()
                stored = 0L
            }
            // A parser upgrade forces one full-inbox pass; afterwards the
            // incremental window keeps sync cheap.
            val since =
                if (parserChanged) {
                    null
                } else {
                    if (stored > 0L) (stored - RESCAN_WINDOW_MS).coerceAtLeast(0L) else null
                }
            val messages = container.reader.recent(since)
            var newest = stored
            for (message in messages) {
                try {
                    container.ingestor.ingest(message)
                } catch (_: Exception) {
                    // One malformed row must never abort the whole sync.
                }
                if (message.date > newest) newest = message.date
            }
            prefs
                .edit()
                .apply {
                    if (newest > stored) putLong(KEY_LAST_SYNC_DATE, newest)
                    if (parserChanged) putInt(KEY_PARSER_VERSION, PARSER_VERSION)
                }.apply()
        }
    }
}

class FinanceSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        FinanceSync.runNow(applicationContext)
        return Result.success()
    }
}
