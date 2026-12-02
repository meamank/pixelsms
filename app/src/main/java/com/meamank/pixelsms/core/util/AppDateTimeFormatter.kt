package com.meamank.pixelsms.core.util

import android.content.Context
import android.text.format.DateFormat
import com.meamank.pixelsms.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

object AppDateTimeFormatter {
    fun formatTime(
        context: Context,
        timestampMillis: Long
    ): String{
        return DateFormat.getTimeFormat(context).apply {
            timeZone = TimeZone.getDefault()
        }.format(Date(timestampMillis))
    }

    fun formatDate(
        context: Context,
        timestampMillis: Long,
        includeYear: Boolean = true
    ): String {
        val skeleton = if (includeYear) "yMMMd" else "MMMd"

        return formatWithSkeleton(context, timestampMillis, skeleton)
    }

    fun formatDay(
        context: Context,
        timestampMillis: Long
    ): String {
        return formatWithSkeleton(context, timestampMillis, "EEEE")
    }

    fun formatInboxTimestamp(
        context: Context,
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val timeZone = TimeZone.getDefault()

        val now = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }

        val messageDate = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
        }

        val sameYear =
            now.get(Calendar.ERA) == messageDate.get(Calendar.ERA) &&
                    now.get(Calendar.YEAR) == messageDate.get(Calendar.YEAR)

        val isToday =
            sameYear &&
                    now.get(Calendar.DAY_OF_YEAR) ==
                    messageDate.get(Calendar.DAY_OF_YEAR)

        return if (isToday) {
            formatTime(context, timestampMillis)
        } else {
            formatDate(
                context = context,
                timestampMillis = timestampMillis,
                includeYear = !sameYear
            )
        }
    }

    fun formatHistoryDate(
        context: Context,
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val timeZone = TimeZone.getDefault()

        val now = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }

        val messageDate = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMillis
        }

        val isToday =
            now.get(Calendar.ERA) == messageDate.get(Calendar.ERA) &&
                    now.get(Calendar.YEAR) == messageDate.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) ==
                    messageDate.get(Calendar.DAY_OF_YEAR)

        if (isToday) {
            return context.getString(R.string.date_today)
        }

        val locale = context.resources.configuration.locales[0]

        return SimpleDateFormat("dd - MMM - yyyy", locale).apply {
            this.timeZone = timeZone
        }.format(Date(timestampMillis))
    }

    private fun formatWithSkeleton(
        context: Context,
        timestampMillis: Long,
        skeleton: String
    ): String {
        val locale = context.resources.configuration.locales[0]
        val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)

        return SimpleDateFormat(pattern, locale).apply {
            timeZone = TimeZone.getDefault()
        }.format(Date(timestampMillis))
    }
}