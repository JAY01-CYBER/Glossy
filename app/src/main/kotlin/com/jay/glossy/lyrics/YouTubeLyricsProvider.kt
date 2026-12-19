/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import com.jay.glossy.R

import android.content.Context
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.WatchEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

object YouTubeLyricsProvider : LyricsProvider {
    override val name = "YouTube Music"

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

    private val stampRegex = Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]""")

    private var loggedRawPayload = false

    /**
     * One short log per process of what this endpoint actually returns. Timed
     * lyrics from here are shaped `[mm:ss.xx] text`; when a song that is timed in
     * YouTube Music still arrives unsynced, this line says whether the app was
     * handed timestamps at all and in which shape, instead of leaving it to
     * guesswork.
     */
    private fun logRawPayloadOnce(lyrics: String) {
        if (loggedRawPayload) return
        loggedRawPayload = true
        Timber.tag("YouTubeLyrics")
            .i(
                "raw payload: stamps=%d head=%s",
                stampRegex.findAll(lyrics).count(),
                lyrics.take(240).replace("\n", "\\n"),
            )
    }

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val nextResult = YouTube.next(WatchEndpoint(videoId = id)).getOrThrow()
            val lyrics =
                YouTube
                    .lyrics(
                        endpoint = nextResult.lyricsEndpoint
                            ?: throw IllegalStateException("Lyrics endpoint not found"),
                    ).getOrThrow() ?: throw IllegalStateException("Lyrics unavailable")
            logRawPayloadOnce(lyrics)
            Result.success(lyrics)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }
}
