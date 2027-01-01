/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import com.jay.glossy.constants.EnableBetterLyricsKey
import com.jay.glossy.settings.GlossyDataStore
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.get

object BetterLyricsProvider : LyricsProvider {
    override val name = "BetterLyrics"

    override fun isEnabled(): Boolean =
        GlossyDataStore.dataStore[EnableBetterLyricsKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        runCatching {
            SharedLyricsEngine.betterLyrics.getLyrics(
                title = title,
                artist = artist,
                duration = duration.takeIf { it > 0 }?.let { it * 1_000L },
                album = album,
            ) ?: throw IllegalStateException("Lyrics unavailable")
        }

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
}
