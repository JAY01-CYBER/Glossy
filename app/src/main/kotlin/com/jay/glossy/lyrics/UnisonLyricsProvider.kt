package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.unison.Unison
import com.jay.glossy.constants.EnableUnisonKey
import com.jay.glossy.utils.dataStore
import com.jay.glossy.utils.get

object UnisonLyricsProvider : LyricsProvider {
    override val name = "Unison"

    override fun isEnabled(context: Context): Boolean =
        context.dataStore[EnableUnisonKey] ?: true

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = Unison.getLyrics(
        title = title,
        artist = artist,
        duration = duration,
        album = album,
        videoId = id.takeIf { it.isNotBlank() },
    )

    override suspend fun getAllLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        Unison.getAllLyrics(
            title = title,
            artist = artist,
            duration = duration,
            album = album,
            videoId = id.takeIf { it.isNotBlank() },
            callback = callback,
        )
    }

    override fun getSupportedLanguageCodes(): List<String> {
        return listOf("en", "es", "fr", "de", "it", "pt", "ru", "ja", "ko", "zh", "ar", "hi", "bn", "ta", "te", "kn", "ml", "gu", "pa", "ur", "fa", "tr", "vi", "th", "id", "tl", "ms", "pl", "nl", "sv", "uk", "am", "sw")
    }

    override fun getLanguageNames(): Map<String, String> {
        return mapOf(
            "en" to "English",
            "es" to "Spanish",
            "fr" to "French",
            "de" to "German",
            "it" to "Italian",
            "pt" to "Portuguese",
            "ru" to "Russian",
            "ja" to "Japanese",
            "ko" to "Korean",
            "zh" to "Chinese (Simplified)",
            "ar" to "Arabic",
            "hi" to "Hindi",
            "bn" to "Bengali",
            "ta" to "Tamil",
            "te" to "Telugu",
            "kn" to "Kannada",
            "ml" to "Malayalam",
            "gu" to "Gujarati",
            "pa" to "Punjabi",
            "ur" to "Urdu",
            "fa" to "Persian",
            "tr" to "Turkish",
            "vi" to "Vietnamese",
            "th" to "Thai",
            "id" to "Indonesian",
            "tl" to "Tagalog",
            "ms" to "Malay",
            "pl" to "Polish",
            "nl" to "Dutch",
            "sv" to "Swedish",
            "uk" to "Ukrainian",
            "am" to "Amharic",
            "sw" to "Swahili",
        )
    }
}
