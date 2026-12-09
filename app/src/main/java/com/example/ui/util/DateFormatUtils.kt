package com.example.ui.util

import com.example.ui.i18n.AppLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Calendar-day accurate relative date/time formatting.
 * Compares local calendar dates (noon-anchored for DST safety) rather than raw 24-hour
 * elapsed durations, so an evening transaction from yesterday never displays as "Bugün/Today".
 */
object DateFormatUtils {

    private const val MS_PER_DAY = 86_400_000.0

    /**
     * Exact calendar-day difference between [timestampMs] and [nowMs] in [timeZone].
     * 0 = same calendar day, 1 = yesterday, 2 = 2 days ago, -1 = tomorrow.
     */
    fun calendarDaysAgo(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val nowNoon = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val txnNoon = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return ((nowNoon - txnNoon) / MS_PER_DAY).roundToLong()
    }

    fun formatRelativeDateTime(
        timestampMs: Long,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val timeFmt = SimpleDateFormat(
            if (language == AppLanguage.TURKISH) "HH:mm" else "h:mm a",
            language.locale
        ).apply { this.timeZone = timeZone }
        val timeStr = timeFmt.format(Date(timestampMs))

        val daysAgo = calendarDaysAgo(timestampMs, nowMs, timeZone)
        when {
            daysAgo == 0L -> return if (language == AppLanguage.TURKISH) "Bugün, $timeStr" else "Today, $timeStr"
            daysAgo == 1L -> return if (language == AppLanguage.TURKISH) "Dün, $timeStr" else "Yesterday, $timeStr"
            daysAgo == -1L -> return if (language == AppLanguage.TURKISH) "Yarın, $timeStr" else "Tomorrow, $timeStr"
            daysAgo in 2L..6L -> return if (language == AppLanguage.TURKISH) "$daysAgo gün önce, $timeStr" else "$daysAgo days ago, $timeStr"
        }

        val nowYear = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }.get(Calendar.YEAR)
        val txnYear = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }.get(Calendar.YEAR)
        val datePattern = if (txnYear == nowYear) {
            if (language == AppLanguage.TURKISH) "dd MMM, HH:mm" else "MMM d, h:mm a"
        } else {
            if (language == AppLanguage.TURKISH) "dd MMM yyyy, HH:mm" else "MMM d, yyyy, h:mm a"
        }
        val dateFmt = SimpleDateFormat(datePattern, language.locale).apply { this.timeZone = timeZone }
        return dateFmt.format(Date(timestampMs))
    }

    fun formatRelativeShortDate(
        timestampMs: Long,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val daysAgo = calendarDaysAgo(timestampMs, nowMs, timeZone)
        return when {
            daysAgo == 0L -> if (language == AppLanguage.TURKISH) "Bugün" else "Today"
            daysAgo == 1L -> if (language == AppLanguage.TURKISH) "Dün" else "Yesterday"
            daysAgo == -1L -> if (language == AppLanguage.TURKISH) "Yarın" else "Tomorrow"
            daysAgo in 2L..6L -> if (language == AppLanguage.TURKISH) "$daysAgo gün önce" else "$daysAgo days ago"
            else -> SimpleDateFormat(
                if (language == AppLanguage.TURKISH) "d MMM" else "MMM d",
                language.locale
            ).apply { this.timeZone = timeZone }.format(Date(timestampMs))
        }
    }
}
