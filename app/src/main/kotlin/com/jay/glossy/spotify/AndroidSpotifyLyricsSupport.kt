/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.spotify

import android.content.Context
import com.jay.glossy.lyrics.SpotifyLyricsCredentials
import com.jay.glossy.lyrics.SpotifyLyricsSupport
import java.io.File
import java.security.MessageDigest

/**
 * Android side of [SpotifyLyricsSupport]: WebView token minting through
 * [SpotifySession] and the on-disk `spotify-lyrics` cache.
 */
class AndroidSpotifyLyricsSupport(context: Context) : SpotifyLyricsSupport {
    private val appContext = context.applicationContext

    private val cacheDir: File by lazy {
        File(appContext.filesDir, CACHE_DIR_NAME).apply { mkdirs() }
    }

    override fun warmUp() {
        SpotifySession.warmUp(appContext)
    }

    override suspend fun credentials(): SpotifyLyricsCredentials? =
        SpotifySession.canvasCredentials(appContext)?.let { credentials ->
            SpotifyLyricsCredentials(credentials.accessToken, credentials.clientToken)
        }

    override fun readCachedLyrics(cacheKey: String): String? =
        runCatching {
            cacheFile(cacheKey)
                .takeIf { it.isFile }
                ?.readText()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

    override fun writeCachedLyrics(cacheKey: String, lyrics: String) {
        runCatching {
            cacheFile(cacheKey).writeText(lyrics)
            cacheDir.listFiles()
                ?.sortedByDescending { it.lastModified() }
                ?.drop(CACHED_FILE_LIMIT)
                ?.forEach { stale -> runCatching { stale.delete() } }
        }
    }

    /**
     * One file per song, keyed on the media id when it is file-safe (YouTube
     * ids always are) so the cache is readable by hand, and on a hash of
     * title+artist when it is not.
     */
    private fun cacheFile(cacheKey: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(cacheKey.toByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(cacheDir, "$name.lrc")
    }

    private companion object {
        const val CACHE_DIR_NAME = "spotify-lyrics"
        const val CACHED_FILE_LIMIT = 512
    }
}
