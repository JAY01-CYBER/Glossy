/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lossless

import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber

/**
 * Looks up a lossless master on the Internet Archive.
 *
 * The Archive hosts millions of audio items, many of which carry lossless
 * originals: FLAC 16/44 or better, WAV, and lossless MP4. This source searches
 * those items using the Archive's public full-text search API (no account or
 * API key needed), scores the results against the track's title and artist, and
 * then reads the item's file list to find the best lossless file.
 *
 * The design mirrors [LosslessSource]'s contract:
 * - Returns a [LosslessStream] when a suitable file is found.
 * - Returns null and records the reason when nothing matches.
 * - Never throws: a timeout or unexpected response means null, not a crash.
 *
 * ## Search strategy
 * 1. `GET https://archive.org/advancedsearch.php?q=…&fl=identifier,title,creator&output=json&rows=5`
 *    with a Lucene query of `title:"{title}" AND creator:"{artist}" AND mediatype:audio`.
 * 2. For each candidate (up to 5), fetch
 *    `GET https://archive.org/metadata/{identifier}/files`
 *    and pick the best lossless file by [fileScore].
 * 3. Stream URL: `https://archive.org/download/{identifier}/{filename}`.
 *
 * ## File ranking ([fileScore])
 * FLAC and WAV are preferred over MP3 and OGG. Within lossless formats, a
 * higher bit-depth or sample rate wins. The Archive stores many formats per
 * item; MP3s are common because Archive generates them automatically — this
 * code skips any file whose `format` field Archive sets to "MP3" or "VBR MP3".
 */
internal object InternetArchiveSource {

    private const val TAG = "InternetArchiveSource"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client =
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

    /**
     * Lossless format names the Archive uses in its `format` field.
     * Ordered from most to least preferred.
     */
    private val LOSSLESS_FORMATS = listOf(
        "Flac",
        "FLAC",
        "24bit Flac",
        "Lossless Audio",
        "Wave",
        "WAVE",
        "WAV",
        "AIFF",
        "Apple Lossless Audio",
    )

    /** Format names the Archive auto-generates — always skip these. */
    private val SKIP_FORMATS = setOf(
        "MP3",
        "VBR MP3",
        "64Kbps MP3",
        "128Kbps MP3",
        "Ogg Vorbis",
        "Opus",
        "Spectrogram",
        "JPEG",
        "PNG",
        "JPEG Thumb",
        "Item Tile",
        "Metadata",
        "Unknown",
    )

    /**
     * The highest-quality lossless file from the Internet Archive for a track,
     * or null when nothing suitable is found.
     */
    suspend fun resolve(
        title: String?,
        artist: String?,
        durationSeconds: Int,
    ): LosslessStream? =
        withContext(Dispatchers.IO) {
            if (title.isNullOrBlank()) {
                Timber.tag(TAG).d("No title — skipping Archive search")
                return@withContext null
            }

            val identifiers = searchIdentifiers(title, artist)
            if (identifiers.isEmpty()) {
                Timber.tag(TAG).d("Archive search returned no results for \"$title\"")
                return@withContext null
            }

            for (identifier in identifiers) {
                val stream = bestFileFor(identifier, title, durationSeconds)
                if (stream != null) {
                    Timber.tag(TAG).d("Archive: found $identifier → ${stream.badge}")
                    return@withContext stream
                }
            }

            Timber.tag(TAG).d("Archive: no lossless file found for \"$title\"")
            null
        }

    // ── Search ───────────────────────────────────────────────────────────────

    /**
     * Returns up to 5 Archive item identifiers that match the query.
     * Tries title+artist first, then title alone.
     */
    private fun searchIdentifiers(title: String, artist: String?): List<String> {
        val queries = buildList {
            if (!artist.isNullOrBlank()) {
                add("title:\"${title.lucene()}\" AND creator:\"${artist.lucene()}\" AND mediatype:audio")
            }
            add("title:\"${title.lucene()}\" AND mediatype:audio")
        }

        for (query in queries) {
            val url = "https://archive.org/advancedsearch.php"
                .toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("q", query)
                ?.addQueryParameter("fl[]", "identifier")
                ?.addQueryParameter("fl[]", "title")
                ?.addQueryParameter("fl[]", "creator")
                ?.addQueryParameter("output", "json")
                ?.addQueryParameter("rows", "5")
                ?.addQueryParameter("page", "1")
                ?.build()
                ?: continue

            val identifiers = runCatching {
                client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
                    .execute()
                    .use { response ->
                        if (!response.isSuccessful) return@use emptyList()
                        parseIdentifiers(response.body?.string().orEmpty())
                    }
            }.onFailure {
                Timber.tag(TAG).w(it, "Archive search failed for \"$title\"")
            }.getOrDefault(emptyList())

            if (identifiers.isNotEmpty()) return identifiers
        }
        return emptyList()
    }

    private fun parseIdentifiers(body: String): List<String> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val response = root["response"] as? JsonObject ?: return emptyList()
        val docs = response["docs"] as? JsonArray ?: return emptyList()
        return docs.mapNotNull { doc ->
            (doc as? JsonObject)?.string("identifier")
        }
    }

    // ── File selection ───────────────────────────────────────────────────────

    /**
     * Fetches the file list for [identifier] and returns the best lossless
     * file, or null when none qualify.
     *
     * Duration matching: the Archive stores per-file duration in the metadata.
     * When [durationSeconds] is nonzero and the file declares its own, prefer
     * files within ±10 s of the requested duration to avoid picking an
     * interview intro or album track by the same name.
     */
    private fun bestFileFor(
        identifier: String,
        title: String,
        durationSeconds: Int,
    ): LosslessStream? {
        val metaUrl = "https://archive.org/metadata/$identifier/files"

        val files = runCatching {
            client.newCall(Request.Builder().url(metaUrl).header("Accept", "application/json").build())
                .execute()
                .use { response ->
                    if (!response.isSuccessful) return@use null
                    parseFiles(response.body?.string().orEmpty())
                }
        }.onFailure {
            Timber.tag(TAG).w(it, "Archive metadata failed for $identifier")
        }.getOrNull() ?: return null

        // Keep only lossless formats; skip anything Archive auto-generates.
        val candidates = files.filter { file ->
            val fmt = file.format ?: return@filter false
            fmt !in SKIP_FORMATS && LOSSLESS_FORMATS.any { it.equals(fmt, ignoreCase = true) }
        }
        if (candidates.isEmpty()) return null

        // Prefer files whose name or declared title contains the track title.
        val norm = normalise(title)
        val durationFiltered =
            if (durationSeconds > 0) {
                candidates.filter { file ->
                    val len = file.length
                    len == null || kotlin.math.abs(len - durationSeconds) <= 10
                }.ifEmpty { candidates }
            } else {
                candidates
            }

        val titleMatched = durationFiltered.filter { normalise(it.name).contains(norm) || normalise(it.title).contains(norm) }
        val pool = titleMatched.ifEmpty { durationFiltered }

        val best = pool.maxWithOrNull(
            compareByDescending<ArchiveFile> { fileScore(it.format) }
                .thenByDescending { it.bitDepth ?: 0 }
                .thenByDescending { it.sampleRate ?: 0 }
        ) ?: return null

        val streamUrl = "https://archive.org/download/$identifier/${best.name}"
        return LosslessStream(
            url = streamUrl,
            codec = codecFrom(best.format),
            bitDepth = best.bitDepth ?: 0,
            sampleRateHz = best.sampleRate?.let { normaliseSampleRate(it) } ?: 0,
            bitrate = 0,
            expiresInSeconds = 3600,
            provider = "Internet Archive",
        )
    }

    private data class ArchiveFile(
        val name: String,
        val format: String?,
        val title: String?,
        /** Duration in seconds, as a Double (the Archive stores it as a string like "234.56"). */
        val length: Double?,
        val bitDepth: Int?,
        val sampleRate: Int?,
    )

    private fun parseFiles(body: String): List<ArchiveFile> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val result = root["result"] as? JsonArray ?: return emptyList()
        return result.mapNotNull { it as? JsonObject }.map { obj ->
            ArchiveFile(
                name = obj.string("name") ?: return@map null,
                format = obj.string("format"),
                title = obj.string("title"),
                length = obj.string("length")?.toDoubleOrNull(),
                bitDepth = obj.string("bit_depth", "bitDepth")?.toIntOrNull(),
                sampleRate = obj.string("sample_rate", "sampleRate")?.toIntOrNull(),
            )
        }.filterNotNull()
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    /**
     * Higher is better. Scores the Archive's format string; unknown formats
     * get 0 so they fall behind everything we know to be lossless.
     */
    private fun fileScore(format: String?): Int =
        when {
            format == null -> 0
            format.contains("24bit", ignoreCase = true) -> 7
            format.contains("flac", ignoreCase = true) -> 6
            format.contains("lossless", ignoreCase = true) -> 5
            format.contains("wave", ignoreCase = true) || format.contains("wav", ignoreCase = true) -> 4
            format.contains("aiff", ignoreCase = true) -> 3
            format.contains("alac", ignoreCase = true) || format.contains("apple lossless", ignoreCase = true) -> 5
            format.contains("shorten", ignoreCase = true) -> 2
            else -> 0
        }

    private fun codecFrom(format: String?): String =
        when {
            format == null -> "FLAC"
            format.contains("flac", ignoreCase = true) -> "FLAC"
            format.contains("wav", ignoreCase = true) || format.contains("wave", ignoreCase = true) -> "WAV"
            format.contains("aiff", ignoreCase = true) -> "AIFF"
            format.contains("alac", ignoreCase = true) || format.contains("apple lossless", ignoreCase = true) -> "ALAC"
            format.contains("shorten", ignoreCase = true) -> "SHN"
            else -> "FLAC"
        }

    private fun normaliseSampleRate(value: Int): Int =
        if (value in 1..500) value * 1000 else value

    private fun normalise(value: String?): String =
        value.orEmpty().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    /** Escapes characters Lucene treats as special inside a quoted phrase. */
    private fun String.lucene(): String = replace("\"", "\\\"")

    private fun JsonObject.string(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        }
}
