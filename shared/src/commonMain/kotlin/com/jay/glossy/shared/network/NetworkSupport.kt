package com.jay.glossy.shared.network

import io.ktor.client.plugins.api.createClientPlugin
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock

object QuietHttpFailures : AbstractCoroutineContextElement(QuietHttpFailuresKey)

private object QuietHttpFailuresKey : CoroutineContext.Key<QuietHttpFailures>

val OfflineModeGuard = createClientPlugin("OfflineModeGuard") { }

private val HTTP_DATE_MONTHS =
    listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

internal fun parseRetryAfter(value: String?): Long? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    text.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1000L }
    val parts = text.split(' ').filter { it.isNotEmpty() }
    if (parts.size != 6 || parts[5] != "GMT") return null
    val day = parts[1].toIntOrNull() ?: return null
    val month = HTTP_DATE_MONTHS.indexOf(parts[2]).takeIf { it >= 0 }?.plus(1) ?: return null
    val year = parts[3].toIntOrNull() ?: return null
    val time = parts[4].split(':').map { it.toIntOrNull() ?: return null }
    if (time.size != 3) return null
    val days = daysFromCivil(year, month, day)
    val targetMs =
        (((days * 24L + time[0]) * 60L + time[1]) * 60L + time[2]) * 1000L
    val nowMs = Clock.System.now().toEpochMilliseconds()
    return (targetMs - nowMs).coerceAtLeast(0L)
}

private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val m = month + (if (month > 2) -3 else 9)
    val doy = (153 * m + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097L + doe - 719468L
}
