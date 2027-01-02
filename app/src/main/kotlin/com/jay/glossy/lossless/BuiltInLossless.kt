/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lossless

import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber

/**
 * The STREAMINFO block of a FLAC stream, read from the first 42 bytes.
 *
 * The range probe only downloads 8 KB, so the player can name a master and
 * trust its duration before Media3 opens the whole file. Fields follow RFC 9639:
 * 20-bit sample rate, 3-bit channel count, 5-bit bit depth, 36-bit sample count.
 */
internal data class FlacStreamInfo(
    val sampleRateHz: Int,
    val channels: Int,
    val bitDepth: Int,
    val totalSamples: Long,
) {
    val durationSeconds: Double
        get() = if (sampleRateHz > 0) totalSamples.toDouble() / sampleRateHz else 0.0

    fun durationMatches(expectedSeconds: Int): Boolean {
        if (totalSamples <= 0L || expectedSeconds <= 0) return true
        val tolerance = max(MIN_DURATION_TOLERANCE_SECONDS, expectedSeconds * DURATION_TOLERANCE_RATIO)
        return abs(durationSeconds - expectedSeconds) <= tolerance
    }

    companion object {
        private const val MIN_DURATION_TOLERANCE_SECONDS = 5.0
        private const val DURATION_TOLERANCE_RATIO = 0.03
        private const val HEADER_BYTES = 42
        private const val STREAMINFO_TYPE = 0
        private const val STREAMINFO_LENGTH = 34
        private const val MAX_SAMPLE_RATE_HZ = 655_350
        private const val MAX_BITS_PER_SAMPLE = 32
        private val MAGIC = byteArrayOf(0x66, 0x4C, 0x61, 0x43)

        fun parse(body: ByteArray): FlacStreamInfo? {
            if (body.size < HEADER_BYTES) return null
            if ((0 until 4).any { body[it] != MAGIC[it] }) return null
            if ((u(body, 4) and 0x7F) != STREAMINFO_TYPE) return null
            val length = (u(body, 5) shl 16) or (u(body, 6) shl 8) or u(body, 7)
            if (length != STREAMINFO_LENGTH) return null
            val sampleRate = (u(body, 18) shl 12) or (u(body, 19) shl 4) or (u(body, 20) shr 4)
            val channels = ((u(body, 20) shr 1) and 0x07) + 1
            val bitsPerSample = (((u(body, 20) and 0x01) shl 4) or (u(body, 21) shr 4)) + 1
            val totalSamples =
                ((u(body, 21) and 0x0F).toLong() shl 32) or
                    (u(body, 22).toLong() shl 24) or
                    (u(body, 23).toLong() shl 16) or
                    (u(body, 24).toLong() shl 8) or
                    u(body, 25).toLong()
            if (sampleRate <= 0 || sampleRate > MAX_SAMPLE_RATE_HZ) return null
            if (bitsPerSample < 4 || bitsPerSample > MAX_BITS_PER_SAMPLE) return null
            return FlacStreamInfo(sampleRate, channels, bitsPerSample, totalSamples)
        }

        private fun u(body: ByteArray, index: Int): Int = body[index].toInt() and 0xFF
    }
}

/** One of the built-in catalogues the automatic lossless lane can ask. */
internal enum class BuiltInProvider(val label: String) {
    ARCOD("Arcod"),
    KUWO("Kuwo"),
}

internal data class LosslessQuery(
    val title: String,
    val artist: String,
    val durationSeconds: Int,
)

/** A search row that can be turned into a direct stream once picked. */
internal data class LosslessCandidate(
    val provider: BuiltInProvider,
    val id: String,
    val title: String,
    val artist: String,
    val durationSeconds: Int,
    val version: String = "",
    val kuwoBitrate: String = "",
    val kuwoTime: String = "",
    val kuwoSign: String = "",
)

internal data class BuiltInResult(
    val stream: LosslessStream?,
    val failure: String = "",
)

/**
 * Pure parsing and ranking for the built-in providers.
 *
 * Kept free of Android and network types so the matching rules can be exercised
 * by JVM unit tests without a device or a live catalogue.
 */
internal object LosslessMatch {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val numericId = Regex("""^\d{1,24}$""")
    private val hexSign = Regex("""^[0-9a-fA-F]{32}$""")
    private val whitespace = Regex("""\s+""")
    private val bracketGroup = Regex("""[\(\[（【]\s*([^()\[\]（）【】]{1,80}?)\s*[\)\]）】]""")
    private val featuringTail = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val dashTail = Regex("""\s[-–—]\s(.+)$""")
    private val explicitEdition = Regex("""\s*[\(\[]explicit[\)\]]\s*$""", RegexOption.IGNORE_CASE)
    private val versionSuffix = Regex("""^[\(\[][^()\[\]]{2,60}[\)\]]$""")
    private val artistSplit =
        Regex(
            """\s*(?:&|,|/|;|、|×|\+|\bfeat\.?|\bft\.?|\bfeaturing\b|\bwith\b|\bx\b)\s*""",
            RegexOption.IGNORE_CASE,
        )
    private val entityRef = Regex("""&(#x?[0-9a-fA-F]+|[a-zA-Z]+);""")
    private val noiseTail =
        Regex("""\b(?:remaster(?:ed)?|official|video|audio|lyrics?|visuali[sz]er|hd|hq|mv|m/v)\b""", RegexOption.IGNORE_CASE)
    private val remasterPattern = Regex("""\bremaster(?:ed)?\b""", RegexOption.IGNORE_CASE)

    private const val REMASTER_MARKER = "remaster"
    private const val MIN_MATCH_SCORE = 85
    private const val MIN_DURATION_DELTA_SECONDS = 8
    private const val DURATION_TOLERANCE_RATIO = 0.06

    private val MARKER_PATTERNS: List<Pair<String, Regex>> =
        listOf(
            "live" to Regex("""\blive\b""", RegexOption.IGNORE_CASE),
            "remix" to Regex("""\b(?:remix|rmx|re-?mix)\b""", RegexOption.IGNORE_CASE),
            "acoustic" to Regex("""\bacoustic\b""", RegexOption.IGNORE_CASE),
            "instrumental" to Regex("""\binstrumental\b""", RegexOption.IGNORE_CASE),
            "karaoke" to Regex("""\bkaraoke\b""", RegexOption.IGNORE_CASE),
            "cover" to Regex("""\bcover\b""", RegexOption.IGNORE_CASE),
            "demo" to Regex("""\bdemo\b""", RegexOption.IGNORE_CASE),
            "sped-up" to Regex("""\bsped[- ]?up\b""", RegexOption.IGNORE_CASE),
            "slowed" to Regex("""\bslowed\b""", RegexOption.IGNORE_CASE),
            "nightcore" to Regex("""\bnightcore\b""", RegexOption.IGNORE_CASE),
            "reverb" to Regex("""\breverb\b""", RegexOption.IGNORE_CASE),
            "unplugged" to Regex("""\bunplugged\b""", RegexOption.IGNORE_CASE),
            "orchestral" to Regex("""\borchestra(?:l)?\b""", RegexOption.IGNORE_CASE),
            "acapella" to Regex("""\ba[- ]?capp?ella\b""", RegexOption.IGNORE_CASE),
            "piano" to Regex("""\bpiano\b""", RegexOption.IGNORE_CASE),
            "extended" to Regex("""\bextended\b""", RegexOption.IGNORE_CASE),
            "edit" to Regex("""\bedit\b""", RegexOption.IGNORE_CASE),
        )

    private val STREAM_PATHS =
        mapOf(
            "api.arcod.xyz" to "/v2/stream/play",
            "relay.arcod.xyz" to "/stream",
        )

    private val NAMED_ENTITIES =
        mapOf(
            "amp" to "&",
            "quot" to "\"",
            "apos" to "'",
            "lt" to "<",
            "gt" to ">",
            "nbsp" to " ",
        )

    private data class CandidateScore(val total: Int, val durationDelta: Int)

    private data class DurationScore(val points: Int, val delta: Int)

    /** The part of a title worth sending to a catalogue search. */
    fun searchTitle(raw: String?): String {
        val decoded = decodeEntities(raw.orEmpty()).trim()
        if (decoded.isEmpty()) return ""
        val outside = bracketGroup.replace(decoded, " ")
        val withoutFeature = featuringTail.replace(outside, " ")
        val withoutVersion = stripDashVersion(withoutFeature)
        return collapse(withoutVersion).ifEmpty { collapse(decoded) }
    }

    /** The lead artist in a YouTube-style credit list. */
    fun primaryArtist(raw: String?): String {
        val decoded = decodeEntities(raw.orEmpty()).trim()
        if (decoded.isEmpty()) return ""
        return decoded.split(artistSplit).map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: decoded
    }

    fun parseArcodSearch(body: String): List<LosslessCandidate>? {
        val root = parseObject(body) ?: return null
        if (root.bool("success") != true) return null
        val data = root["data"] as? JsonObject ?: return null
        val tracks = data["tracks"] as? JsonObject ?: return null
        val items = tracks["items"] as? JsonArray ?: return emptyList()
        return items.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            val track = row["item"] as? JsonObject ?: row
            val id = track.text("id")?.takeIf { isNumericId(it) } ?: return@mapNotNull null
            val title = track.text("title") ?: return@mapNotNull null
            val duration = track.int("duration")?.takeIf { it in 1..86_400 } ?: return@mapNotNull null
            val performer = (track["performer"] as? JsonObject)?.text("name")
            val artists =
                (track["artists"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonObject)?.text("name") }
                    ?.filter { it.isNotEmpty() }
                    ?.joinToString(", ")
                    .orEmpty()
            val artist = performer?.takeIf { it.isNotEmpty() } ?: artists
            val version = track.text("version").orEmpty()
            LosslessCandidate(
                provider = BuiltInProvider.ARCOD,
                id = id,
                title = title,
                artist = artist,
                durationSeconds = duration,
                version = version,
            )
        }.distinctBy { it.id }
    }

    fun parseKuwoSearch(body: String): List<LosslessCandidate>? {
        val root = parseObject(body) ?: return null
        if (root.int("code") != 0) return null
        val data = root["data"] as? JsonObject ?: return emptyList()
        val rows = data["list"] as? JsonArray ?: return emptyList()
        return rows.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            val id = row.text("id")?.takeIf { isNumericId(it) } ?: return@mapNotNull null
            val title = cleanText(row.text("name")) ?: return@mapNotNull null
            val bitrate = row.flacBitrate() ?: return@mapNotNull null
            val time = row.text("time")?.takeIf { it.toLongOrNull() != null } ?: return@mapNotNull null
            val sign = row.text("sign")?.takeIf { hexSign.matches(it) } ?: return@mapNotNull null
            val duration = row.int("duration")?.takeIf { it in 1..86_400 } ?: return@mapNotNull null
            val artists =
                cleanText(row.text("artist"))
                    .orEmpty()
                    .split('&', '、')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
            val rawAlbum = cleanText(row.text("album_name")).orEmpty()
            val album = explicitEdition.replace(rawAlbum, "").trim()
            val albumVersion =
                album.takeIf { it.startsWith(title, ignoreCase = true) }
                    ?.substring(title.length)
                    ?.trim()
                    ?.takeIf { versionSuffix.matches(it) }
                    .orEmpty()
            LosslessCandidate(
                provider = BuiltInProvider.KUWO,
                id = id,
                title = title,
                artist = artists.joinToString(", "),
                durationSeconds = duration,
                version = albumVersion,
                kuwoBitrate = bitrate.toString(),
                kuwoTime = time,
                kuwoSign = sign,
            )
        }.distinctBy { it.id }
    }

    fun parseArcodStreamUrl(body: String): String? =
        parseObject(body)?.text("url")?.takeIf { isAllowedArcodStreamUrl(it) }

    fun parseKuwoStreamUrl(body: String, songId: String): String? {
        val root = parseObject(body) ?: return null
        if (root.int("code") != 0) return null
        val data = root["data"] as? JsonObject ?: return null
        if (data.text("format")?.equals("flac", ignoreCase = true) != true) return null
        if (data.text("songid") != songId) return null
        val url = data.text("url") ?: return null
        return url.takeIf { isAllowedKuwoStreamUrl(it) }
    }

    fun isAllowedArcodStreamUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        val path = STREAM_PATHS[host] ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true &&
            uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            uri.rawPath == path &&
            !uri.rawQuery.isNullOrBlank() &&
            uri.rawFragment == null
    }

    fun isAllowedKuwoStreamUrl(raw: String): Boolean {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return uri.scheme?.equals("https", ignoreCase = true) == true &&
            uri.rawUserInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            (host == "kuwo.cn" || host.endsWith(".kuwo.cn")) &&
            !uri.rawPath.isNullOrBlank() &&
            uri.rawFragment == null
    }

    /**
     * Orders rows best-match first and drops anything that cannot be the same
     * recording. A wrong master is worse than falling back to YouTube's stream,
     * so version markers, a conflicting lead artist and a runtime outside the
     * tolerance are rejections rather than score deductions.
     */
    fun rank(
        candidates: List<LosslessCandidate>,
        title: String?,
        artist: String?,
        durationSeconds: Int,
    ): List<LosslessCandidate> {
        val wantedTitle = title?.takeIf { it.isNotBlank() } ?: return emptyList()
        val wantedCore = coreTitle(wantedTitle)
        if (wantedCore.isEmpty()) return emptyList()
        val wantedMarkers = versionMarkers(wantedTitle)
        val wantedArtist = artist.orEmpty()
        return candidates
            .asSequence()
            .mapNotNull { candidate ->
                val scored =
                    scoreCandidate(candidate, wantedCore, wantedMarkers, wantedArtist, durationSeconds)
                        ?: return@mapNotNull null
                candidate to scored
            }
            .sortedWith(
                compareByDescending<Pair<LosslessCandidate, CandidateScore>> { it.second.total }
                    .thenBy { it.second.durationDelta },
            )
            .map { it.first }
            .distinctBy { it.provider to it.id }
            .toList()
    }

    private fun scoreCandidate(
        candidate: LosslessCandidate,
        wantedCore: String,
        wantedMarkers: Set<String>,
        wantedArtist: String,
        wantedDuration: Int,
    ): CandidateScore? {
        val foundCore = coreTitle(candidate.title)
        val titlePoints = titleScore(wantedCore, foundCore) ?: return null
        val foundMarkers = versionMarkers(candidate.title) + markersInText(candidate.version)
        if ((wantedMarkers - REMASTER_MARKER) != (foundMarkers - REMASTER_MARKER)) return null
        val artistPoints = artistScore(wantedArtist, candidate.artist) ?: return null
        val duration = durationScore(candidate.durationSeconds, wantedDuration) ?: return null
        val total = titlePoints + artistPoints + duration.points
        if (total < MIN_MATCH_SCORE) return null
        return CandidateScore(total, duration.delta)
    }

    private fun titleScore(wanted: String, found: String): Int? {
        if (wanted.isEmpty() || found.isEmpty()) return null
        if (wanted == found) return 100
        val shorter = minOf(wanted.length, found.length)
        val longer = maxOf(wanted.length, found.length)
        if (shorter < 2 || longer > shorter * 2 + 8) return null
        return if (wanted.contains(found) || found.contains(wanted)) 60 else null
    }

    private fun artistScore(wantedRaw: String, foundRaw: String): Int? {
        val wanted = artistTokens(wantedRaw)
        val found = artistTokens(foundRaw)
        if (wanted.isEmpty()) return 0
        // A row that names no artist cannot confirm it is the same recording.
        if (found.isEmpty()) return null
        if (sameName(wanted.first(), found.first())) return 40
        val overlaps = wanted.any { left -> found.any { right -> sameName(left, right) } }
        return if (overlaps) 25 else null
    }

    private fun durationScore(foundSeconds: Int, wantedSeconds: Int): DurationScore? {
        if (foundSeconds <= 0 || wantedSeconds <= 0) return DurationScore(0, Int.MAX_VALUE)
        val delta = abs(foundSeconds - wantedSeconds)
        val tolerance = max(MIN_DURATION_DELTA_SECONDS, (wantedSeconds * DURATION_TOLERANCE_RATIO).roundToInt())
        if (delta > tolerance) return null
        val points =
            when {
                delta <= 2 -> 35
                delta <= 5 -> 28
                delta <= 10 -> 18
                else -> 8
            }
        return DurationScore(points, delta)
    }

    private fun coreTitle(raw: String): String {
        val decoded = decodeEntities(raw)
        val outside = bracketGroup.replace(decoded, " ")
        val withoutFeature = featuringTail.replace(outside, " ")
        val withoutVersion = stripDashVersion(withoutFeature)
        return normalize(withoutVersion).ifEmpty { normalize(decoded) }
    }

    private fun stripDashVersion(text: String): String {
        val match = dashTail.find(text) ?: return text
        val tail = match.groupValues[1]
        return if (markersInText(tail).isNotEmpty() || noiseTail.containsMatchIn(tail)) {
            text.substring(0, match.range.first)
        } else {
            text
        }
    }

    private fun versionMarkers(raw: String): Set<String> {
        val text = decodeEntities(raw)
        val segments = buildList {
            bracketGroup.findAll(text).forEach { add(it.groupValues[1]) }
            dashTail.find(text)?.let { add(it.groupValues[1]) }
        }
        return markersInText(segments.joinToString(" "))
    }

    private fun markersInText(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val found = LinkedHashSet<String>()
        MARKER_PATTERNS.forEach { (name, pattern) ->
            if (pattern.containsMatchIn(text)) found += name
        }
        if (remasterPattern.containsMatchIn(text)) found += REMASTER_MARKER
        return found
    }

    private fun artistTokens(raw: String?): List<String> =
        decodeEntities(raw.orEmpty())
            .split(artistSplit)
            .map { normalize(it) }
            .filter { it.isNotEmpty() }
            .distinct()

    private fun sameName(left: String, right: String): Boolean {
        if (left == right) return true
        val shorter = minOf(left.length, right.length)
        val minimum = if (left.any { it.code > 0x7F } || right.any { it.code > 0x7F }) 2 else 3
        return shorter >= minimum && (left.contains(right) || right.contains(left))
    }

    private fun normalize(value: String): String {
        val lowered = value.lowercase(Locale.ROOT)
        val out = StringBuilder(lowered.length)
        for (ch in lowered) {
            when {
                ch == '&' -> out.append(" and ")
                ch.isLetterOrDigit() -> out.append(ch)
                ch == '\'' || ch == '’' || ch == '`' -> Unit
                else -> out.append(' ')
            }
        }
        return whitespace.replace(out, " ").trim()
    }

    private fun collapse(value: String): String = whitespace.replace(value, " ").trim()

    private fun decodeEntities(value: String): String =
        entityRef.replace(value) { match ->
            val body = match.groupValues[1]
            val codePoint =
                when {
                    body.startsWith("#x", ignoreCase = true) -> body.drop(2).toIntOrNull(16)
                    body.startsWith("#") -> body.drop(1).toIntOrNull()
                    else -> null
                }
            if (codePoint != null) {
                if (Character.isValidCodePoint(codePoint)) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            } else {
                NAMED_ENTITIES[body.lowercase(Locale.ROOT)] ?: match.value
            }
        }

    private fun cleanText(value: String?): String? =
        value?.let { collapse(decodeEntities(it)) }?.takeIf { it.isNotEmpty() }

    private fun isNumericId(value: String): Boolean = numericId.matches(value)

    private fun parseObject(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    private fun JsonObject.text(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        }

    private fun JsonObject.int(vararg keys: String): Int? =
        keys.firstNotNullOfOrNull { key ->
            val raw = (this[key] as? JsonPrimitive)?.contentOrNull?.trim() ?: return@firstNotNullOfOrNull null
            raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt()
        }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

    private fun JsonObject.flacBitrate(): Int? {
        val raw = this["minfo"] ?: return null
        val levels: JsonArray =
            when (raw) {
                is JsonArray -> raw
                is JsonPrimitive -> {
                    val text = raw.contentOrNull ?: return null
                    runCatching { json.parseToJsonElement(text) as? JsonArray }.getOrNull() ?: return null
                }
                else -> return null
            }
        return levels
            .mapNotNull { element ->
                val entry = element as? JsonObject ?: return@mapNotNull null
                if (entry.text("format")?.equals("flac", ignoreCase = true) != true) return@mapNotNull null
                entry.int("bitrate")?.takeIf { it in 700..20_000 }
            }
            .maxOrNull()
    }
}

/**
 * Automatic lossless lookup used when no endpoint or override is configured.
 *
 * Arcod (Qobuz) and Kuwo are asked in parallel, each with its own deadline, and
 * the first verified master wins. Arcod asks for the best master it has —
 * quality 27 yields 24-bit when the label supplies one and falls back to CD
 * quality otherwise — then quality 6 as a second try. Kuwo through the
 * flac.music.hi.cn resolver covers tracks Arcod lacks, and its fast answer can
 * win while Arcod's search is still streaming. Every candidate stream is
 * verified with an 8 KB range probe before it is handed to Media3: the probe
 * must start with `fLaC`, carry a valid STREAMINFO block and agree with the
 * row's duration.
 */
internal object BuiltInLossless {
    const val DISPLAY_NAME = "Arcod + Kuwo"

    private const val TAG = "BuiltInLossless"
    private const val ARCOD_BASE = "https://arcod.xyz"
    private const val KUWO_ENDPOINT = "https://flac.music.hi.cn/ajax.php"
    private const val KUWO_PLATFORM = "kuwo"
    private const val KUWO_PAGE_SIZE = 20
    private const val PROBE_BYTES = 8_192
    private const val MAX_CANDIDATES_PER_PROVIDER = 2
    private const val PROVIDER_BUDGET_NS = 10_000_000_000L
    private const val ARCOD_EXPIRY_SECONDS = 300
    private const val KUWO_EXPIRY_SECONDS = 1_800
    private const val KUWO_COOLDOWN_MS = 3 * 60 * 1_000L
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/124.0.0.0 Mobile Safari/537.36"

    private val ARCOD_QUALITIES = intArrayOf(27, 6)

    private val ARCOD_HEADERS =
        mapOf(
            "Accept" to "application/json",
            "User-Agent" to USER_AGENT,
        )

    private val KUWO_HEADERS =
        mapOf(
            "Accept" to "application/json",
            "Origin" to "https://flac.music.hi.cn",
            "Referer" to "https://flac.music.hi.cn/",
            "User-Agent" to USER_AGENT,
        )

    private val client =
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()

    /**
     * Lookups run off the playback thread. Cached pools reuse idle threads and
     * let the losing catalogue's call be cancelled as soon as a master arrives.
     */
    private val lookupPool =
        Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "lossless-lookup").apply { isDaemon = true }
        }

    /** Tracks the in-flight calls of one catalogue so a win can cancel the loser. */
    private class CallTracker {
        private val lock = Any()
        private val calls = ArrayList<Call>(2)
        private var cancelled = false

        fun register(call: Call): Call? =
            synchronized(lock) {
                if (cancelled) {
                    null
                } else {
                    calls.add(call)
                    call
                }
            }

        fun unregister(call: Call) {
            synchronized(lock) { calls.remove(call) }
        }

        fun cancel() {
            val active =
                synchronized(lock) {
                    cancelled = true
                    calls.toList().also { calls.clear() }
                }
            active.forEach { it.cancel() }
        }
    }

    /** Set after Kuwo refuses a request so a rate limit is not hammered per track. */
    @Volatile
    private var kuwoCooldownUntilMs: Long = 0L

    private sealed interface TextOutcome {
        data class Success(val body: String) : TextOutcome

        data class HttpError(val code: Int) : TextOutcome

        data class Failure(val reason: String) : TextOutcome
    }

    private data class FlacProbe(
        val info: FlacStreamInfo?,
        val contentLength: Long,
        val failure: String,
    )

    fun resolve(title: String?, artist: String?, durationSeconds: Int): BuiltInResult {
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isEmpty()) return BuiltInResult(null, "The track has no title to match")
        val query = LosslessQuery(cleanTitle, artist?.trim().orEmpty(), durationSeconds.coerceAtLeast(0))
        // Both catalogues are asked at once, each with its own budget, and the
        // first verified master wins. Arcod's search response can trickle in for
        // well over ten seconds; waiting for it before trying Kuwo used to starve
        // the fast provider and let the whole lookup time out.
        val deadlineNanos = System.nanoTime() + PROVIDER_BUDGET_NS
        val arcodCalls = CallTracker()
        val kuwoCalls = CallTracker()
        val completion = ExecutorCompletionService<Pair<BuiltInProvider, BuiltInResult?>>(lookupPool)
        val arcodTask =
            completion.submit(
                Callable {
                    BuiltInProvider.ARCOD to
                        runProvider(BuiltInProvider.ARCOD) {
                            resolveArcod(query, deadlineNanos, arcodCalls)
                        }
                },
            )
        val kuwoTask =
            completion.submit(
                Callable {
                    BuiltInProvider.KUWO to
                        runProvider(BuiltInProvider.KUWO) {
                            resolveKuwo(query, deadlineNanos, kuwoCalls)
                        }
                },
            )

        val failures = ArrayList<String>(2)
        try {
            repeat(2) {
                val (provider, result) =
                    try {
                        completion.take().get()
                    } catch (error: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return BuiltInResult(null, "lookup was interrupted")
                    } catch (error: Exception) {
                        Timber.tag(TAG).w(error, "Built-in lossless lookup failed")
                        null to null
                    }
                if (result?.stream != null) return result
                if (provider != null) {
                    failures += "${provider.label}: ${result?.failure?.takeIf { it.isNotBlank() } ?: "failed"}"
                }
            }
            return BuiltInResult(null, failures.joinToString("; "))
        } finally {
            arcodCalls.cancel()
            kuwoCalls.cancel()
            arcodTask.cancel(true)
            kuwoTask.cancel(true)
        }
    }

    private inline fun runProvider(
        provider: BuiltInProvider,
        block: () -> BuiltInResult,
    ): BuiltInResult? =
        try {
            block()
        } catch (error: Exception) {
            Timber.tag(TAG).w(error, "%s lossless lookup failed", provider.label)
            null
        }

    private fun resolveArcod(
        query: LosslessQuery,
        deadlineNanos: Long,
        calls: CallTracker,
    ): BuiltInResult {
        val keywords = searchKeywords(query.title, query.artist)
        if (keywords.isEmpty()) return BuiltInResult(null, "no searchable title")

        var ranked: List<LosslessCandidate> = emptyList()
        var failure = "no match"
        for (keyword in keywords) {
            if (!hasTime(deadlineNanos)) return BuiltInResult(null, "timed out")
            val searchUrl = "$ARCOD_BASE/api/get-music?q=${encodeQuery(keyword)}&offset=0&source=qobuz"
            val request = Request.Builder().url(searchUrl).withHeaders(ARCOD_HEADERS).get().build()
            when (val outcome = fetchText(request, deadlineNanos, calls)) {
                is TextOutcome.Success -> {
                    val parsed = LosslessMatch.parseArcodSearch(outcome.body)
                    if (parsed == null) {
                        failure = "malformed search response"
                    } else if (parsed.isNotEmpty()) {
                        val matches = LosslessMatch.rank(parsed, query.title, query.artist, query.durationSeconds)
                        if (matches.isNotEmpty()) {
                            ranked = matches
                            break
                        }
                        failure = "no matching track"
                    } else {
                        failure = "no match"
                    }
                }
                is TextOutcome.HttpError -> {
                    failure = "search answered ${outcome.code}"
                    if (outcome.code == 403 || outcome.code == 429) return BuiltInResult(null, failure)
                }
                is TextOutcome.Failure -> return BuiltInResult(null, outcome.reason)
            }
        }
        if (ranked.isEmpty()) return BuiltInResult(null, failure)

        failure = "stream could not be verified"
        for (candidate in ranked.take(MAX_CANDIDATES_PER_PROVIDER)) {
            for (quality in ARCOD_QUALITIES) {
                if (!hasTime(deadlineNanos)) return BuiltInResult(null, "timed out")
                val streamUrl = "$ARCOD_BASE/api/player/stream/${candidate.id}?quality=$quality"
                val request = Request.Builder().url(streamUrl).withHeaders(ARCOD_HEADERS).get().build()
                val rawUrl =
                    (when (val outcome = fetchText(request, deadlineNanos, calls)) {
                        is TextOutcome.Success -> LosslessMatch.parseArcodStreamUrl(outcome.body)
                        is TextOutcome.HttpError -> {
                            failure = "stream answered ${outcome.code}"
                            if (outcome.code == 403 || outcome.code == 429) {
                                return BuiltInResult(null, failure)
                            }
                            null
                        }
                        is TextOutcome.Failure -> return BuiltInResult(null, outcome.reason)
                    }) ?: continue
                val probe = probeFlac(rawUrl, deadlineNanos, candidate.durationSeconds, calls)
                val info = probe.info
                if (info != null) {
                    return BuiltInResult(
                        streamOf(
                            url = rawUrl,
                            info = info,
                            contentLength = probe.contentLength,
                            fallbackDurationSeconds = candidate.durationSeconds,
                            expiresInSeconds = ARCOD_EXPIRY_SECONDS,
                            provider = BuiltInProvider.ARCOD,
                        ),
                    )
                }
                failure = probe.failure.ifBlank { "stream could not be verified" }
            }
        }
        return BuiltInResult(null, failure)
    }

    private fun resolveKuwo(
        query: LosslessQuery,
        deadlineNanos: Long,
        calls: CallTracker,
    ): BuiltInResult {
        if (System.currentTimeMillis() < kuwoCooldownUntilMs) {
            return BuiltInResult(null, "cooling down after a rate limit")
        }
        val keywords = searchKeywords(query.title, query.artist)
        if (keywords.isEmpty()) return BuiltInResult(null, "no searchable title")

        var ranked: List<LosslessCandidate> = emptyList()
        var failure = "no match"
        for (keyword in keywords) {
            if (!hasTime(deadlineNanos)) return BuiltInResult(null, "timed out")
            val form =
                FormBody.Builder()
                    .add("platform", KUWO_PLATFORM)
                    .add("keyword", keyword)
                    .add("page", "1")
                    .add("size", KUWO_PAGE_SIZE.toString())
                    .build()
            val request =
                Request.Builder()
                    .url("$KUWO_ENDPOINT?act=search")
                    .withHeaders(KUWO_HEADERS)
                    .post(form)
                    .build()
            when (val outcome = fetchText(request, deadlineNanos, calls)) {
                is TextOutcome.Success -> {
                    val rows = LosslessMatch.parseKuwoSearch(outcome.body)
                    if (rows == null) {
                        kuwoCooldownUntilMs = System.currentTimeMillis() + KUWO_COOLDOWN_MS
                        return BuiltInResult(null, "search was refused")
                    }
                    if (rows.isNotEmpty()) {
                        val matches = LosslessMatch.rank(rows, query.title, query.artist, query.durationSeconds)
                        if (matches.isNotEmpty()) {
                            ranked = matches
                            break
                        }
                        failure = "no matching track"
                    } else {
                        failure = "no match"
                    }
                }
                is TextOutcome.HttpError -> {
                    failure = "search answered ${outcome.code}"
                    if (outcome.code == 403 || outcome.code == 429) {
                        kuwoCooldownUntilMs = System.currentTimeMillis() + KUWO_COOLDOWN_MS
                        return BuiltInResult(null, failure)
                    }
                }
                is TextOutcome.Failure -> return BuiltInResult(null, outcome.reason)
            }
        }
        if (ranked.isEmpty()) return BuiltInResult(null, failure)

        failure = "stream could not be verified"
        for (candidate in ranked.take(MAX_CANDIDATES_PER_PROVIDER)) {
            if (!hasTime(deadlineNanos)) return BuiltInResult(null, "timed out")
            val form =
                FormBody.Builder()
                    .add("platform", KUWO_PLATFORM)
                    .add("songid", candidate.id)
                    .add("format", "flac")
                    .add("bitrate", candidate.kuwoBitrate)
                    .add("time", candidate.kuwoTime)
                    .add("sign", candidate.kuwoSign)
                    .build()
            val request =
                Request.Builder()
                    .url("$KUWO_ENDPOINT?act=getUrl")
                    .withHeaders(KUWO_HEADERS)
                    .post(form)
                    .build()
            val rawUrl =
                (when (val outcome = fetchText(request, deadlineNanos, calls)) {
                    is TextOutcome.Success -> LosslessMatch.parseKuwoStreamUrl(outcome.body, candidate.id)
                    is TextOutcome.HttpError -> {
                        failure = "stream answered ${outcome.code}"
                        if (outcome.code == 403 || outcome.code == 429) {
                            kuwoCooldownUntilMs = System.currentTimeMillis() + KUWO_COOLDOWN_MS
                            return BuiltInResult(null, failure)
                        }
                        null
                    }
                    is TextOutcome.Failure -> return BuiltInResult(null, outcome.reason)
                })
            if (rawUrl == null) {
                failure = "stream URL was not available"
                continue
            }
            val probe = probeFlac(rawUrl, deadlineNanos, candidate.durationSeconds, calls)
            val info = probe.info
            if (info != null) {
                return BuiltInResult(
                    streamOf(
                        url = rawUrl,
                        info = info,
                        contentLength = probe.contentLength,
                        fallbackDurationSeconds = candidate.durationSeconds,
                        expiresInSeconds = KUWO_EXPIRY_SECONDS,
                        provider = BuiltInProvider.KUWO,
                    ),
                )
            }
            failure = probe.failure.ifBlank { "stream could not be verified" }
        }
        return BuiltInResult(null, failure)
    }

    private fun searchKeywords(title: String, artist: String): List<String> {
        val cleanTitle = LosslessMatch.searchTitle(title)
        if (cleanTitle.isEmpty()) return emptyList()
        val primary = LosslessMatch.primaryArtist(artist)
        return buildList {
            add(if (primary.isNotEmpty()) "$cleanTitle $primary" else cleanTitle)
            if (primary.isNotEmpty()) add(cleanTitle)
        }.distinct()
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun Request.Builder.withHeaders(headers: Map<String, String>): Request.Builder =
        apply {
            headers.forEach { (name, value) -> header(name, value) }
        }

    private fun hasTime(deadlineNanos: Long): Boolean = System.nanoTime() - deadlineNanos < 0L

    private fun callFor(request: Request, deadlineNanos: Long, calls: CallTracker): Call? {
        if (!hasTime(deadlineNanos)) return null
        val remainingMs =
            TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()).coerceAtLeast(1L)
        val call =
            client.newBuilder()
                .callTimeout(remainingMs, TimeUnit.MILLISECONDS)
                .build()
                .newCall(request)
        return calls.register(call)
    }

    private fun fetchText(request: Request, deadlineNanos: Long, calls: CallTracker): TextOutcome {
        if (!hasTime(deadlineNanos)) return TextOutcome.Failure("timed out")
        val call = callFor(request, deadlineNanos, calls) ?: return TextOutcome.Failure("timed out")
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) return TextOutcome.HttpError(response.code)
                TextOutcome.Success(response.body?.string().orEmpty())
            }
        } catch (error: InterruptedIOException) {
            TextOutcome.Failure("timed out")
        } catch (error: IOException) {
            TextOutcome.Failure("could not be reached")
        } finally {
            calls.unregister(call)
        }
    }

    private fun probeFlac(
        url: String,
        deadlineNanos: Long,
        expectedDurationSeconds: Int,
        calls: CallTracker,
    ): FlacProbe {
        if (!hasTime(deadlineNanos)) return FlacProbe(null, 0L, "timed out")
        val request =
            Request.Builder()
                .url(url)
                .header("Range", "bytes=0-${PROBE_BYTES - 1}")
                .header("Accept-Encoding", "identity")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
        val call = callFor(request, deadlineNanos, calls) ?: return FlacProbe(null, 0L, "timed out")
        return try {
            call.execute().use { response ->
                if (response.code != 200 && response.code != 206) {
                    return FlacProbe(null, 0L, "stream answered ${response.code}")
                }
                val body = response.body ?: return FlacProbe(null, 0L, "empty stream")
                val bytes = readPrefix(body.byteStream(), PROBE_BYTES)
                val info = FlacStreamInfo.parse(bytes) ?: return FlacProbe(null, 0L, "stream was not FLAC")
                if (!info.durationMatches(expectedDurationSeconds)) {
                    return FlacProbe(null, 0L, "stream duration did not match")
                }
                FlacProbe(info, totalLengthOf(response), "")
            }
        } catch (error: InterruptedIOException) {
            FlacProbe(null, 0L, "timed out")
        } catch (error: IOException) {
            FlacProbe(null, 0L, "could not be reached")
        } finally {
            calls.unregister(call)
        }
    }

    private fun readPrefix(stream: InputStream, limit: Int): ByteArray {
        val bytes = ByteArray(limit)
        var count = 0
        stream.use { input ->
            while (count < limit) {
                val read = input.read(bytes, count, limit - count)
                if (read == -1) break
                count += read
            }
        }
        return if (count == limit) bytes else bytes.copyOf(count)
    }

    private fun totalLengthOf(response: Response): Long {
        response.header("Content-Range")
            ?.substringAfterLast('/', "")
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
            ?.let { return it }
        return response.body?.contentLength()?.takeIf { it > 0L } ?: 0L
    }

    private fun streamOf(
        url: String,
        info: FlacStreamInfo,
        contentLength: Long,
        fallbackDurationSeconds: Int,
        expiresInSeconds: Int,
        provider: BuiltInProvider,
    ): LosslessStream {
        val duration = info.durationSeconds.takeIf { it > 0.0 } ?: fallbackDurationSeconds.toDouble()
        val bitrate =
            if (contentLength > 0L && duration > 0.0) {
                ((contentLength * 8.0) / duration).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            } else {
                0
            }
        return LosslessStream(
            url = url,
            codec = "FLAC",
            bitDepth = info.bitDepth,
            sampleRateHz = info.sampleRateHz,
            bitrate = bitrate,
            expiresInSeconds = expiresInSeconds,
            provider = provider.label,
        )
    }
}
