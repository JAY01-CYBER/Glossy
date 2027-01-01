/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

interface LyricsProvider {
    val name: String

    fun isEnabled(): Boolean

    suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ): Result<String>

    suspend fun getAllLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
        callback: (String) -> Unit,
    ) {
        getLyrics(id, title, artist, duration, album).onSuccess(callback)
    }

    /**
     * Get supported language codes for this provider.
     * Returns list of language codes this provider can fetch lyrics in.
     */
    fun getSupportedLanguageCodes(): List<String>

    /**
     * Get human-readable language names for display in UI.
     */
    fun getLanguageNames(): Map<String, String>
}
