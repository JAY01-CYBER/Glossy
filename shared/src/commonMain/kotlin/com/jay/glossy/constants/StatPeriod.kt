/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.constants

import com.jay.glossy.ui.screens.OptionStats

enum class StatPeriod {
    WEEK_1,
    MONTH_1,
    MONTH_3,
    MONTH_6,
    YEAR_1,
    ALL,
    ;

    fun cutoff(now: CalendarDateTime): CalendarDateTime =
        when (this) {
            WEEK_1 -> now.minusWeeks(1)
            MONTH_1 -> now.minusMonths(1)
            MONTH_3 -> now.minusMonths(3)
            MONTH_6 -> now.minusMonths(6)
            YEAR_1 -> now.minusMonths(12)
            ALL -> CalendarDateTime(1970, 1, 1, 0, 0)
        }
}

fun statPeriodCutoff(
    selection: OptionStats,
    test: Int,
    now: CalendarDateTime,
): CalendarDateTime =
    when (selection) {
        OptionStats.WEEKS -> now.minusWeeks(test.toLong()).minusDays(1)
        OptionStats.MONTHS -> now.withDayOfMonth(1).minusMonths(test.toLong())
        OptionStats.YEARS -> now.withDayOfMonth(1).withMonth(1).minusYears(test.toLong())
        OptionStats.CONTINUOUS -> {
            val index = if (test >= StatPeriod.entries.size) 0 else test
            StatPeriod.entries[index].cutoff(now)
        }
    }
