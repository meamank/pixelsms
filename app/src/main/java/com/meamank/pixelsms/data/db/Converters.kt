package com.meamank.pixelsms.data.db

import androidx.room.TypeConverter
import com.meamank.pixelsms.domain.model.AccountType
import com.meamank.pixelsms.domain.model.MerchantCategory
import com.meamank.pixelsms.domain.model.ReminderType
import com.meamank.pixelsms.domain.model.TransactionType

/** Converts domain enums to/from their names for SQLite storage. */
class Converters {
    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromAccountType(value: AccountType): String = value.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter
    fun fromMerchantCategory(value: MerchantCategory): String = value.name

    @TypeConverter
    fun toMerchantCategory(value: String): MerchantCategory = MerchantCategory.valueOf(value)

    @TypeConverter
    fun fromReminderType(value: ReminderType): String = value.name

    @TypeConverter
    fun toReminderType(value: String): ReminderType = ReminderType.valueOf(value)
}
