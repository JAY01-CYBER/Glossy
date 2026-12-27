package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.constants.EnablePaxsenixKey
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.utils.dataStore
import com.jay.glossy.utils.get
import kotlinx.coroutines.CancellationException

object PaxsenixLyricsProvider : LyricsProvider {
    override val name = "Paxsenix"

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnablePaxsenixKey] ?: true

    override suspend fun getLyrics(
        context: Context,
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> =
        try {
            val durationMs = duration.takeIf { it > 0 }?.toLong()?.times(1000L)
            val lyrics = SharedLyricsEngine.paxsenix.getLyrics(title, artist, durationMs, album)
                ?: throw IllegalStateException("Lyrics unavailable")
            Result.success(lyrics)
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
        getLyrics(context, id, title, artist, duration, album).onSuccess(callback)
    }
}
