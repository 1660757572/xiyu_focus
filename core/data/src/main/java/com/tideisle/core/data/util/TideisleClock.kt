package com.tideisle.core.data.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * 时间工具。
 *
 * 所有时间统一存 UTC 毫秒，同时存当时的时区偏移，用于按本地日聚合。
 * 跨时区旅行时历史记录不重算，只影响新会话的日期归属。
 */
object TideisleClock {

    /** 当前时区偏移（毫秒）。 */
    fun zoneOffsetMillis(): Int = TimeZone.getDefault().getOffset(System.currentTimeMillis())

    /** 当前的本地日期，形如 2026-12-28。 */
    fun today(now: Long = System.currentTimeMillis()): String = localDate(now)

    /** 把 UTC 毫秒转成它所属的本地日期。 */
    fun localDate(utcMillis: Long): String {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = utcMillis
        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** 本地零点对应的 UTC 毫秒。 */
    fun startOfLocalDay(utcMillis: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = utcMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }

    /** 往前推 [days] 天的本地零点。 */
    fun startOfLocalDayBefore(days: Int, now: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startOfLocalDay(now)
            add(Calendar.DAY_OF_YEAR, -days)
        }
        return calendar.timeInMillis
    }

    /** 自然周的周一零点。 */
    fun startOfLocalWeek(now: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startOfLocalDay(now)
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        return calendar.timeInMillis
    }

    /** 本地日期加减天数。 */
    fun shiftDate(date: String, days: Int): String {
        val parts = date.split('-')
        val calendar = Calendar.getInstance().apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        }
        calendar.add(Calendar.DAY_OF_YEAR, days)
        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    /** 当前月份。 */
    fun currentMonth(now: Long = System.currentTimeMillis()): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        return calendar.get(Calendar.MONTH) + 1
    }

    /** 当前小时，0 到 23。 */
    fun currentHour(now: Long = System.currentTimeMillis()): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        return calendar.get(Calendar.HOUR_OF_DAY)
    }
}
