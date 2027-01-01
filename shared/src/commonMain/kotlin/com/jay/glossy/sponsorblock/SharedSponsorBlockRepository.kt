/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Cross-platform (KMP) SponsorBlock engine combining Glossy's 9-category
 * segment skipping, prefetching, and retries with Metrolist's bounded
 * response protection.
 */

package com.jay.glossy.sponsorblock

import androidx.datastore.preferences.core.Preferences
import com.jay.glossy.constants.SponsorBlockCategoriesKey
import com.jay.glossy.constants.SponsorBlockEnabledKey
import com.jay.glossy.constants.SponsorBlockPodcastOnlyKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.lyrics.DeviceCrypto
import com.jay.glossy.shared.network.ExpectedHttpFailureStatusCodes
import com.jay.glossy.shared.network.readTextLimited
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.max
import kotlin.math.roundToLong

class SharedSponsorBlockRepository(
    private val userAgent: String = "Glossy",
    private val onWarn: (String, Throwable?) -> Unit = { _, _ -> },
    private val client: HttpClient =
        HttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                socketTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        },
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    private val cacheMutex = Mutex()
    private val responseCache = LinkedHashMap<SponsorBlockRequestKey, List<SponsorBlockRawSegment>>()

    fun observeSettings(): Flow<SponsorBlockSettings> =
        GlossyDataStore.dataStore.data
            .map(::settingsFromPreferences)
            .distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        GlossyDataStore.edit { preferences ->
            preferences[SponsorBlockEnabledKey] = enabled
        }
    }

    suspend fun setPodcastOnly(podcastOnly: Boolean) {
        GlossyDataStore.edit { preferences ->
            preferences[SponsorBlockPodcastOnlyKey] = podcastOnly
        }
    }

    suspend fun setCategories(categories: Set<SponsorBlockCategory>) {
        val storedCategories = categories.mapTo(mutableSetOf(), SponsorBlockCategory::apiValue)
        GlossyDataStore.edit { preferences ->
            preferences[SponsorBlockCategoriesKey] = storedCategories
        }
    }

    suspend fun getSegments(
        videoId: String,
        settings: SponsorBlockSettings,
    ): List<SponsorBlockSegment>? {
        if (!isLookupWorthwhile(videoId, settings)) return emptyList()

        val orderedCategories =
            SponsorBlockCategory.entries.filter(settings.categories::contains)
        val segments = fetchWithRetry(videoId, orderedCategories) ?: return null

        val selected =
            segments
                .mapNotNull { rawSegment -> rawSegment.toSegmentOrNull(settings.categories) }
                .sortedWith(compareBy(SponsorBlockSegment::startMs, SponsorBlockSegment::endMs))

        if (selected.isEmpty()) return emptyList()

        val mergedSegments = ArrayList<SponsorBlockSegment>(selected.size)
        selected.forEach { segment ->
            val previous = mergedSegments.lastOrNull()
            if (previous != null && segment.startMs <= previous.endMs) {
                mergedSegments[mergedSegments.lastIndex] =
                    previous.copy(endMs = max(previous.endMs, segment.endMs))
            } else {
                mergedSegments += segment
            }
        }
        return mergedSegments
    }

    suspend fun prefetchSegments(
        videoIds: Collection<String>,
        settings: SponsorBlockSettings,
    ) {
        if (!settings.enabled || settings.categories.isEmpty()) return

        val orderedCategories =
            SponsorBlockCategory.entries.filter(settings.categories::contains)
        val categoryValues = orderedCategories.map(SponsorBlockCategory::apiValue)

        videoIds.forEach { videoId ->
            if (!YOUTUBE_VIDEO_ID.matches(videoId)) return@forEach
            val requestKey = SponsorBlockRequestKey(videoId, categoryValues)
            if (getCached(requestKey) != null) return@forEach
            try {
                fetchWithRetry(videoId, orderedCategories)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                onWarn("SponsorBlock prefetch failed for $videoId", throwable)
            }
        }
    }

    private fun isLookupWorthwhile(
        videoId: String,
        settings: SponsorBlockSettings,
    ): Boolean =
        YOUTUBE_VIDEO_ID.matches(videoId) &&
            settings.enabled &&
            settings.categories.isNotEmpty()

    private suspend fun fetchWithRetry(
        videoId: String,
        categories: List<SponsorBlockCategory>,
    ): List<SponsorBlockRawSegment>? {
        repeat(LOOKUP_ATTEMPTS) { attemptIndex ->
            val segments =
                try {
                    fetchSegments(videoId, categories)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (throwable: Throwable) {
                    onWarn("SponsorBlock lookup failed for $videoId", throwable)
                    null
                }
            if (segments != null) return segments
            if (attemptIndex < LOOKUP_ATTEMPTS - 1) {
                delay(RETRY_DELAY_MILLIS * (attemptIndex + 1))
            }
        }
        return null
    }

    private suspend fun fetchSegments(
        videoId: String,
        categories: List<SponsorBlockCategory>,
    ): List<SponsorBlockRawSegment>? =
        withContext(Dispatchers.IO) {
            val categoryValues = categories.map(SponsorBlockCategory::apiValue)
            val requestKey = SponsorBlockRequestKey(videoId, categoryValues)
            getCached(requestKey)?.let { return@withContext it }

            val response =
                client
                    .prepareGet("$DEFAULT_SPONSOR_BLOCK_API_URL/api/skipSegments/${videoId.sha256Prefix()}") {
                        attributes.put(ExpectedHttpFailureStatusCodes, setOf(HttpStatusCode.NotFound.value))
                        parameter("categories", json.encodeToString(categoryValues))
                        parameter("actionTypes", SKIP_ACTION_TYPES_JSON)
                        parameter("service", YOUTUBE_SERVICE)
                        header(HttpHeaders.UserAgent, userAgent)
                    }.readTextLimited(MAX_RESPONSE_BYTES)

            val segments =
                when (response.status.value) {
                    404 -> emptyList()
                    in 200..299 -> {
                        val body = response.body ?: return@withContext null
                        json
                            .decodeFromString<List<SponsorBlockVideoResponse>>(body)
                            .firstOrNull { it.videoId == videoId }
                            ?.segments
                            .orEmpty()
                            .take(MAX_SEGMENTS_PER_VIDEO)
                            .map { segment ->
                                SponsorBlockRawSegment(
                                    segment = segment.segment,
                                    category = segment.category,
                                    actionType = segment.actionType,
                                )
                            }
                    }
                    else -> {
                        onWarn("SponsorBlock answered ${response.status.value} for $videoId", null)
                        return@withContext null
                    }
                }

            putCached(requestKey, segments)
            segments
        }

    private fun settingsFromPreferences(preferences: Preferences): SponsorBlockSettings {
        val storedCategoryValues = preferences[SponsorBlockCategoriesKey]
        val categories =
            if (storedCategoryValues == null) {
                SponsorBlockCategory.entries.toSet()
            } else {
                storedCategoryValues.mapNotNullTo(linkedSetOf(), SponsorBlockCategory::fromApiValue)
            }

        return SponsorBlockSettings(
            enabled = preferences[SponsorBlockEnabledKey] ?: false,
            categories = categories,
            podcastOnly = preferences[SponsorBlockPodcastOnlyKey] ?: false,
        )
    }

    private suspend fun getCached(key: SponsorBlockRequestKey): List<SponsorBlockRawSegment>? =
        cacheMutex.withLock {
            val hit = responseCache.remove(key) ?: return@withLock null
            responseCache[key] = hit
            hit
        }

    private suspend fun putCached(
        key: SponsorBlockRequestKey,
        segments: List<SponsorBlockRawSegment>,
    ) = cacheMutex.withLock {
        responseCache.remove(key)
        while (responseCache.size >= MAX_CACHE_ENTRIES) {
            val oldest = responseCache.keys.firstOrNull() ?: break
            responseCache.remove(oldest)
        }
        responseCache[key] = segments
    }

    private fun SponsorBlockRawSegment.toSegmentOrNull(
        selectedCategories: Set<SponsorBlockCategory>,
    ): SponsorBlockSegment? {
        if (actionType != SKIP_ACTION_TYPE) return null
        val parsedCategory = SponsorBlockCategory.fromApiValue(category) ?: return null
        if (parsedCategory !in selectedCategories || segment.size < 2) return null

        val startSeconds = segment[0]
        val endSeconds = segment[1]
        if (
            !startSeconds.isFinite() ||
            !endSeconds.isFinite() ||
            startSeconds < 0.0 ||
            endSeconds <= startSeconds
        ) {
            return null
        }
        if (endSeconds > MAX_SUPPORTED_SECONDS) return null

        val startMs = (startSeconds * MILLIS_PER_SECOND).roundToLong().coerceAtLeast(0L)
        val endMs = (endSeconds * MILLIS_PER_SECOND).roundToLong()
        if (endMs - startMs < MIN_SEGMENT_DURATION_MILLIS) return null
        return SponsorBlockSegment(startMs = startMs, endMs = endMs)
    }

    private fun String.sha256Prefix(): String {
        val digest = DeviceCrypto.sha256(encodeToByteArray())
        return buildString(HASH_PREFIX_LENGTH) {
            for (index in 0 until HASH_PREFIX_LENGTH / 2) {
                val value = digest[index].toInt() and 0xFF
                append(HEX_DIGITS[value ushr 4])
                append(HEX_DIGITS[value and 0x0F])
            }
        }
    }

    private data class SponsorBlockRequestKey(
        val videoId: String,
        val categories: List<String>,
    )

    companion object {
        val shared: SharedSponsorBlockRepository by lazy { SharedSponsorBlockRepository() }

        private const val REQUEST_TIMEOUT_MILLIS = 10_000L
        private const val CONNECT_TIMEOUT_MILLIS = 8_000L
        private const val LOOKUP_ATTEMPTS = 2
        private const val RETRY_DELAY_MILLIS = 500L
        private const val MAX_CACHE_ENTRIES = 64
        private const val MAX_RESPONSE_BYTES = 1024 * 1024
        private const val MAX_SEGMENTS_PER_VIDEO = 1000
        private const val HASH_PREFIX_LENGTH = 4
        private const val SKIP_ACTION_TYPES_JSON = "[\"skip\"]"
        private const val YOUTUBE_SERVICE = "YouTube"
        private const val HEX_DIGITS = "0123456789abcdef"
        private const val SKIP_ACTION_TYPE = "skip"
        private const val MILLIS_PER_SECOND = 1_000.0
        private const val MIN_SEGMENT_DURATION_MILLIS = 100L
        private const val MAX_SUPPORTED_SECONDS = Long.MAX_VALUE / 1_000.0
        private val YOUTUBE_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    }
}
