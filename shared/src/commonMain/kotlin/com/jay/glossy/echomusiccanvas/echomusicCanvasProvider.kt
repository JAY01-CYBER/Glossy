package com.jay.glossy.echomusiccanvas

import com.jay.glossy.canvas.CanvasArtwork
import com.jay.glossy.shared.lyrics.createLyricsHttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.serialization.Serializable
import kotlin.time.Clock

@Serializable
data class echomusicCanvasManifest(
    val items: List<echomusicCanvasItem> = emptyList()
)

@Serializable
data class echomusicCanvasItem(
    val song: String,
    val artist: String,
    val url: String
)

object echomusicCanvasProvider {
    private const val BASE_URL = "https://canvas.echomusic.fun/canvas.json"

    private val client by lazy { createLyricsHttpClient() }

    private data class CacheEntry(
        val value: echomusicCanvasManifest?,
        val expiresAtMs: Long,
    )

    private var manifestCache: CacheEntry? = null
    // Cache TTL 1 minute (re-fetches json index every minute max for instant updates)
    private val ttlMs = 60_000L

    private suspend fun fetchManifest(): echomusicCanvasManifest? {
        val currentCache = manifestCache
        val nowMs = Clock.System.now().toEpochMilliseconds()
        if (currentCache != null && currentCache.expiresAtMs > nowMs) {
            return currentCache.value
        }

        return try {
            val manifest: echomusicCanvasManifest = client.get(BASE_URL).body()
            
            manifestCache = CacheEntry(
                value = manifest,
                expiresAtMs = Clock.System.now().toEpochMilliseconds() + ttlMs
            )
            manifest
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getBySongArtist(
        song: String,
        artist: String,
    ): CanvasArtwork? {
        if (song.isBlank() || artist.isBlank()) return null
        
        val manifest = fetchManifest() ?: return null

        val target = manifest.items.firstOrNull { item ->
            val matchSong = song.contains(item.song, ignoreCase = true) || item.song.contains(song, ignoreCase = true)
            val matchArtist = artist.contains(item.artist, ignoreCase = true) || item.artist.contains(artist, ignoreCase = true)
            matchSong && matchArtist
        }

        if (target != null) {
            return CanvasArtwork(
                name = target.song,
                artist = target.artist,
                videoUrl = target.url,
                animated = target.url
            )
        } else {
            return null
        }
    }
}
