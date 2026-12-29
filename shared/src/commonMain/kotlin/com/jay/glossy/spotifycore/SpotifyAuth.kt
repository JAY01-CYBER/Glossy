package com.jay.glossy.spotifycore

import com.jay.glossy.spotifycore.models.SpotifyInternalToken
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.floor
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Handles Spotify authentication using the web player's internal token endpoint.
 * Uses sp_dc cookies (extracted from WebView login) to obtain access tokens
 * without requiring a Spotify Developer Client ID.
 */
object SpotifyAuth {
    private const val TOKEN_URL = "https://open.spotify.com/api/token"
    private const val SERVER_TIME_URL = "https://open.spotify.com/api/server-time"
    private const val NUANCE_URL =
        "https://gist.githubusercontent.com/sonic-liberation/22ed9c6ba463899e933427f7de1f0eef/raw/nuances.json"
    private const val NUANCE_CACHE_TTL_NANOS = 5 * 60 * 1_000_000_000L
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val LOGIN_URL = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"

    private val json =
        Json {
            isLenient = true
            ignoreUnknownKeys = true
        }

    @Serializable
    private data class Nuance(
        val s: String,
        val v: Int,
    )

    private data class CachedNuance(
        val value: Nuance,
        val fetchedAt: TimeMark,
    )

    @Serializable
    private data class ServerTimeResponse(
        val serverTime: Long,
    )

    private val nuanceMutex = Mutex()
    private var cachedNuance: CachedNuance? = null
    private val httpClient by lazy { createSpotifyHttpClient() }

    /**
     * Fetches an internal web-player access token using session cookies and TOTP.
     */
    suspend fun fetchAccessToken(
        spDc: String,
        spKey: String = "",
    ): Result<SpotifyInternalToken> =
        try {
            val nuance = fetchNuance()
            val serverTimeSec = fetchServerTime()
            val totp = generateTotp(nuance.s, serverTimeSec)

            val tokenUrl =
                buildString {
                    append(TOKEN_URL)
                    append("?reason=transport")
                    append("&productType=web-player")
                    append("&totp=$totp")
                    append("&totpServer=$totp")
                    append("&totpVer=${nuance.v}")
                }

            val cookieHeader =
                buildString {
                    append("sp_dc=$spDc")
                    if (spKey.isNotEmpty()) {
                        append("; sp_key=$spKey")
                    }
                }

            val body = httpGet(tokenUrl, mapOf("Cookie" to cookieHeader))
            val token = json.decodeFromString<SpotifyInternalToken>(body)

            if (token.isAnonymous || token.accessToken.isBlank()) {
                throw Spotify.SpotifyException(
                    401,
                    "Received anonymous token — sp_dc cookie is invalid or expired",
                )
            }

            Result.success(token)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }

    private suspend fun fetchNuance(): Nuance =
        nuanceMutex.withLock {
            val cached = cachedNuance
            if (cached != null && cached.fetchedAt.elapsedNow().inWholeNanoseconds < NUANCE_CACHE_TTL_NANOS) {
                return@withLock cached.value
            }

            try {
                val nuances = json.decodeFromString<List<Nuance>>(httpGet(NUANCE_URL, emptyMap()))
                val latest =
                    nuances
                        .asSequence()
                        .filter { it.v > 0 && it.s.isValidBase32Secret() }
                        .maxByOrNull(Nuance::v)
                        ?: throw IllegalStateException("No valid Spotify TOTP configuration was returned")
                cachedNuance = CachedNuance(value = latest, fetchedAt = TimeSource.Monotonic.markNow())
                latest
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                cached?.value ?: throw Spotify.SpotifyException(
                    statusCode = 503,
                    message = "Spotify authentication is temporarily unavailable. Please try again.",
                    cause = error,
                )
            }
        }

    private fun String.isValidBase32Secret(): Boolean =
        isNotBlank() &&
            all { character ->
                character == '=' || character.uppercaseChar() in "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
            }

    private suspend fun fetchServerTime(): Long {
        val body =
            try {
                httpGet(SERVER_TIME_URL, emptyMap())
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw Spotify.SpotifyException(
                    statusCode = 503,
                    message = "Spotify authentication is temporarily unavailable. Please try again.",
                    cause = error,
                )
            }
        val response = json.decodeFromString<ServerTimeResponse>(body)
        return response.serverTime
    }

    /**
     * Generates a 6-digit TOTP using HMAC-SHA1 (RFC 6238).
     * @param secret Base32-encoded shared secret
     * @param serverTimeSec Spotify server time in seconds since epoch
     */
    private fun generateTotp(
        secret: String,
        serverTimeSec: Long,
    ): String {
        val key = base32Decode(secret)
        val interval = 30L
        val timeStep = floor(serverTimeSec.toDouble() / interval).toLong()

        val timeBytes = ByteArray(8)
        var value = timeStep
        for (i in 7 downTo 0) {
            timeBytes[i] = (value and 0xFF).toByte()
            value = value shr 8
        }

        val hash = SpotifyCrypto.hmacSha1(key, timeBytes)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val code =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)

        val otp = code % 1_000_000
        return otp.toString().padStart(6, '0')
    }

    private fun base32Decode(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val cleaned = input.uppercase().replace("=", "")

        val output = mutableListOf<Byte>()
        var buffer = 0
        var bitsLeft = 0

        for (c in cleaned) {
            val value = alphabet.indexOf(c)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                output.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }

        return output.toByteArray()
    }

    private suspend fun httpGet(
        urlString: String,
        extraHeaders: Map<String, String>,
    ): String {
        val response =
            httpClient.get(urlString) {
                header("User-Agent", USER_AGENT)
                header("Accept", "application/json, text/plain, */*")
                header("Accept-Language", "en")
                for ((key, value) in extraHeaders) {
                    header(key, value)
                }
            }
        if (!response.status.isSuccess()) {
            throw Spotify.SpotifyException(
                response.status.value,
                "Request failed with HTTP ${response.status.value}",
            )
        }
        return response.bodyAsText()
    }
}
