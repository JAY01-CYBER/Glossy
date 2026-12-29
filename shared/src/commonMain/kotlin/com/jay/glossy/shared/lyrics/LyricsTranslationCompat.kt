/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.AttributeKey
import kotlinx.serialization.json.Json
import kotlin.math.max

internal val ExpectedHttpFailureStatusCodes: AttributeKey<Set<Int>> =
    AttributeKey("ExpectedHttpFailureStatusCodes")

internal fun createHttpClient(): HttpClient =
    HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            connectTimeoutMillis = 20_000
            socketTimeoutMillis = 60_000
        }
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                    explicitNulls = false
                },
            )
        }
    }

internal fun systemCountryCode(): String = "US"

internal enum class PlaybackEventKind {
    OTHER,
    LYRICS,
    ERROR,
}

internal object PlaybackEventLog {
    fun info(kind: PlaybackEventKind, message: String, details: Map<String, Any?> = emptyMap()) = Unit
    fun warn(kind: PlaybackEventKind, message: String, details: Map<String, Any?> = emptyMap()) = Unit
    fun error(kind: PlaybackEventKind, message: String, details: Map<String, Any?> = emptyMap()) = Unit
    fun debug(kind: PlaybackEventKind, message: String, details: Map<String, Any?> = emptyMap()) = Unit
}

internal object LyricsRomanizer {
    fun prepareLanguageDetector(): Boolean = true
}

internal object LanguageDetector {
    fun hasForeignPassage(line: String, targetLanguage: String): Boolean = line.isNotBlank()
}

internal fun levenshteinSimilarity(a: String, b: String): Double {
    if (a == b) return 1.0
    val maxLen = max(a.length, b.length)
    if (maxLen == 0) return 1.0
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        val ca = a[i - 1]
        for (j in 1..b.length) {
            val cost = if (ca == b[j - 1]) 0 else 1
            curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
        }
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return 1.0 - (prev[b.length].toDouble() / maxLen.toDouble())
}
