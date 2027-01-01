package com.jay.glossy.lyrics

import com.jay.glossy.constants.EnableMegalobizKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.get
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter

object MegalobizLyricsProvider : LyricsProvider {
    override val name: String = "Megalobiz"

    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"

    private val client get() = SharedLyricsEngine.httpClient

    override fun isEnabled(): Boolean = GlossyDataStore.dataStore[EnableMegalobizKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = runCatching {
        val query = "$artist $title".trim()
        val encodedQuery = query.encodeURLParameter()
        val searchUrl = "https://www.megalobiz.com/searchall?qry=$encodedQuery"

        val searchResponse = client.get(searchUrl) {
            header("User-Agent", USER_AGENT)
        }
        if (searchResponse.status.value !in 200..299) {
            throw Exception("Lyrics not found on Megalobiz")
        }
        val searchHtml = searchResponse.bodyAsText()

        val lrcPathRegex = Regex("""href=["'](/lrc/maker/download/[^"']+)["']""")
        val match = lrcPathRegex.find(searchHtml)
            ?: throw Exception("Lyrics not found on Megalobiz")
        val lrcUrl = "https://www.megalobiz.com" + match.groupValues[1]

        val lrcResponse = client.get(lrcUrl) {
            header("User-Agent", USER_AGENT)
        }
        if (lrcResponse.status.value !in 200..299) {
            throw Exception("Lyrics not found on Megalobiz")
        }
        val detailHtml = lrcResponse.bodyAsText()

        val lrcSpanRegex = Regex("""id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
        val rawLrcText = lrcSpanRegex.find(detailHtml)?.groupValues?.get(1) ?: detailHtml

        val cleanedText = rawLrcText
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
            .replace("<br>", "\n")
            .replace("<br/>", "\n")
            .replace("<br />", "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .trim()

        // If it has basic LRC timestamps, return it
        if (cleanedText.contains(Regex("""\[\d{2}:\d{2}\.\d{2,3}]"""))) {
            cleanedText
        } else {
            throw Exception("Lyrics not found on Megalobiz")
        }
    }

    override fun getSupportedLanguageCodes(): List<String> {
        return listOf("zh", "en", "ja", "ko", "th", "vi", "id", "tl", "ms", "ru", "fr", "de", "es", "it", "pt", "ar")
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
            "ar" to "Arabic",
        )
    }
}
