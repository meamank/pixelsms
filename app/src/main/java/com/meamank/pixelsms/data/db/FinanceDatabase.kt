package com.meamank.pixelsms.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room database holding the finance data derived from SMS: accounts,
 * transactions and reminders.
 *
 * ClearSMS keeps these three entities in its single messages database.
 * PixelSMS stores its messages in Android's telephony provider instead, so
 * only the finance tables live here; [com.meamank.pixelsms.data.db.TransactionEntity.rawSmsId]
 * and [com.meamank.pixelsms.data.db.ReminderEntity.rawSmsId] are the
 * telephony provider `_id`s of the source messages.
 */
@Database(
    entities = [
        AccountEntity::class,
        TransactionEntity::class,
        ReminderEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao

    abstract fun transactionDao(): TransactionDao

    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var instance: FinanceDatabase? = null

        /**
         * Reminder amounts gained their source currency in v2. Existing rows
         * stay null and fall back to the device currency at render time; the
         * derived pipeline repopulates new rows with what the SMS named.
         */
        private val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `reminders` ADD COLUMN `currency` TEXT")
                }
            }

        fun get(context: Context): FinanceDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        FinanceDatabase::class.java,
                        "finance.db",
                    )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
