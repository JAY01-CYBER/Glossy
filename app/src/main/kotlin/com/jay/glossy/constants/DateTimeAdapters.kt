package com.jay.glossy.constants

import com.jay.glossy.ui.screens.OptionStats
import java.time.LocalDate
import java.time.LocalDateTime

private fun LocalDateTime.toCalendarDateTime(): CalendarDateTime =
    CalendarDateTime(
        year = year,
        month = monthValue,
        day = dayOfMonth,
        hour = hour,
        minute = minute,
        second = second,
        nano = nano,
    )

private fun CalendarDateTime.toLocalDateTime(): LocalDateTime =
    LocalDateTime.of(year, month, day, hour, minute, second, nano)

fun StatPeriod.toLocalDateTime(now: LocalDateTime = LocalDateTime.now()): LocalDateTime =
    cutoff(now.toCalendarDateTime()).toLocalDateTime()

fun MyTopFilter.toLocalDateTime(now: LocalDateTime = LocalDateTime.now()): LocalDateTime =
    cutoff(now.toCalendarDateTime()).toLocalDateTime()

fun statToPeriod(
    selection: OptionStats,
    test: Int,
    now: LocalDateTime = LocalDateTime.now(),
): LocalDateTime =
    statPeriodCutoff(selection, test, now.toCalendarDateTime()).toLocalDateTime()

fun LocalDate.toCalendarDate(): CalendarDate = CalendarDate(year, monthValue, dayOfMonth)

fun CalendarDate.toLocalDate(): LocalDate = LocalDate.of(year, month, day)
