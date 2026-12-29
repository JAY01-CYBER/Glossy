/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.scrobble

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Minimal ListenBrainz client used for "now playing" updates and scrobbling.
 * All calls authenticate with the user's personal ListenBrainz token.
 */
object ListenBrainz {
    private const val SUBMIT_URL = "https://api.listenbrainz.org/1/submit-listens"
    private const val VALIDATE_URL = "https://api.listenbrainz.org/1/validate-token"

    class ListenBrainzException(
        val statusCode: Int,
        message: String,
    ) : Exception(message)

    private val json =
        Json {
            isLenient = true
            ignoreUnknownKeys = true
        }

    private val client by lazy {
        HttpClient {
            install(ContentNegotiation) { json(json) }
            expectSuccess = false
        }
    }

    /** Returns the ListenBrainz user name for [token], or fails if the token is invalid. */
    suspend fun validateToken(token: String): Result<String> =
        try {
            val response =
                client.get(VALIDATE_URL) {
                    header(HttpHeaders.Authorization, "Token $token")
                }
            if (!response.status.isSuccess()) {
                throw ListenBrainzException(
                    response.status.value,
                    "ListenBrainz token validation failed (HTTP ${response.status.value})",
                )
            }
            val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
            if (body["valid"]?.jsonPrimitive?.booleanOrNull != true) {
                throw ListenBrainzException(401, "Invalid ListenBrainz token")
            }
            Result.success(body["user_name"]?.jsonPrimitive?.contentOrNull.orEmpty())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }

    suspend fun submitNowPlaying(
        token: String,
        artist: String,
        track: String,
        album: String? = null,
        durationMs: Long? = null,
    ): Result<Unit> =
        submit(
            token = token,
            listenType = "playing_now",
            listenedAt = null,
            artist = artist,
            track = track,
            album = album,
            durationMs = durationMs,
        )

    suspend fun scrobble(
        token: String,
        artist: String,
        track: String,
        album: String? = null,
        durationMs: Long? = null,
        listenedAt: Long,
    ): Result<Unit> =
        submit(
            token = token,
            listenType = "single",
            listenedAt = listenedAt,
            artist = artist,
            track = track,
            album = album,
            durationMs = durationMs,
        )

    private suspend fun submit(
        token: String,
        listenType: String,
        listenedAt: Long?,
        artist: String,
        track: String,
        album: String?,
        durationMs: Long?,
    ): Result<Unit> =
        try {
            val metadata =
                buildJsonObject {
                    put("artist_name", artist)
                    put("track_name", track)
                    if (!album.isNullOrBlank()) {
                        put("release_name", album)
                    }
                    if (durationMs != null && durationMs > 0L) {
                        putJsonObject("additional_info") {
                            put("duration_ms", durationMs)
                        }
                    }
                }
            val listen =
                buildJsonObject {
                    if (listenedAt != null) {
                        put("listened_at", listenedAt)
                    }
                    put("track_metadata", metadata)
                }
            val payload =
                buildJsonObject {
                    put("listen_type", listenType)
                    putJsonArray("payload") { add(listen) }
                }
            val response =
                client.post(SUBMIT_URL) {
                    header(HttpHeaders.Authorization, "Token $token")
                    contentType(ContentType.Application.Json)
                    setBody(payload.toString())
                }
            if (!response.status.isSuccess()) {
                throw ListenBrainzException(
                    response.status.value,
                    "ListenBrainz request failed (HTTP ${response.status.value}): ${response.bodyAsText()}",
                )
            }
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
}
