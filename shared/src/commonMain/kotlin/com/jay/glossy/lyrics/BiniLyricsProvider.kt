package com.jay.glossy.lyrics

import com.jay.glossy.constants.EnableBiniLyricsKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.get
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.floor

object BiniLyricsProvider : LyricsProvider {

    override val name = "BiniLyrics"

    private const val BASE_URL = "https://lyrics-api.binimum.org"

    private val client get() = SharedLyricsEngine.httpClient

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun isEnabled(): Boolean =
        GlossyDataStore.dataStore[EnableBiniLyricsKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> {
        return try {
            val response = client.get("$BASE_URL/getLyrics") {
                parameter("track", title)
                parameter("artist", artist)
            }
            if (response.status != HttpStatusCode.OK) {
                return Result.failure(Exception("Bini Lyrics API returned ${response.status.value}"))
            }

            val body = response.bodyAsText()
            val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
            if (results == null || results.isEmpty()) {
                return Result.failure(Exception("Bini Lyrics: no results found"))
            }

            // Get the first result's TTML url
            val firstResult = results.first().jsonObject
            val lyricsUrl = firstResult["lyricsUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return Result.failure(Exception("Bini Lyrics: no lyricsUrl in result"))

            // Fetch the TTML
            val ttmlRes = client.get(lyricsUrl)
            if (ttmlRes.status.value !in 200..299) {
                return Result.failure(Exception("Failed to fetch TTML"))
            }

            val ttmlBody = ttmlRes.bodyAsText()
            val lrc = ttmlToLrc(ttmlBody)
            if (lrc.isNotBlank()) {
                Result.success(lrc)
            } else {
                Result.failure(Exception("Failed to parse TTML or empty lyrics"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ──────────────────────────────────────────────────────────────────────
    // Parsing Logic
    // ──────────────────────────────────────────────────────────────────────

    private val pRegex = """<p\s+begin="([\d.]+)"[^>]*>(.*?)</p>""".toRegex(RegexOption.DOT_MATCHES_ALL)
    private val spanRegex = """<span\s+begin="([\d.]+)"[^>]*>(.*?)</span>""".toRegex(RegexOption.DOT_MATCHES_ALL)

    /**
     * Parse Apple Music TTML format and convert to standard LRC or RichSync LRC
     */
    private fun ttmlToLrc(ttml: String): String {
        val lrcBuilder = StringBuilder()

        for (pMatch in pRegex.findAll(ttml)) {
            val pBeginSec = pMatch.groupValues[1].toFloatOrNull() ?: continue
            val innerHtml = pMatch.groupValues[2]

            // Apple Music v2: check for Background Vocals (Uh-huh)
            val rawTextForCheck = innerHtml.replace(Regex("<[^>]*>"), "").trim()
            val isBackground = rawTextForCheck.startsWith("(") && rawTextForCheck.endsWith(")")
            val agentLabel = if (isBackground) "v2: " else ""

            val mainTime = formatLrcTime(pBeginSec)
            lrcBuilder.append("[$mainTime]")
            if (agentLabel.isNotEmpty()) {
                lrcBuilder.append(agentLabel)
            }

            val spanMatches = spanRegex.findAll(innerHtml).toList()
            if (spanMatches.isNotEmpty()) {
                for (spanMatch in spanMatches) {
                    val spanBeginSec = spanMatch.groupValues[1].toFloatOrNull() ?: continue
                    var word = spanMatch.groupValues[2].replace(Regex("<[^>]*>"), "").trim()

                    if (isBackground) {
                        word = word.replace("(", "").replace(")", "")
                    }

                    if (word.isNotEmpty()) {
                        val spanTime = formatLrcTime(spanBeginSec)
                        lrcBuilder.append("<$spanTime>$word ")
                    }
                }
            } else {
                // Unsynced spans or just plain text inside <p>
                var plainText = innerHtml.replace(Regex("<[^>]*>"), "").trim()
                if (isBackground) {
                    plainText = plainText.removeSurrounding("(", ")")
                }
                lrcBuilder.append(plainText)
            }
            lrcBuilder.append("\n")
        }

        return lrcBuilder.toString().trimEnd()
    }

    private fun formatLrcTime(sec: Float): String {
        val mm = (sec / 60).toInt()
        val ss = sec % 60
        val centis = floor(ss * 100.0 + 0.5).toInt()
        val ssText = (centis / 100).toString().padStart(2, '0') + "." + (centis % 100).toString().padStart(2, '0')
        return mm.toString().padStart(2, '0') + ":" + ssText
    }

    override fun getSupportedLanguageCodes(): List<String> {
        return listOf("zh", "en", "ja", "ko", "th", "vi", "id", "tl", "ms", "ru", "fr", "de", "es", "it", "pt")
    }

    override fun getLanguageNames(): Map<String, String> {
        return mapOf(
            "zh" to "Chinese (Simplified)",
            "en" to "English",
            "ja" to "Japanese",
            "ko" to "Korean",
            "th" to "Thai",
            "vi" to "Vietnamese",
            "id" to "Indonesian",
            "tl" to "Tagalog",
            "ms" to "Malay",
            "ru" to "Russian",
            "fr" to "French",
            "de" to "German",
            "es" to "Spanish",
            "it" to "Italian",
            "pt" to "Portuguese",
        )
    }
}
