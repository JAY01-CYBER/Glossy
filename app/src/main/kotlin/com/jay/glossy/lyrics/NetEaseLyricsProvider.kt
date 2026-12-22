package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.constants.EnableNetEaseKey
import com.jay.glossy.netease.NetEase
import com.jay.glossy.utils.dataStore
import com.jay.glossy.utils.get

object NetEaseLyricsProvider : LyricsProvider {
    override val name: String = "NetEase"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableNetEaseKey] ?: true

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = NetEase.getLyrics(title = title, artist = artist, duration = duration)

    override suspend fun getAllLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        NetEase.getAllLyrics(title = title, artist = artist, duration = duration, callback = callback)
    }

    override fun getSupportedLanguageCodes(): List<String> {
        return listOf("zh", "en", "ja", "ko", "fr", "de", "es", "it", "pt", "ru", "th", "vi", "id", "tl", "ms")
    }

    override fun getLanguageNames(): Map<String, String> {
        return mapOf(
            "zh" to "Chinese (Simplified)",
            "en" to "English",
            "ja" to "Japanese",
            "ko" to "Korean",
            "fr" to "French",
            "de" to "German",
            "es" to "Spanish",
            "it" to "Italian",
            "pt" to "Portuguese",
            "ru" to "Russian",
            "th" to "Thai",
            "vi" to "Vietnamese",
            "id" to "Indonesian",
            "tl" to "Tagalog",
            "ms" to "Malay",
        )
    }
}
