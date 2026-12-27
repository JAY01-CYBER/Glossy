package com.jay.glossy.shared.lyrics

import com.jay.glossy.shared.network.ExpectedHttpFailureStatusCodes
import com.jay.glossy.shared.network.readTextLimited
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpStatement
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay

internal val WHITESPACE_REGEX = Regex("""\s+""")

internal fun String.containsJapaneseKanji(): Boolean =
    any { ch ->
        ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF' || ch == '\u3005'
    }

internal fun containsJapaneseKanji(text: String): Boolean = text.containsJapaneseKanji()

internal fun HttpRequestBuilder.expectMissingLyrics() {
    attributes.put(
        ExpectedHttpFailureStatusCodes,
        setOf(HttpStatusCode.NotFound.value, HttpStatusCode.ServiceUnavailable.value),
    )
}

class LyricsHttpStatusException(
    val statusCode: Int,
) : IllegalStateException("Lyrics request failed with HTTP $statusCode")

internal suspend fun HttpStatement.readLyricsText(
    maxBytes: Int = 1024 * 1024,
    singleAttempt: Boolean = false,
): String? {
    var waitedMs = 0L
    for (attempt in 0..2) {
        val response = readTextLimited(maxBytes)
        if (response.status == HttpStatusCode.ServiceUnavailable && !singleAttempt && attempt < 2) {
            val retryAfter = response.headers[HttpHeaders.RetryAfter]?.trim()
            val seconds = retryAfter?.toLongOrNull()
            val requestedDelay =
                if (seconds != null) {
                    if (seconds !in 0..5) throw LyricsHttpStatusException(response.status.value)
                    seconds * 1_000L
                } else {
                    0L
                }
            val waitMs = maxOf(500L shl attempt, requestedDelay)
            if (waitMs > 5_000L - waitedMs) throw LyricsHttpStatusException(response.status.value)
            delay(waitMs)
            waitedMs += waitMs
            continue
        }
        if (response.status == HttpStatusCode.NotFound || response.status == HttpStatusCode.NoContent) return null
        if (!response.status.isSuccess()) throw LyricsHttpStatusException(response.status.value)
        return checkNotNull(response.body) { "Lyrics response exceeds size limit" }
    }
    error("Lyrics retry budget exhausted")
}
