/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.playlistimport

import com.jay.glossy.shared.musicvideo.SongItem
import com.jay.glossy.shared.musicvideo.toMusicVideoSongItem
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem as InnertubeSongItem
import kotlinx.coroutines.CancellationException

/**
 * Unified KMP playlist importer facade for Android, Desktop, and iOS.
 * Supports Spotify, Apple Music, Deezer, Tidal, Amazon Music URLs and universal text/M3U/CSV/JSON playlists.
 */
object KmpPlaylistImporter {
    fun detectSource(input: String): ImportSourceType {
        val trimmed = input.trim()
        return when {
            SpotifyUrlPlaylistImporter.canHandle(trimmed) -> ImportSourceType.SPOTIFY
            AppleMusicPlaylistImporter.canHandle(trimmed) -> ImportSourceType.APPLE_MUSIC
            DeezerPlaylistImporter.canHandle(trimmed) -> ImportSourceType.DEEZER
            TidalPlaylistImporter.canHandle(trimmed) -> ImportSourceType.TIDAL
            AmazonMusicPlaylistImporter.canHandle(trimmed) -> ImportSourceType.AMAZON
            trimmed.isNotEmpty() -> ImportSourceType.FILE_OR_TEXT
            else -> ImportSourceType.UNKNOWN
        }
    }

    fun canHandleUrl(url: String): Boolean =
        when (detectSource(url)) {
            ImportSourceType.SPOTIFY,
            ImportSourceType.APPLE_MUSIC,
            ImportSourceType.DEEZER,
            ImportSourceType.TIDAL,
            ImportSourceType.AMAZON,
            -> true
            else -> false
        }

    suspend fun loadFromUrl(
        url: String,
        fallbackTitles: PlaylistImportFallbackTitles = PlaylistImportFallbackTitles(),
        onProgress: (loaded: Int, total: Int?) -> Unit = { _, _ -> },
    ): Result<ImportedPlaylistData> {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(ImportException(ImportErrorKey.EmptyInput))
        }
        return when (val source = detectSource(trimmed)) {
            ImportSourceType.SPOTIFY ->
                SpotifyUrlPlaylistImporter.loadPlaylist(trimmed, fallbackTitles, onProgress)
                    .map { it.copy(provider = source) }
            ImportSourceType.APPLE_MUSIC ->
                AppleMusicPlaylistImporter.loadPlaylist(trimmed, fallbackTitles = fallbackTitles, onProgress = onProgress)
                    .map { it.copy(provider = source) }
            ImportSourceType.DEEZER ->
                DeezerPlaylistImporter.loadPlaylist(trimmed, fallbackTitles, onProgress)
                    .map { it.copy(provider = source) }
            ImportSourceType.TIDAL ->
                TidalPlaylistImporter.loadPlaylist(trimmed, fallbackTitles, onProgress)
                    .map { it.copy(provider = source) }
            ImportSourceType.AMAZON ->
                AmazonMusicPlaylistImporter.loadPlaylist(trimmed, fallbackTitles, onProgress)
                    .map { it.copy(provider = source) }
            else ->
                Result.failure(
                    IllegalArgumentException(
                        "Unsupported URL. Paste a public Spotify, Apple Music, Deezer, Tidal, or Amazon Music link.",
                    ),
                )
        }
    }

    fun parseUniversalText(
        text: String,
        title: String = "Imported Playlist",
    ): Result<ImportedPlaylistData> =
        runCatching {
            val tracks = UniversalPlaylistParser.parseImportable(text)
            if (tracks.isEmpty()) throw ImportException(ImportErrorKey.NoTracksRecognized)
            ImportedPlaylistData(
                title = title.ifBlank { "Imported Playlist" },
                tracks = tracks,
                source = "File / Text",
                provider = ImportSourceType.FILE_OR_TEXT,
            )
        }

    /**
     * Resolves a parsed [PlaylistImportManager.CsvTrack] to a YouTube Music [SongItem]
     * using Glossy's KMP `:innertube` search and Metrolist's [TrackMatcher].
     */
    suspend fun resolveTrack(track: PlaylistImportManager.CsvTrack): SongItem? {
        try {
            val directId = track.videoId?.takeIf { it.isNotBlank() }
            if (directId != null) {
                YouTube.queue(videoIds = listOf(directId)).getOrNull()?.firstOrNull()?.let {
                    return it.toMusicVideoSongItem()
                }
            }
            if (!track.canSearchByMetadata) return null
            val query = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ")
            val page = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull() ?: return null
            val candidates = page.items.filterIsInstance<InnertubeSongItem>().map { it.toMusicVideoSongItem() }
            if (candidates.isEmpty()) return null
            return TrackMatcher.bestMatch(track, candidates) ?: candidates.firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        }
    }
}
