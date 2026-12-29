package com.jay.glossy.constants

import java.time.LocalDateTime

fun MyTopFilter.toLocalDateTime(): LocalDateTime =
    when (this) {
        MyTopFilter.DAY -> LocalDateTime.now().minusDays(1)
        MyTopFilter.WEEK -> LocalDateTime.now().minusWeeks(1)
        MyTopFilter.MONTH -> LocalDateTime.now().minusMonths(1)
        MyTopFilter.YEAR -> LocalDateTime.now().minusMonths(12)
        MyTopFilter.ALL_TIME -> LocalDateTime.of(1970, 1, 1, 0, 0)
    }
