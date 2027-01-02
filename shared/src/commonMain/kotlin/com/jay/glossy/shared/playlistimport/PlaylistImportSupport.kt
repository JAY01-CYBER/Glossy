/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.shared.playlistimport

import com.jay.glossy.shared.lyrics.systemCountryCode
import com.jay.glossy.shared.musicvideo.MusicVideoSettings

enum class ImportErrorKey {
    EmptyInput,
    YouTubeDedicatedFlow,
    InvalidYouTubeUrl,
    NoTracksRecognized,
    NoTracksToImport,
    NoLibraryMatches,
    ResolutionFailed,
    SearchLimited,
    IncompleteSource,
    UnsupportedPlaylistEntries,
    LocalFilesRequireLocalPlaylist,
    FileReadFailed,
    TooManyTracks,
    Generic,
}

class ImportException(
    val errorKey: ImportErrorKey,
    cause: Throwable? = null,
) : Exception(errorKey.name, cause)

data class PlaylistImportFallbackTitles(
    val playlist: String = "Playlist",
    val importedPlaylist: String = "Imported Playlist",
    val album: String = "Album",
    val track: String = "Track",
)

enum class ImportSourceType(
    val displayName: String,
) {
    SPOTIFY("Spotify"),
    APPLE_MUSIC("Apple Music"),
    DEEZER("Deezer"),
    YOUTUBE("YouTube Music"),
    TIDAL("Tidal"),
    AMAZON("Amazon Music"),
    FILE_OR_TEXT("File / Text"),
    UNKNOWN("Link / Text"),
}

data class ImportedPlaylistData(
    val title: String,
    val tracks: List<PlaylistImportManager.CsvTrack>,
    val description: String? = null,
    val source: String,
    val provider: ImportSourceType? = null,
    val csv: CsvPlaylist? = null,
    val sourcePlaylistCount: Int = 1,
    val sourceYouTubePlaylistId: String? = null,
    val coverUrl: String? = null,
)

/**
 * Shared KMP namespace mirroring Metrolist's PlaylistImportManager models and parsers.
 */
object PlaylistImportManager {
    const val MAX_CSV_CHARACTERS = 50 * 1024 * 1024
    const val MAX_PLAYLIST_TRACKS = 100_000

    data class CsvTrack(
        val title: String,
        val artist: String,
        val videoId: String?,
        val directReference: String? = null,
        val isResolvedLocalReference: Boolean = false,
        val album: String = "",
        val durationSeconds: Long? = null,
        val isExplicit: Boolean? = null,
        val customTitle: String? = null,
        val searchAllowed: Boolean = true,
    ) {
        internal val titleIsReference: Boolean
            get() =
                title == directReference ||
                    UniversalPlaylistParser.isReferenceTitle(
                        title,
                        artist.isNotBlank() && (directReference == null || !isLocalReference(directReference)),
                    )

        val canSearchByMetadata: Boolean
            get() =
                searchAllowed && title.isNotBlank() && !titleIsReference &&
                    (directReference == null || (artist.isNotBlank() && !isLocalReference(directReference)))
    }

    fun isLocalReference(input: String): Boolean {
        val value = input.trim()
        if (value.startsWith("//") || value.startsWith("\\\\") || value.startsWith("/") || value.startsWith("\\")) {
            return true
        }
        if (value.length >= 3 && value[0].isLetter() && value[1] == ':' && value[2] in setOf('\\', '/')) return true
        val scheme = uriScheme(value)
        return scheme == null || scheme.equals("file", ignoreCase = true)
    }

    fun parseCsv(
        text: String,
        resolveLocalReference: (String) -> String? = { null },
    ): List<CsvTrack> {
        val csv = CsvPlaylist.parse(text)
        return if (csv.rows.isEmpty()) emptyList() else csv.tracks(csv.guessMapping(), resolveLocalReference)
    }
}

internal fun parseDurationSeconds(text: String?): Long? {
    val parts = text?.trim()?.split(':', '.') ?: return null
    if (parts.size !in 2..3 || parts.drop(1).any { it.length != 2 }) return null
    val values = parts.map { it.toLongOrNull() ?: return null }
    if (values.any { it < 0L } || values.drop(1).any { it > 59L }) return null
    return values.fold(0L) { total, value -> total * 60L + value }
}

internal fun composeCanonical(text: String): String = text

internal fun importContentCountry(): String? =
    MusicVideoSettings.shared.contentCountry
        .takeIf { it.isNotBlank() && !it.equals("SYSTEM_DEFAULT", ignoreCase = true) }
        ?: systemCountryCode().takeIf(String::isNotBlank)
