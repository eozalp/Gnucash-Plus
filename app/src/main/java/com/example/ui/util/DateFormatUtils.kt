package com.example.ui.util

import com.example.ui.i18n.AppLanguage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Calendar-day accurate relative date/time formatting with ThreadLocal formatter & Calendar reuse
 * to eliminate per-row allocations during fast LazyColumn scrolling.
 * Compares local calendar dates (noon-anchored for DST safety) rather than raw 24-hour
 * elapsed durations, so an evening transaction from yesterday never displays as "Bugün/Today".
 */
object DateFormatUtils {

    private const val MS_PER_DAY = 86_400_000.0

    private val calendarCache = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    private val sdfCache = object : ThreadLocal<HashMap<String, SimpleDateFormat>>() {
        override fun initialValue(): HashMap<String, SimpleDateFormat> = HashMap(12)
    }

    private fun cachedSdf(pattern: String, locale: Locale, timeZone: TimeZone): SimpleDateFormat {
        val key = "$pattern|${locale.toLanguageTag()}|${timeZone.id}"
        val map = sdfCache.get()!!
        return map.getOrPut(key) {
            SimpleDateFormat(pattern, locale).apply { this.timeZone = timeZone }
        }
    }

    /**
     * Exact calendar-day difference between [timestampMs] and [nowMs] in [timeZone].
     * 0 = same calendar day, 1 = yesterday, 2 = 2 days ago, -1 = tomorrow.
     */
    fun calendarDaysAgo(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = calendarCache.get()!!
        cal.timeZone = timeZone

        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val nowNoon = cal.timeInMillis

        cal.timeInMillis = timestampMs
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val txnNoon = cal.timeInMillis

        return ((nowNoon - txnNoon) / MS_PER_DAY).roundToLong()
    }

    fun formatRelativeDateTime(
        timestampMs: Long,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = calendarCache.get()!!
        cal.timeZone = timeZone

        cal.timeInMillis = nowMs
        val nowYear = cal.get(Calendar.YEAR)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val nowNoon = cal.timeInMillis

        cal.timeInMillis = timestampMs
        val txnYear = cal.get(Calendar.YEAR)
        cal.set(Calendar.HOUR_OF_DAY, 12)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val txnNoon = cal.timeInMillis

        val daysAgo = ((nowNoon - txnNoon) / MS_PER_DAY).roundToLong()
        val isTr = language == AppLanguage.TURKISH
        if (daysAgo in -1L..6L) {
            val timeStr = cachedSdf(if (isTr) "HH:mm" else "h:mm a", language.locale, timeZone)
                .format(Date(timestampMs))
            return when (daysAgo) {
                0L -> if (isTr) "Bugün, $timeStr" else "Today, $timeStr"
                1L -> if (isTr) "Dün, $timeStr" else "Yesterday, $timeStr"
                -1L -> if (isTr) "Yarın, $timeStr" else "Tomorrow, $timeStr"
                else -> if (isTr) "$daysAgo gün önce, $timeStr" else "$daysAgo days ago, $timeStr"
            }
        }

        val datePattern = if (txnYear == nowYear) {
            if (isTr) "dd MMM, HH:mm" else "MMM d, h:mm a"
        } else {
            if (isTr) "dd MMM yyyy, HH:mm" else "MMM d, yyyy, h:mm a"
        }
        return cachedSdf(datePattern, language.locale, timeZone).format(Date(timestampMs))
    }

    fun formatRelativeShortDate(
        timestampMs: Long,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val daysAgo = calendarDaysAgo(timestampMs, nowMs, timeZone)
        val isTr = language == AppLanguage.TURKISH
        return when {
            daysAgo == 0L -> if (isTr) "Bugün" else "Today"
            daysAgo == 1L -> if (isTr) "Dün" else "Yesterday"
            daysAgo == -1L -> if (isTr) "Yarın" else "Tomorrow"
            daysAgo in 2L..6L -> if (isTr) "$daysAgo gün önce" else "$daysAgo days ago"
            else -> cachedSdf(if (isTr) "d MMM" else "MMM d", language.locale, timeZone)
                .format(Date(timestampMs))
        }
    }

    fun formatAbsoluteDateTime(
        timestampMs: Long,
        language: AppLanguage,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val pattern = if (language == AppLanguage.TURKISH) "dd MMM yyyy, HH:mm" else "MMM d, yyyy, h:mm a"
        return cachedSdf(pattern, language.locale, timeZone).format(Date(timestampMs))
    }

    /** Fast local YYYY-MM-DD integer key (e.g. 20261209) with zero string/SimpleDateFormat allocations per item. */
    fun localDayIntKey(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val cal = calendarCache.get()!!
        cal.timeZone = timeZone
        cal.timeInMillis = timestampMs
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return y * 10_000 + m * 100 + d
    }

    fun formatDayHeaderLabel(
        timestampMs: Long,
        language: AppLanguage,
        todayKey: Int,
        yesterdayKey: Int,
        dayKey: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val isTr = language == AppLanguage.TURKISH
        return when (dayKey) {
            todayKey -> if (isTr) "Bugün" else "Today"
            yesterdayKey -> if (isTr) "Dün" else "Yesterday"
            else -> cachedSdf(
                if (isTr) "d MMM yyyy" else "MMM d, yyyy",
                language.locale,
                timeZone
            ).format(Date(timestampMs))
        }
    }
}
