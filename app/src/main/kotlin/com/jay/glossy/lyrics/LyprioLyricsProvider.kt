/*
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.BuildConfig
import com.jay.glossy.constants.EnableLyprioKey
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.dataStore
import com.jay.glossy.utils.get
import kotlinx.coroutines.CancellationException

object LyprioLyricsProvider : LyricsProvider {
    override val name = "Lyprio"

    private val client by lazy {
        SharedLyricsEngine.configureLyprio(
            baseUrl = BuildConfig.LYPRIO_BASE_URL,
            signingKeyBase64 = BuildConfig.LYPRIO_HMAC_KEY,
            allowInsecureHttp = BuildConfig.DEBUG,
        )
        SharedLyricsEngine.lyprio
    }

    val isConfigured: Boolean
        get() = client != null

    override fun isEnabled(context: Context): Boolean =
        isConfigured && (context.dataStore[EnableLyprioKey] ?: true)

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        try {
            val lyprio = client ?: throw IllegalStateException("Lyprio is not configured")
            val durationMs = duration.takeIf { it > 0 }?.toLong()?.times(1000L)
            val result = lyprio.getLyrics(title, artist, durationMs, album, id)
                ?: throw IllegalStateException("Lyrics unavailable")
            Result.success(result.lyrics)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    override suspend fun getAllLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
        callback: (String) -> Unit,
    ) {
        val lyprio = client ?: return
        try {
            val durationMs = duration.takeIf { it > 0 }?.toLong()?.times(1000L)
            lyprio.getLyricsResults(title, artist, durationMs, album, id).forEach(callback)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
