package com.example.data

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object WibTimeUtils {
    val WIB_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val ID_LOCALE = Locale.forLanguageTag("id-ID")

    fun nowMillis(): Long = System.currentTimeMillis()

    fun formatDateKey(millis: Long = nowMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }.format(Date(millis))

    fun formatMonthKey(millis: Long = nowMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = WIB_ZONE }.format(Date(millis))

    fun formatTimeHm(millis: Long = nowMillis()): String =
        SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = WIB_ZONE }.format(Date(millis))

    fun formatTimeHms(millis: Long = nowMillis()): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = WIB_ZONE }.format(Date(millis))

    fun formatDateDisplay(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }
        val date = try { parser.parse(dateKey) } catch (_: Exception) { null } ?: return dateKey
        return SimpleDateFormat("EEEE, d MMM yyyy", ID_LOCALE).apply { timeZone = WIB_ZONE }.format(date)
    }

    fun formatDateShort(dateKey: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }
        val date = try { parser.parse(dateKey) } catch (_: Exception) { null } ?: return dateKey
        return SimpleDateFormat("d MMM yyyy", ID_LOCALE).apply { timeZone = WIB_ZONE }.format(date)
    }

    fun formatTimestampWib(ts: Timestamp?): String {
        if (ts == null) return "-"
        return SimpleDateFormat("d MMM yyyy HH:mm", ID_LOCALE).apply { timeZone = WIB_ZONE }.format(ts.toDate()) + " WIB"
    }

    fun dayOfWeekIso(dateKey: String): Int {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }
        val cal = Calendar.getInstance(WIB_ZONE)
        cal.time = try { parser.parse(dateKey) } catch (_: Exception) { Date() } ?: Date()
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun dayLabel(dayIso: Int): String = when (dayIso) {
        1 -> "Sen"
        2 -> "Sel"
        3 -> "Rab"
        4 -> "Kam"
        5 -> "Jum"
        6 -> "Sab"
        7 -> "Min"
        else -> ""
    }

    fun minutesSinceMidnight(millis: Long): Int {
        val cal = Calendar.getInstance(WIB_ZONE).apply { timeInMillis = millis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun parseHmToMinutes(hm: String): Int {
        val parts = hm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun calculateLateMinutes(checkInMillis: Long, startTimeHm: String, toleranceMinutes: Int): Int {
        val actual = minutesSinceMidnight(checkInMillis)
        val deadline = parseHmToMinutes(startTimeHm) + toleranceMinutes
        return if (actual > deadline) actual - parseHmToMinutes(startTimeHm) else 0
    }

    fun formatDuration(minutes: Long): String {
        if (minutes <= 0L) return "0j 0m"
        val h = minutes / 60
        val m = minutes % 60
        return "${h}j ${m}m"
    }

    fun shiftDays(dateKey: String, deltaDays: Int): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }
        val cal = Calendar.getInstance(WIB_ZONE)
        cal.time = try { parser.parse(dateKey) } catch (_: Exception) { Date() } ?: Date()
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return parser.format(cal.time)
    }

    fun dateRange(startDateKey: String, endDateKey: String, maxDays: Int = 31): List<String> {
        val result = mutableListOf<String>()
        var current = startDateKey
        var count = 0
        while (current <= endDateKey && count < maxDays) {
            result.add(current)
            current = shiftDays(current, 1)
            count++
        }
        return result
    }

    fun weekRangeOf(dateKey: String): Pair<String, String> {
        val dow = dayOfWeekIso(dateKey)
        val monday = shiftDays(dateKey, -(dow - 1))
        val sunday = shiftDays(monday, 6)
        return monday to sunday
    }

    fun monthRangeOf(dateKey: String): Pair<String, String> {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_ZONE }
        val cal = Calendar.getInstance(WIB_ZONE)
        cal.time = try { parser.parse(dateKey) } catch (_: Exception) { Date() } ?: Date()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val start = parser.format(cal.time)
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        val end = parser.format(cal.time)
        return start to end
    }

    fun isValidHm(value: String): Boolean = Regex("^[0-2][0-9]:[0-5][0-9]$").matches(value) &&
        (value.substring(0, 2).toIntOrNull() ?: 99) in 0..23

    fun isValidDateKey(value: String): Boolean = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(value)
}
