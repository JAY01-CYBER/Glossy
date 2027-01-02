/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.spotifyimport

import com.jay.glossy.shared.lyrics.createHttpClient
import com.jay.glossy.shared.network.bodyAsTextLimited
import com.jay.glossy.shared.playlistimport.IMPORT_USER_AGENT
import com.jay.glossy.shared.playlistimport.ImportErrorKey
import com.jay.glossy.shared.playlistimport.ImportException
import com.jay.glossy.shared.playlistimport.ImportSourceType
import com.jay.glossy.shared.playlistimport.ImportedPlaylistData
import com.jay.glossy.shared.playlistimport.PlaylistImportManager
import com.jay.glossy.shared.playlistimport.cookieValue
import com.jay.glossy.shared.playlistimport.importJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

/**
 * Pure KMP Spotify account library importer supporting both Liked Songs (/me/tracks)
 * and private/public user playlists (/me/playlists) with parallel pagination.
 */
class KmpSpotifyAccountImporter internal constructor(
    createClient: () -> HttpClient,
) : AutoCloseable {
    constructor() : this(::createHttpClient)

    private val clientDelegate = lazy(createClient)
    private val httpClient: HttpClient by clientDelegate

    data class LoadedPlaylist(
        val id: String,
        val name: String,
        val image: String?,
        val trackCount: Int,
        val isLikedSongs: Boolean = false,
    )

    suspend fun loadPlaylists(
        accessToken: String,
        likedSongsName: String = "Liked Songs",
    ): List<LoadedPlaylist> {
        require(accessToken.isNotBlank()) { "Spotify access token is missing" }
        val result = mutableListOf<LoadedPlaylist>()

        // 1. Check Liked Songs count and place at top when non-empty
        runCatching {
            val likedRoot = fetchJson("https://api.spotify.com/v1/me/tracks?limit=1", accessToken)
            val totalLiked = likedRoot["total"]?.jsonPrimitive?.intOrNull ?: 0
            if (totalLiked > 0) {
                result += LoadedPlaylist(
                    id = LIKED_SONGS_ID,
                    name = likedSongsName,
                    image = null,
                    trackCount = totalLiked,
                    isLikedSongs = true,
                )
            }
        }

        // 2. Paginate user playlists (/me/playlists)
        var nextUrl: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        val visited = HashSet<String>()
        while (nextUrl != null && result.size < 500 && visited.add(nextUrl)) {
            val root = fetchJson(nextUrl, accessToken)
            val items = root["items"]?.jsonArray ?: break
            for (elem in items) {
                val obj = elem as? JsonObject ?: continue
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Playlist"
                val trackCount = obj["tracks"]?.jsonObject?.get("total")?.jsonPrimitive?.intOrNull ?: 0
                val image = obj["images"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                result += LoadedPlaylist(
                    id = id,
                    name = name,
                    image = image,
                    trackCount = trackCount,
                    isLikedSongs = false,
                )
            }
            nextUrl = root["next"]?.jsonPrimitive?.contentOrNull
        }
        return result
    }

    suspend fun loadPlaylist(
        accessToken: String,
        playlist: LoadedPlaylist,
        likedSongsName: String = "Liked Songs",
        onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> },
    ): ImportedPlaylistData {
        require(accessToken.isNotBlank()) { "Spotify access token is missing" }
        val pageLimit = if (playlist.isLikedSongs) 50 else 100
        val baseUrl =
            if (playlist.isLikedSongs) {
                "https://api.spotify.com/v1/me/tracks"
            } else {
                "https://api.spotify.com/v1/playlists/${playlist.id}/tracks"
            }

        val firstUrl =
            if (playlist.isLikedSongs) {
                "$baseUrl?limit=$pageLimit&offset=0"
            } else {
                "$baseUrl?limit=$pageLimit&offset=0&additional_types=track"
            }

        val firstRoot = fetchJson(firstUrl, accessToken)
        val total = min(
            firstRoot["total"]?.jsonPrimitive?.intOrNull ?: pageLimit,
            PlaylistImportManager.MAX_PLAYLIST_TRACKS,
        )
        val firstTracks = parseTrackItems(firstRoot["items"] as? JsonArray)
        onProgress(firstTracks.size, total)

        if (total <= pageLimit) {
            return ImportedPlaylistData(
                title = if (playlist.isLikedSongs) likedSongsName else playlist.name,
                tracks = firstTracks,
                source = "Spotify",
                provider = ImportSourceType.SPOTIFY,
                coverUrl = playlist.image,
            )
        }

        // Parallel page fetch for fast Liked Songs & large playlists
        val offsets = generateSequence(pageLimit) { it + pageLimit }.takeWhile { it < total }.toList()
        val semaphore = Semaphore(4)
        val remainingPages: List<Pair<Int, List<PlaylistImportManager.CsvTrack>>> = coroutineScope {
            offsets.map { offset ->
                async {
                    semaphore.withPermit {
                        val url =
                            if (playlist.isLikedSongs) {
                                "$baseUrl?limit=$pageLimit&offset=$offset"
                            } else {
                                "$baseUrl?limit=$pageLimit&offset=$offset&additional_types=track"
                            }
                        val pageRoot = fetchJson(url, accessToken)
                        offset to parseTrackItems(pageRoot["items"] as? JsonArray)
                    }
                }
            }.awaitAll()
        }

        val allTracks = ArrayList<PlaylistImportManager.CsvTrack>(total)
        allTracks.addAll(firstTracks)
        remainingPages.sortedBy { it.first }.forEach { (_, tracks) ->
            allTracks.addAll(tracks)
        }
        onProgress(allTracks.size, total)

        return ImportedPlaylistData(
            title = if (playlist.isLikedSongs) likedSongsName else playlist.name,
            tracks = allTracks,
            source = "Spotify",
            provider = ImportSourceType.SPOTIFY,
            coverUrl = playlist.image,
        )
    }

    private fun parseTrackItems(items: JsonArray?): List<PlaylistImportManager.CsvTrack> {
        if (items == null) return emptyList()
        val out = ArrayList<PlaylistImportManager.CsvTrack>(items.size)
        for (elem in items) {
            val wrapper = elem as? JsonObject ?: continue
            val trackObj = wrapper["track"] as? JsonObject ?: continue
            val title = trackObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) continue
            val artists =
                (trackObj["artists"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim() }
                    ?.filter { it.isNotBlank() }
                    ?.joinToString(", ")
                    .orEmpty()
            val album = (trackObj["album"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
            val durationMs = trackObj["duration_ms"]?.jsonPrimitive?.longOrNull
            val durationSec = durationMs?.let { (it + 500L) / 1000L }?.takeIf { it > 0L }
            val explicit = trackObj["explicit"]?.jsonPrimitive?.booleanOrNull

            out += PlaylistImportManager.CsvTrack(
                title = title,
                artist = artists,
                videoId = null,
                album = album,
                durationSeconds = durationSec,
                isExplicit = explicit,
            )
        }
        return out
    }

    private suspend fun fetchJson(url: String, accessToken: String): JsonObject {
        val response = withTimeout(20_000.milliseconds) {
            httpClient.get(url) {
                header("Authorization", "Bearer $accessToken")
                header("User-Agent", IMPORT_USER_AGENT)
                header("Accept", "application/json")
            }
        }
        if (response.status.value == 401) {
            throw ImportException(ImportErrorKey.Generic, IllegalStateException("Spotify session expired. Please sign in again."))
        }
        if (!response.status.isSuccess()) {
            throw ImportException(ImportErrorKey.Generic, IllegalStateException("Spotify API error (${response.status.value})"))
        }
        val body = response.bodyAsTextLimited(MAX_RESPONSE_BYTES)
            ?: throw ImportException(ImportErrorKey.Generic, IllegalStateException("Spotify response too large"))
        return importJson.parseToJsonElement(body).jsonObject
    }

    override fun close() {
        if (clientDelegate.isInitialized()) httpClient.close()
    }

    companion object {
        const val LIKED_SONGS_ID = "spotify:liked"
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

        fun extractSpDc(cookieHeader: String?): String? = cookieValue(cookieHeader, "sp_dc")
    }
}
