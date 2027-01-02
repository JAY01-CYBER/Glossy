/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.scrobble

import com.metrolist.lastfm.LastFM
import kotlin.time.Clock

enum class ScrobbleFailureDisposition {
    RETRY,
    PERMANENT,
    AUTHENTICATION,
}

open class ScrobbleApiException(
    message: String,
    val disposition: ScrobbleFailureDisposition,
    val statusCode: Int? = null,
    val retryAfterMs: Long? = null,
    val apiErrorCode: Int? = null,
) : Exception(message) {
    val retryable: Boolean get() = disposition == ScrobbleFailureDisposition.RETRY

    constructor(message: String, retryable: Boolean) : this(
        message = message,
        disposition = if (retryable) ScrobbleFailureDisposition.RETRY else ScrobbleFailureDisposition.PERMANENT,
    )
}

internal fun scrobbleStatusDisposition(statusCode: Int): ScrobbleFailureDisposition =
    when {
        statusCode == 401 || statusCode == 403 -> ScrobbleFailureDisposition.AUTHENTICATION
        statusCode in setOf(408, 425, 429) || statusCode >= 500 -> ScrobbleFailureDisposition.RETRY
        else -> ScrobbleFailureDisposition.PERMANENT
    }

/**
 * Classifies any throwable returned by Last.fm, ListenBrainz, or Ktor into a retry disposition.
 */
fun classifyScrobbleFailure(error: Throwable): ScrobbleFailureDisposition =
    when (error) {
        is ScrobbleApiException -> error.disposition
        is LastFM.LastFmException -> {
            when {
                error.code < 0 -> scrobbleStatusDisposition(-error.code)
                error.code in setOf(4, 9, 14, 26) -> ScrobbleFailureDisposition.AUTHENTICATION
                error.code in setOf(8, 11, 16, 29) -> ScrobbleFailureDisposition.RETRY
                else -> ScrobbleFailureDisposition.PERMANENT
            }
        }
        else -> ScrobbleFailureDisposition.RETRY
    }

/**
 * Pure-Kotlin HTTP `Retry-After` parser supporting both delta-seconds and IMF-fixdate (GMT).
 */
internal fun parseRetryAfter(value: String?): Long? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    text.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1000L }

    // Example: "Wed, 21 Oct 2026 07:28:00 GMT"
    val parts = text.split(' ').filter { it.isNotBlank() }
    if (parts.size != 6 || parts[5] != "GMT") return null
    val day = parts[1].toIntOrNull() ?: return null
    val month = HTTP_MONTHS.indexOf(parts[2]).takeIf { it >= 0 }?.plus(1) ?: return null
    val year = parts[3].toIntOrNull() ?: return null
    val time = parts[4].split(':').map { it.toIntOrNull() ?: return null }
    if (time.size != 3) return null

    val epochDays = daysFromCivil(year, month, day)
    val targetMs = (epochDays * 86_400L + time[0] * 3_600L + time[1] * 60L + time[2]) * 1000L
    return (targetMs - Clock.System.now().toEpochMilliseconds()).coerceAtLeast(0L)
}

/** Howard Hinnant's civil-to-days algorithm (days since 1970-01-01). */
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val m = month.toLong()
    val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}

private val HTTP_MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
