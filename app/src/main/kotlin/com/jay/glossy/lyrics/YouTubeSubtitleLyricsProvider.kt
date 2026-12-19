/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import com.jay.glossy.R

import android.content.Context
import com.metrolist.innertube.YouTube

object YouTubeSubtitleLyricsProvider : LyricsProvider {
    override val name = "YouTube Subtitle"

    override fun isEnabled(context: Context) = true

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

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = YouTube.transcript(id)
}
