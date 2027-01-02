package com.jay.glossy.constants

fun MyTopFilter.cutoff(now: CalendarDateTime): CalendarDateTime =
    when (this) {
        MyTopFilter.DAY -> now.minusDays(1)
        MyTopFilter.WEEK -> now.minusWeeks(1)
        MyTopFilter.MONTH -> now.minusMonths(1)
        MyTopFilter.YEAR -> now.minusMonths(12)
        MyTopFilter.ALL_TIME -> CalendarDateTime(1970, 1, 1, 0, 0)
    }
