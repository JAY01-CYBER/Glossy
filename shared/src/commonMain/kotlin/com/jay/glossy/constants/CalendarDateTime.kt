package com.jay.glossy.constants

/**
 * A wall-clock date and time without a time zone.
 *
 * Period filters are computed against the device's local clock. The app
 * converts `java.time.LocalDateTime` to and from this type at the boundary so
 * the cutoff math stays in commonMain.
 */
data class CalendarDateTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int = 0,
    val minute: Int = 0,
    val second: Int = 0,
    val nano: Int = 0,
) {
    fun withDayOfMonth(day: Int): CalendarDateTime = copy(day = day.coerceIn(1, daysInMonth(year, month)))

    fun withMonth(month: Int): CalendarDateTime {
        val clampedMonth = month.coerceIn(1, 12)
        return copy(month = clampedMonth, day = day.coerceAtMost(daysInMonth(year, clampedMonth)))
    }

    fun minusDays(days: Long): CalendarDateTime {
        val epochDay = epochDayFromCivil(year, month, day) - days
        val (y, m, d) = civilFromEpochDay(epochDay)
        return copy(year = y, month = m, day = d)
    }

    fun minusWeeks(weeks: Long): CalendarDateTime = minusDays(weeks * 7L)

    fun minusMonths(months: Long): CalendarDateTime {
        val totalMonths = year.toLong() * 12L + (month - 1) - months
        val newYear = floorDiv(totalMonths, 12L).toInt()
        val newMonth = floorMod(totalMonths, 12L).toInt() + 1
        return copy(
            year = newYear,
            month = newMonth,
            day = day.coerceAtMost(daysInMonth(newYear, newMonth)),
        )
    }

    fun minusYears(years: Long): CalendarDateTime = minusMonths(years * 12L)
}

private fun floorDiv(a: Long, b: Long): Long {
    var q = a / b
    if ((a < 0) != (b < 0) && q * b != a) q -= 1
    return q
}

private fun floorMod(a: Long, b: Long): Long = a - floorDiv(a, b) * b

internal fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

internal fun daysInMonth(year: Int, month: Int): Int =
    when (month) {
        2 -> if (isLeapYear(year)) 29 else 28
        4, 6, 9, 11 -> 30
        else -> 31
    }

private fun epochDayFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = if (month > 2) month - 3 else month + 9
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097L + doe - 719468L
}

private fun civilFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719468L
    val era = (if (z >= 0) z else z - 146096L) / 146097L
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val day = doy - (153L * mp + 2L) / 5L + 1L
    val month = if (mp < 10L) mp + 3L else mp - 9L
    val year = if (month <= 2L) y + 1L else y
    return Triple(year.toInt(), month.toInt(), day.toInt())
}

/**
 * A civil calendar date without a time zone or clock. Release dates and
 * other day-level values use this type so shared code never needs
 * `java.time.LocalDate`.
 */
data class CalendarDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<CalendarDate> {
    override fun compareTo(other: CalendarDate): Int =
        when {
            year != other.year -> year.compareTo(other.year)
            month != other.month -> month.compareTo(other.month)
            else -> day.compareTo(other.day)
        }

    fun isAfter(other: CalendarDate): Boolean = compareTo(other) > 0

    override fun toString(): String =
        "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
}

/**
 * Parses a strict `YYYY-MM-DD` date, matching the ISO shape MusicBrainz
 * and the release cache use.
 */
fun parseCalendarDate(value: String?): CalendarDate? {
    if (value == null || value.length != 10) return null
    if (value[4] != '-' || value[7] != '-') return null
    for (index in intArrayOf(0, 1, 2, 3, 5, 6, 8, 9)) {
        if (!value[index].isDigit()) return null
    }
    val year = value.substring(0, 4).toIntOrNull() ?: return null
    val month = value.substring(5, 7).toIntOrNull() ?: return null
    val day = value.substring(8, 10).toIntOrNull() ?: return null
    if (month !in 1..12) return null
    if (day !in 1..daysInMonth(year, month)) return null
    return CalendarDate(year, month, day)
}
