package com.metrolist.shazamkit

import com.metrolist.shazamkit.models.RecognitionResult
import com.metrolist.shazamkit.models.ShazamRequestJson
import com.metrolist.shazamkit.models.ShazamResponseJson
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.time.Clock

/**
 * Shazam music recognition with built-in rate limiting and queue management
 */
object Shazam {
    private const val TAG = "ShazamApi"

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    // Configuration
    private const val MAX_CONCURRENT_REQUESTS = 2
    private const val MIN_REQUEST_INTERVAL_MS = 1000L
    private const val MAX_RETRIES = 3
    private const val INITIAL_RETRY_DELAY_MS = 2000L
    private const val CACHE_DURATION_MS = 300000L
    private const val MAX_QUEUE_SIZE = 50

    // Internal State
    private val activeRequests = MutableStateFlow(0)
    private val lastRequestTime = MutableStateFlow(0L)
    private val requestMutex = Mutex()
    private val requestQueue = MutableStateFlow<List<PendingRequest>>(emptyList())
    private val resultCache = MutableStateFlow<Map<String, CachedResult>>(emptyMap())
    private var nextRequestId = 0L
    private var isProcessingQueue = false

    // HTTP Client Configuration
    private val client by lazy {
        HttpClient {
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                    },
                )
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 30_000
                socketTimeoutMillis = 30_000
            }
            expectSuccess = false
        }
    }

    private val userAgents = listOf(
        "Dalvik/2.1.0 (Linux; U; Android 5.0.2; VS980 4G Build/LRX22G)",
        "Dalvik/1.6.0 (Linux; U; Android 4.4.2; SM-T210 Build/KOT49H)",
        "Dalvik/2.1.0 (Linux; U; Android 5.1.1; SM-P905V Build/LMY47X)",
        "Dalvik/2.1.0 (Linux; U; Android 6.0.1; SM-G920F Build/MMB29K)",
        "Dalvik/2.1.0 (Linux; U; Android 5.0; SM-G900F Build/LRX21T)",
    )

    private val timezones = listOf(
        "Europe/Paris", "Europe/London", "America/New_York",
        "America/Los_Angeles", "Asia/Tokyo", "Asia/Dubai",
    )

    private fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    private fun logD(message: String) {
        println("$TAG: $message")
    }

    private fun logW(message: String, throwable: Throwable? = null) {
        val detail = throwable?.stackTraceToString()?.let { "\n$it" } ?: ""
        println("$TAG: WARN $message$detail")
    }

    /**
     * Recognize music from audio signature
     *
     * @param signature Audio signature in Shazam DejaVu format
     * @param sampleDurationMs Sample duration in milliseconds
     * @return Result containing recognition result or error
     */
    suspend fun recognize(signature: String, sampleDurationMs: Long): Result<RecognitionResult> {
        val cacheKey = generateCacheKey(signature)
        getCachedResult(cacheKey)?.let {
            logD("Cache hit for key=$cacheKey")
            return Result.success(it)
        }

        logD("No cache hit, enqueueing request (pending=${requestQueue.value.size}, active=${activeRequests.value})")
        return enqueueRequest(signature, sampleDurationMs)
    }

    /**
     * Get number of pending requests in queue
     */
    fun getPendingRequestsCount(): Int = requestQueue.value.size

    /**
     * Get number of active requests
     */
    fun getActiveRequestsCount(): Int = activeRequests.value

    /**
     * Clear cache
     */
    fun clearCache() {
        resultCache.value = emptyMap()
    }

    /**
     * Cancel all pending requests
     */
    fun cancelPendingRequests() {
        requestQueue.value = emptyList()
    }

    /**
     * Cleanup resources
     */
    fun cleanup() {
        cancelPendingRequests()
        clearCache()
        client.close()
    }

    /**
     * Enqueue request for processing
     */
    private suspend fun enqueueRequest(
        signature: String,
        sampleDurationMs: Long,
    ): Result<RecognitionResult> = requestMutex.withLock {
        if (requestQueue.value.size >= MAX_QUEUE_SIZE) {
            logW("Request queue full (${requestQueue.value.size}/$MAX_QUEUE_SIZE), rejecting request")
            return Result.failure(Exception("Request queue is full. Please wait."))
        }

        val requestId = nextRequestId++
        val request = PendingRequest(
            id = requestId,
            signature = signature,
            sampleDurationMs = sampleDurationMs,
        )

        requestQueue.update { it + request }
        logD("Request #$requestId enqueued (queue size=${requestQueue.value.size})")

        if (!isProcessingQueue) {
            isProcessingQueue = true
            logD("Starting queue processor")
            processQueue()
        }

        return request.awaitResult()
    }

    /**
     * Process request queue
     */
    private suspend fun processQueue() {
        while (true) {
            val queue = requestQueue.value
            val request = queue.firstOrNull() ?: break
            requestQueue.value = queue.drop(1)

            while (activeRequests.value >= MAX_CONCURRENT_REQUESTS) {
                delay(100)
            }

            activeRequests.update { it + 1 }

            scope.launch {
                try {
                    val result = executeRequest(request.signature, request.sampleDurationMs)
                    request.completeWith(result)
                } catch (e: Exception) {
                    logW("Request #${request.id} failed in queue processor", e)
                    request.completeWith(Result.failure(e))
                } finally {
                    activeRequests.update { it - 1 }
                }
            }

            enforceRateLimit()
        }

        isProcessingQueue = false
    }

    /**
     * Execute recognition request with retry logic
     */
    private suspend fun executeRequest(
        signature: String,
        sampleDurationMs: Long,
    ): Result<RecognitionResult> {
        var lastException: Exception? = null

        for (attempt in 0 until MAX_RETRIES) {
            try {
                enforceRateLimit()

                val result = performRecognition(signature, sampleDurationMs)

                val cacheKey = generateCacheKey(signature)
                cacheResult(cacheKey, result)
                logD("Request succeeded on attempt ${attempt + 1}")

                return Result.success(result)
            } catch (e: Exception) {
                lastException = e
                logW("Request failed on attempt ${attempt + 1}/$MAX_RETRIES", e)

                if (e.message?.contains("429") == true ||
                    e.message?.contains("Too many requests", ignoreCase = true) == true
                ) {
                    if (attempt < MAX_RETRIES - 1) {
                        val delayTime = calculateBackoffDelay(attempt)
                        logD("Rate limited, retrying in ${delayTime}ms (attempt ${attempt + 2}/$MAX_RETRIES)")
                        delay(delayTime)
                        continue
                    }
                } else {
                    throw e
                }
            }
        }

        throw lastException ?: Exception("Recognition failed after $MAX_RETRIES attempts")
    }

    /**
     * Perform actual recognition request
     */
    private suspend fun performRecognition(
        signature: String,
        sampleDurationMs: Long,
    ): RecognitionResult {
        val timestamp = nowMillis() / 1000
        val uuid1 = randomUuid().uppercase()
        val uuid2 = randomUuid()

        val request = ShazamRequestJson(
            geolocation = ShazamRequestJson.Geolocation(
                altitude = Random.nextDouble() * 400 + 100,
                latitude = Random.nextDouble() * 180 - 90,
                longitude = Random.nextDouble() * 360 - 180,
            ),
            signature = ShazamRequestJson.Signature(
                samplems = sampleDurationMs,
                timestamp = timestamp,
                uri = signature,
            ),
            timestamp = timestamp,
            timezone = timezones.random(),
        )

        logD("Sending recognition request to Shazam API")
        val response = client.post("https://amp.shazam.com/discovery/v5/en/US/android/-/tag/$uuid1/$uuid2") {
            parameter("sync", "true")
            parameter("webv3", "true")
            parameter("sampling", "true")
            parameter("connected", "")
            parameter("shazamapiversion", "v3")
            parameter("sharehub", "true")
            parameter("video", "v3")
            header("User-Agent", userAgents.random())
            header("Content-Language", "en_US")
            contentType(ContentType.Application.Json)
            setBody(request)
        }

        if (!response.status.isSuccess()) {
            val statusCode = response.status.value
            logW("Shazam API returned HTTP $statusCode")
            when (statusCode) {
                429 -> throw Exception("Too many requests")
                404 -> throw Exception("No match found")
                in 500..599 -> throw Exception("Shazam service temporarily unavailable")
                else -> throw Exception("Recognition failed (error $statusCode)")
            }
        }

        val shazamResponse = response.body<ShazamResponseJson>()
        logD("Shazam API response received, hasTrack=${shazamResponse.track != null}")
        return shazamResponse.toRecognitionResult()
            ?: throw Exception("No match found")
    }

    /**
     * Enforce minimum time between requests
     */
    private suspend fun enforceRateLimit() {
        val currentTime = nowMillis()
        val timeSinceLastRequest = currentTime - lastRequestTime.value

        if (timeSinceLastRequest < MIN_REQUEST_INTERVAL_MS) {
            val delayTime = MIN_REQUEST_INTERVAL_MS - timeSinceLastRequest
            delay(delayTime)
        }

        lastRequestTime.value = nowMillis()
    }

    /**
     * Calculate delay using Exponential Backoff
     */
    private fun calculateBackoffDelay(attempt: Int): Long {
        return INITIAL_RETRY_DELAY_MS * (1 shl attempt)
    }

    /**
     * Generate cache key
     */
    private fun generateCacheKey(signature: String): String {
        return signature.hashCode().toString()
    }

    /**
     * Get result from cache
     */
    private fun getCachedResult(key: String): RecognitionResult? {
        val cached = resultCache.value[key] ?: return null
        val currentTime = nowMillis()

        if (currentTime - cached.timestamp > CACHE_DURATION_MS) {
            resultCache.update { it - key }
            return null
        }

        return cached.result
    }

    /**
     * Cache result
     */
    private fun cacheResult(key: String, result: RecognitionResult) {
        resultCache.update { cache ->
            cache + (key to CachedResult(timestamp = nowMillis(), result = result))
        }
        logD("Result cached for key=$key (cache size=${resultCache.value.size})")

        cleanupCache()
    }

    /**
     * Cleanup expired cache entries
     */
    private fun cleanupCache() {
        if (resultCache.value.size < 100) return
        logD("Cache cleanup: ${resultCache.value.size} entries, pruning expired")

        val currentTime = nowMillis()
        resultCache.update { cache ->
            cache.filterValues { currentTime - it.timestamp <= CACHE_DURATION_MS }
        }
    }

    private fun randomUuid(): String {
        val hex = "0123456789abcdef"
        val bytes = Random.nextBytes(16)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        return buildString(36) {
            for (i in bytes.indices) {
                if (i == 4 || i == 6 || i == 8 || i == 10) append('-')
                val value = bytes[i].toInt() and 0xFF
                append(hex[value ushr 4])
                append(hex[value and 0x0F])
            }
        }
    }

    /**
     * Convert Shazam response to internal model
     */
    private fun ShazamResponseJson.toRecognitionResult(): RecognitionResult? {
        val track = this.track ?: return null

        val songSection = track.sections?.find { it?.type == "SONG" }
        val metadata = songSection?.metadata
        val album = metadata?.find { it?.title == "Album" }?.text
        val label = metadata?.find { it?.title == "Label" }?.text
        val releaseDate = metadata?.find { it?.title == "Released" }?.text

        val lyricsSection = track.sections?.find { it?.type == "LYRICS" }
        val lyrics = lyricsSection?.text

        val appleAction = track.hub?.options?.firstOrNull {
            it?.providername?.contains("apple", ignoreCase = true) == true
        }?.actions?.firstOrNull()

        val spotifyProvider = track.hub?.providers?.find {
            it?.caption?.contains("spotify", ignoreCase = true) == true
        }

        val youtubeAction = track.hub?.options?.find {
            it?.type?.contains("video", ignoreCase = true) == true
        }?.actions?.firstOrNull()

        val youtubeVideoId = youtubeAction?.uri?.let { uri ->
            uri.substringAfterLast("v=", "").takeIf { it.isNotEmpty() }
                ?: uri.substringAfterLast("/", "").takeIf { it.isNotEmpty() && it.length == 11 }
        }

        return RecognitionResult(
            trackId = track.key ?: tagid ?: "",
            title = track.title ?: "",
            artist = track.subtitle ?: "",
            album = album,
            coverArtUrl = track.images?.coverart,
            coverArtHqUrl = track.images?.coverarthq,
            genre = track.genres?.primary,
            releaseDate = releaseDate,
            label = label,
            lyrics = lyrics,
            shazamUrl = track.url,
            appleMusicUrl = appleAction?.uri,
            spotifyUrl = spotifyProvider?.actions?.firstOrNull()?.uri,
            isrc = track.isrc,
            youtubeVideoId = youtubeVideoId,
        )
    }

    /**
     * Pending request in queue
     */
    private class PendingRequest(
        val id: Long,
        val signature: String,
        val sampleDurationMs: Long,
    ) {
        private var result: Result<RecognitionResult>? = null
        private var isCompleted = false

        suspend fun awaitResult(): Result<RecognitionResult> {
            while (!isCompleted) {
                delay(50)
            }
            return result ?: Result.failure(Exception("Result not received"))
        }

        fun completeWith(result: Result<RecognitionResult>) {
            this.result = result
            this.isCompleted = true
        }
    }

    /**
     * Cached result
     */
    private data class CachedResult(
        val timestamp: Long,
        val result: RecognitionResult,
    )
}
