package com.jay.glossy.lyrics

import com.jay.glossy.constants.EnableLimusicKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.get
import kotlinx.coroutines.CancellationException

object LimusicLyricsProvider : LyricsProvider {
    override val name = "Limusic"

    override fun isEnabled(): Boolean = GlossyDataStore.dataStore[EnableLimusicKey] ?: true

    override fun getSupportedLanguageCodes(): List<String> =
        listOf("zh", "en", "ja", "ko", "th", "vi", "id", "tl", "ms", "ru", "fr", "de", "es", "it", "pt")

    override fun getLanguageNames(): Map<String, String> =
        mapOf(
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

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        try {
            val lyrics = SharedLyricsEngine.limusic.getLyrics(videoId = id, title = title, artist = artist, isVideoContext = false)
                ?: throw IllegalStateException("Lyrics unavailable")
            Result.success(lyrics)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
}
