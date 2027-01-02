/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.playlistimport

import com.jay.glossy.shared.network.parseRetryAfter
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val IMPORT_REQUEST_ATTEMPTS = 3
private val retryBackoff = 1.seconds
private val maxRetryAfter = 30.seconds
internal val TRANSIENT_IMPORT_STATUSES = setOf(408, 429, 500, 502, 503, 504)

internal suspend fun <T> withImportRequestTimeout(block: suspend CoroutineScope.() -> T): T {
    val response =
        withTimeoutOrNull(15.seconds) { Result.success(block()) }
            ?: throw ImportException(ImportErrorKey.IncompleteSource)
    return response.getOrThrow()
}

internal suspend fun importRequest(send: suspend () -> HttpResponse): HttpResponse {
    var attempt = 1
    while (true) {
        var retryAfter: Duration? = null
        val failure =
            try {
                val response = withImportRequestTimeout { send() }
                if (response.status.value !in TRANSIENT_IMPORT_STATUSES) return response
                retryAfter = parseRetryAfter(response.headers[HttpHeaders.RetryAfter])?.milliseconds
                ImportException(ImportErrorKey.IncompleteSource, IllegalStateException("HTTP ${response.status.value}"))
            } catch (error: ImportException) {
                error
            } catch (error: HttpRequestTimeoutException) {
                ImportException(ImportErrorKey.IncompleteSource, error)
            } catch (error: IOException) {
                ImportException(ImportErrorKey.IncompleteSource, error)
            }
        val pause = maxOf(retryBackoff * attempt, retryAfter ?: Duration.ZERO)
        if (attempt >= IMPORT_REQUEST_ATTEMPTS || pause > maxRetryAfter) {
            throw failure
        }
        delay(pause)
        attempt++
    }
}
