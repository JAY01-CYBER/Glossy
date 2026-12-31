/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

fun makeTimeString(duration: Long?): String {
    if (duration == null || duration < 0) return ""
    var sec = duration / 1000
    val day = sec / 86400
    sec %= 86400
    val hour = sec / 3600
    sec %= 3600
    val minute = sec / 60
    sec %= 60
    return when {
        day > 0 -> "$day:${hour.pad2()}:${minute.pad2()}:${sec.pad2()}"
        hour > 0 -> "$hour:${minute.pad2()}:${sec.pad2()}"
        else -> "$minute:${sec.pad2()}"
    }
}

private fun Long.pad2(): String = toString().padStart(2, '0')

fun joinByBullet(vararg str: String?) =
    str
        .filterNot {
            it.isNullOrEmpty()
        }.joinToString(separator = " • ")
