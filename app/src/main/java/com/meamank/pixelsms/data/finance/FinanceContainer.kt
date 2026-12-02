package com.meamank.pixelsms.data.finance

import android.content.Context
import com.meamank.pixelsms.data.db.FinanceDatabase
import com.meamank.pixelsms.data.prefs.DeviceCurrency
import com.meamank.pixelsms.data.prefs.SettingsRepository
import com.meamank.pixelsms.data.repository.FinanceRepository
import com.meamank.pixelsms.data.repository.FinanceRepositoryImpl
import com.meamank.pixelsms.domain.parser.CurrencyContext
import com.meamank.pixelsms.domain.parser.TransactionParser
import com.meamank.pixelsms.ui.finance.BalanceVisibility
import com.meamank.pixelsms.ui.finance.MessageLookup

/**
 * Manual dependency graph for the ported ClearSMS finance stack.
 *
 * ClearSMS wires these through Hilt; PixelSMS keeps the same objects as
 * application-scoped singletons in one small container.
 */
class FinanceContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: FinanceDatabase = FinanceDatabase.get(appContext)
    /** The device's home currency - reminder amounts carry no per-row currency. */
    val deviceCurrency: String = DeviceCurrency.detect(appContext)
    val repository: FinanceRepository =
        FinanceRepositoryImpl(
            transactionDao = database.transactionDao(),
            accountDao = database.accountDao(),
            reminderDao = database.reminderDao(),
        )
    val settings: SettingsRepository = SettingsRepository(appContext)
    val messageLookup: MessageLookup = TelephonyFinanceMessageLookup(appContext)
    val balanceVisibility: BalanceVisibility = BalanceVisibility()
    private val transactionParser: TransactionParser =
        TransactionParser {
            CurrencyContext(deviceCurrency = DeviceCurrency.detect(appContext))
        }
    val ingestor: FinanceIngestor =
        FinanceIngestor(
            accountDao = database.accountDao(),
            transactionDao = database.transactionDao(),
            reminderDao = database.reminderDao(),
            transactionParser = transactionParser,
        )
    val reader: FinanceSmsReader = FinanceSmsReader(appContext)

    companion object {
        @Volatile
        private var instance: FinanceContainer? = null

        fun get(context: Context): FinanceContainer =
            instance ?: synchronized(this) {
                instance ?: FinanceContainer(context).also { instance = it }
            }
    }
}
