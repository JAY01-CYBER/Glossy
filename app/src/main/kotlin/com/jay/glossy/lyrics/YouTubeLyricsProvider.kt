package com.jay.glossy.lyrics

import android.content.Context
import com.jay.glossy.shared.lyrics.SharedLyricsEngine
import com.jay.glossy.shared.youtube.SharedInnerTubeEngine
import com.metrolist.innertube.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object YouTubeLyricsProvider : LyricsProvider {
    override val name = "YouTube Music"

    override fun isEnabled(context: Context) = true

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
