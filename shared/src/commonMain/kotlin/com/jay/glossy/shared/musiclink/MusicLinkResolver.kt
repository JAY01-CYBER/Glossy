/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.musiclink

import com.jay.glossy.shared.lyrics.createHttpClient
import com.jay.glossy.shared.musicvideo.AlbumItem
import com.jay.glossy.shared.musicvideo.ArtistItem
import com.jay.glossy.shared.musicvideo.SongItem
import com.jay.glossy.shared.musicvideo.YTItem
import com.jay.glossy.shared.musicvideo.toMusicVideoAlbumItem
import com.jay.glossy.shared.musicvideo.toMusicVideoArtistItem
import com.jay.glossy.shared.musicvideo.toMusicVideoSongItem
import com.jay.glossy.shared.network.bodyAsTextLimited
import com.jay.glossy.shared.playlistimport.IMPORT_USER_AGENT
import com.jay.glossy.shared.playlistimport.SpotifyUrlPlaylistImporter
import com.jay.glossy.shared.playlistimport.importContentCountry
import com.jay.glossy.shared.playlistimport.withImportRequestTimeout
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.AlbumItem as InnertubeAlbumItem
import com.metrolist.innertube.models.ArtistItem as InnertubeArtistItem
import com.metrolist.innertube.models.SongItem as InnertubeSongItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess

/** Where a Spotify or Apple Music link leads inside Glossy. */
sealed interface MusicLinkTarget {
    /** The matching YouTube Music song, album or artist. */
    data class Item(
        val item: YTItem,
    ) : MusicLinkTarget

    /** A playlist for the playlist importer, which matches its songs one by one. */
    data class Playlist(
        val url: String,
    ) : MusicLinkTarget

    /** No certain match, so the user picks from the results of this search. */
    data class Search(
        val query: String,
    ) : MusicLinkTarget
}

/** A playlist link needs no lookup. A shortened link returns null until it is expanded. */
fun ExternalMusicLink.playlistTarget(): MusicLinkTarget.Playlist? =
    when (this) {
        is ExternalMusicLink.Spotify ->
            MusicLinkTarget.Playlist("https://open.spotify.com/playlist/$id").takeIf { type == MusicLinkType.PLAYLIST }
        is ExternalMusicLink.AppleMusic -> {
            val country = storefront?.let { "$it/" }.orEmpty()
            MusicLinkTarget.Playlist("https://music.apple.com/${country}playlist/$id").takeIf { type == MusicLinkType.PLAYLIST }
        }
        is ExternalMusicLink.SpotifyShort -> null
    }

/**
 * KMP resolver that reads public Spotify/Apple Music link metadata without an account
 * and finds the matching song, album, or artist on YouTube Music via Glossy's `:innertube`.
 */
object MusicLinkResolver {
    private const val APPLE_LOOKUP_URL = "https://itunes.apple.com/lookup"
    private const val MAX_LOOKUP_BYTES = 1024 * 1024

    private val httpClient: HttpClient by lazy { createHttpClient() }

    suspend fun resolveText(text: String): MusicLinkTarget? {
        val link = parseExternalMusicLink(text) ?: return null
        return resolve(link)
    }

    suspend fun resolve(link: ExternalMusicLink): MusicLinkTarget =
        link.playlistTarget() ?: when (link) {
            is ExternalMusicLink.SpotifyShort -> resolve(expand(link))
            is ExternalMusicLink.Spotify -> findOnYouTubeMusic(loadMetadata(link))
            is ExternalMusicLink.AppleMusic -> findOnYouTubeMusic(loadMetadata(link))
        }

    private suspend fun expand(link: ExternalMusicLink.SpotifyShort): ExternalMusicLink {
        val destination =
            withImportRequestTimeout {
                httpClient.get(link.url) { header(HttpHeaders.UserAgent, IMPORT_USER_AGENT) }.request.url
            }
        return checkNotNull(parseExternalMusicLink(destination.toString()).takeUnless { it is ExternalMusicLink.SpotifyShort }) {
            "The Spotify short link does not lead to a song, album, artist or playlist"
        }
    }

    private suspend fun loadMetadata(link: ExternalMusicLink.Spotify): MusicLinkMetadata {
        val embedType =
            when (link.type) {
                MusicLinkType.SONG -> "track"
                MusicLinkType.ALBUM -> "album"
                MusicLinkType.ARTIST -> "artist"
                MusicLinkType.PLAYLIST -> "playlist"
            }
        val entity = SpotifyUrlPlaylistImporter.embedEntity(SpotifyUrlPlaylistImporter.loadEmbedState(embedType, link.id))
        return checkNotNull(spotifyLinkMetadata(link.type, entity)) { "Spotify $embedType has no title" }
    }

    private suspend fun loadMetadata(link: ExternalMusicLink.AppleMusic): MusicLinkMetadata {
        val country = link.storefront ?: importContentCountry().orEmpty()
        val body =
            withImportRequestTimeout {
                val response =
                    httpClient.get(APPLE_LOOKUP_URL) {
                        parameter("id", link.id)
                        if (country.isNotBlank()) parameter("country", country)
                        header(HttpHeaders.UserAgent, IMPORT_USER_AGENT)
                    }
                check(response.status.isSuccess()) { "Apple Music lookup failed (HTTP ${response.status.value})" }
                checkNotNull(response.bodyAsTextLimited(MAX_LOOKUP_BYTES)) { "Apple Music lookup response is too large" }
            }
        return checkNotNull(appleLinkMetadata(link.type, body)) { "Apple Music item not found" }
    }

    private suspend fun findOnYouTubeMusic(metadata: MusicLinkMetadata): MusicLinkTarget {
        val filter =
            when (metadata.type) {
                MusicLinkType.SONG -> YouTube.SearchFilter.FILTER_SONG
                MusicLinkType.ALBUM -> YouTube.SearchFilter.FILTER_ALBUM
                MusicLinkType.ARTIST -> YouTube.SearchFilter.FILTER_ARTIST
                MusicLinkType.PLAYLIST -> error("Playlists open in the importer")
            }
        for (query in metadata.searchQueries) {
            val items = YouTube.search(query, filter).getOrNull()?.items.orEmpty()
            val match: YTItem? =
                when (metadata.type) {
                    MusicLinkType.SONG ->
                        metadata.matchSong(items.filterIsInstance<InnertubeSongItem>().map { it.toMusicVideoSongItem() })
                    MusicLinkType.ALBUM ->
                        metadata.matchAlbum(items.filterIsInstance<InnertubeAlbumItem>().map { it.toMusicVideoAlbumItem() })
                    MusicLinkType.ARTIST ->
                        metadata.matchArtist(items.filterIsInstance<InnertubeArtistItem>().map { it.toMusicVideoArtistItem() })
                    MusicLinkType.PLAYLIST -> null
                }
            if (match != null) return MusicLinkTarget.Item(match)
        }
        return MusicLinkTarget.Search(metadata.searchQuery)
    }
}
