package com.jay.glossy.shared.ui

import com.jay.glossy.playback.PlaybackItem
import com.metrolist.innertubex.pages.AlbumItem
import com.metrolist.innertubex.pages.ArtistItem
import com.metrolist.innertubex.pages.ArtistRef
import com.metrolist.innertubex.pages.BrowseLink
import com.metrolist.innertubex.pages.EpisodeItem
import com.metrolist.innertubex.pages.PlaylistItem
import com.metrolist.innertubex.pages.PodcastItem
import com.metrolist.innertubex.pages.Section
import com.metrolist.innertubex.pages.SongItem
import com.metrolist.innertubex.pages.YTItem
import kotlinx.serialization.Serializable

@Serializable
enum class GlossyItemKind {
    SONG,
    ALBUM,
    PLAYLIST,
    ARTIST,
    BROWSE,
}

/**
 * Platform-neutral item used by every shared screen. It is serializable so the
 * favorite list can live in the shared DataStore.
 */
@Serializable
data class GlossyItem(
    val id: String,
    val kind: GlossyItemKind,
    val title: String,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val playlistId: String? = null,
    val browseParams: String? = null,
    val durationMs: Long = 0L,
)

data class GlossySection(
    val title: String?,
    val items: List<GlossyItem>,
)

data class GlossyPage(
    val title: String,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val chips: List<GlossyItem> = emptyList(),
    val sections: List<GlossySection> = emptyList(),
    val songs: List<GlossyItem> = emptyList(),
)

internal fun String?.orNullIfBlank(): String? = this?.takeIf { it.isNotBlank() }

private fun artistNames(artists: List<ArtistRef>): String? =
    artists
        .mapNotNull { it.name.takeIf(String::isNotBlank) }
        .joinToString(", ")
        .takeIf { it.isNotBlank() }

fun YTItem.toGlossyItem(): GlossyItem? =
    when (this) {
        is SongItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.SONG,
            title = title,
            subtitle = artistNames(artists) ?: album?.name,
            artworkUrl = thumbnail.orNullIfBlank(),
            durationMs = (durationSeconds ?: 0).toLong() * 1000L,
        )

        is EpisodeItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.SONG,
            title = title,
            subtitle = author?.name?.takeIf { it.isNotBlank() },
            artworkUrl = thumbnail.orNullIfBlank(),
            durationMs = (durationSeconds ?: 0).toLong() * 1000L,
        )

        is AlbumItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.ALBUM,
            title = title,
            subtitle = listOfNotNull(artistNames(artists), year?.toString())
                .joinToString(" • ")
                .takeIf { it.isNotBlank() },
            artworkUrl = thumbnail.orNullIfBlank(),
            playlistId = playlistId.orNullIfBlank(),
        )

        is PlaylistItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.PLAYLIST,
            title = title,
            subtitle = author?.name?.takeIf { it.isNotBlank() } ?: subtitle.orNullIfBlank(),
            artworkUrl = thumbnail.orNullIfBlank(),
            playlistId = playlistId.orNullIfBlank(),
        )

        is ArtistItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.ARTIST,
            title = title,
            subtitle = subtitle.orNullIfBlank(),
            artworkUrl = thumbnail.orNullIfBlank(),
        )

        is PodcastItem -> GlossyItem(
            id = id,
            kind = GlossyItemKind.BROWSE,
            title = title,
            subtitle = author?.name?.takeIf { it.isNotBlank() },
            artworkUrl = thumbnail.orNullIfBlank(),
        )

        is BrowseLink -> GlossyItem(
            id = id,
            kind = GlossyItemKind.BROWSE,
            title = title,
            artworkUrl = thumbnail.orNullIfBlank(),
            browseParams = params.orNullIfBlank(),
        )
    }

fun Section.toGlossySection(): GlossySection? {
    val mapped = items.mapNotNull { it.toGlossyItem() }
    if (mapped.isEmpty()) return null
    return GlossySection(
        title = title.orNullIfBlank(),
        items = mapped,
    )
}

fun GlossyItem.toPlaybackItem(): PlaybackItem =
    PlaybackItem(
        id = id,
        title = title,
        artist = subtitle.orEmpty(),
        artworkUrl = artworkUrl,
        durationMs = durationMs,
    )

sealed interface DetailRequest {
    data class Album(val browseId: String) : DetailRequest
    data class Playlist(val playlistId: String) : DetailRequest
    data class Artist(val channelId: String) : DetailRequest
    data class Browse(val browseId: String, val params: String?, val title: String) : DetailRequest
    data class Charts(val title: String) : DetailRequest
    data object Moods : DetailRequest
}

fun GlossyItem.toDetailRequest(): DetailRequest? =
    when (kind) {
        GlossyItemKind.SONG -> null
        GlossyItemKind.ALBUM -> DetailRequest.Album(id)
        GlossyItemKind.PLAYLIST -> DetailRequest.Playlist(playlistId ?: id.removePrefix("VL"))
        GlossyItemKind.ARTIST -> DetailRequest.Artist(id)
        GlossyItemKind.BROWSE -> DetailRequest.Browse(id, browseParams, title)
    }
