package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.constants.LyricsYoutubeMusicEnabledKey
import com.jay.glossy.utils.dataStore
import com.jay.glossy.utils.get
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.shared.youtube.SharedInnerTubeEngine
import com.metrolist.innertube.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object YouTubeLyricsProvider : LyricsProvider {
    override val name = "YouTube Music"

    override fun isEnabled(context: Context): Boolean = context.dataStore[LyricsYoutubeMusicEnabledKey] ?: true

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
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                SharedInnerTubeEngine.syncSession(
                    cookie = YouTube.cookie,
                    visitorData = YouTube.visitorData,
                    dataSyncId = YouTube.dataSyncId,
                    gl = YouTube.locale.gl,
                    hl = YouTube.locale.hl,
                )
                val lyrics = SharedLyricsEngine.youtube.getLyrics(id)
                    ?: throw IllegalStateException("Lyrics unavailable")
                Result.success(lyrics)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
