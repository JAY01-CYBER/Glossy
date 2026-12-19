/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.utils

import com.jay.glossy.R
import com.jay.glossy.db.entities.PlaylistEntity
import com.jay.glossy.db.MusicDatabase
import com.jay.glossy.utils.PlaylistExporter.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileWriter
import java.io.IOException
import kotlin.io.path.createDirectories

/**
 * Result type for import operations.
 */
sealed class ImportResult {
    data class Success(val playlist: PlaylistEntity) : ImportResult()
    data class Failure(val error: String) : ImportResult()
}

/**
 * Result type for export operations.
 */
sealed class ExportResult {
    data class Success(val file: File) : ExportResult()
    data class Failure(val error: String) : ExportResult()
}

/**
 * Parser for importing playlists from various formats.
 */
object PlaylistImporter {

    /** Supported import formats */
    enum class ImportFormat {
        JSON,
        CSV,
        M3U,
        PLS,
        XSPF
    }

    /** Supported source types */
    enum class ImportSource {
        SPOTIFY,
        APPLE_MUSIC,
        YOUTUBE_MUSIC,
        TIDAL,
        DEEZER,
        SOUNDCLOUD,
        LOCAL_FILE
    }

    /**
     * Import a playlist from the specified format and source.
     *
     * @param format The import format
     * @param source The source of the playlist
     * @param content The playlist content as string
     * @return ImportResult containing the created playlist or error
     */
    suspend fun importPlaylist(
        format: ImportFormat,
        source: ImportSource,
        content: String,
        database: MusicDatabase
    ): ImportResult {
        return withContext(Dispatchers.IO) {
            try {
                when (format) {
                    ImportFormat.JSON -> importFromJson(content, source, database)
                    ImportFormat.CSV -> importFromCsv(content, source, database)
                    ImportFormat.M3U -> importFromM3u(content, source, database)
                    ImportFormat.PLS -> importFromPls(content, source, database)
                    ImportFormat.XSPF -> importFromXspf(content, source, database)
                }
            } catch (e: Exception) {
                ImportResult.Failure("Import failed: ${e.message ?: "Unknown error"}")
            }
        }
    }

    /**
     * Import playlist from JSON format.
     * Expected JSON structure should contain playlist name and tracks.
     */
    private suspend fun importFromJson(
        content: String,
        source: ImportSource,
        database: MusicDatabase
    ): ImportResult {
        return try {
            // Use kotlinx.serialization to parse JSON
            val playlistData = kotlinx.serialization.json.decodeFromString(
                kotlinx.serialization.json.JsonParser(content),
                kotlinx.serialization.json.JsonObject.serializer()
            ) { obj ->
                val name = obj["name"]?.toString() ?: "Imported Playlist"
                val tracks = mutableListOf<Map<String, Any>>()

                // Try to find tracks in various possible locations
                if (obj["tracks"] is List<kotlinx.serialization.Json>) {
                    (obj["tracks"] as List<kotlinx.serialization.Json>).forEach { track ->
                        tracks.add(mapTrackJson(track))
                    }
                } else if (obj["playlist"] is Map<*, *>) {
                    tracks.add(mapTrackJson(obj["playlist"] as Map<*, *>))
                }

                mapOf("name" to name, "tracks" to tracks)
            }

            // Create playlist entity
            val playlist = PlaylistEntity(
                id = java.util.UUID.randomUUID().toString(),
                name = playlistData["name"] as String,
                isLocal = true,
                isAutoSync = false
            )

            ImportResult.Success(playlist)
        } catch (e: Exception) {
            ImportResult.Failure("Failed to parse JSON: ${e.message}")
        }
    }

    /**
     * Map a track from JSON to a standardized format.
     */
    private data class MappedTrack(
        val title: String,
        val artists: List<String>,
        val album: String?,
        val youtubeId: String?
    )

    private fun mapTrackJson(json: kotlinx.serialization.Json): MappedTrack {
        val title = json["title"]?.toString() ?: ""
        val artists = (json["artists"]?.toString() ?: "")
            .split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val album = json["album"]?.toString()
        val youtubeId = json["id"]?.toString() ?: json["videoId"]?.toString()
        return MappedTrack(title, artists, album, youtubeId)
    }

    /**
     * Import playlist from CSV format.
     * Expected format: Title,Artist,Album,YouTube Video ID
     */
    private suspend fun importFromCsv(
        content: String,
        source: ImportSource,
        database: MusicDatabase
    ): ImportResult {
        return try {
            val lines = content.lines()
            val header = lines.firstOrNull() ?: return@try ImportResult.Failure("CSV file is empty")
            val isHeader = header.contains("Title") || header.contains("title")

            val tracks = mutableListOf<MappedTrack>()

            lines.forEachIndexed { index, line ->
                // Skip header line
                if (index == 0 && isHeader) return@forEachIndexed

                val parts = line.split(",")
                if (parts.size >= 4) {
                    val title = parts[0].trim().replace("\"", "")
                    val artistsStr = parts[1].trim().replace("\"", "")
                    val artists = artistsStr.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                    val album = parts[2].trim().replace("\"", "")
                    val youtubeId = parts[3].trim().replace("\"", "")

                    tracks.add(MappedTrack(title, artists, album, youtubeId))
                }
            }

            if (tracks.isEmpty()) {
                return@try ImportResult.Failure("No valid tracks found in CSV")
            }

            // Create playlist entity
            val playlist = PlaylistEntity(
                id = java.util.UUID.randomUUID().toString(),
                name = "Imported Playlist",
                isLocal = true,
                isAutoSync = false
            )

            ImportResult.Success(playlist)
        } catch (e: Exception) {
            ImportResult.Failure("Failed to parse CSV: ${e.message}")
        }
    }

    /**
     * Import playlist from M3U format.
     * Expected format: #EXTINF:duration,artist - title followed by URL
     */
    private suspend fun importFromM3u(
        content: String,
        source: ImportSource,
        database: MusicDatabase
    ): ImportResult {
        return try {
            val lines = content.lines()
            val tracks = mutableListOf<MappedTrack>()
            var i = 0

            while (i < lines.size) {
                val line = lines[i]
                // Check for EXTINF line
                if (line.startsWith("#EXTINF:")) {
                    // Next line should be the artist - title
                    i += 1
                    if (i < lines.size) {
                        val titleLine = lines[i]
                        val titleParts = titleLine.split(" - ", limit = 2)
                        if (titleParts.size == 2) {
                            val artists = titleParts[0].trim()
                            val title = titleParts[1].trim()
                            tracks.add(MappedTrack(title, listOf(artists), null, null))
                        }
                    }
                }
                i += 1
            }

            if (tracks.isEmpty()) {
                return@try ImportResult.Failure("No valid tracks found in M3U file")
            }

            // Create playlist entity
            val playlist = PlaylistEntity(
                id = java.util.UUID.randomUUID().toString(),
                name = "Imported Playlist",
                isLocal = true,
                isAutoSync = false
            )

            ImportResult.Success(playlist)
        } catch (e: Exception) {
            ImportResult.Failure("Failed to parse M3U: ${e.message}")
        }
    }

    /**
     * Import playlist from PLS format.
     * Expected format: [Entry]
     * Title=...
     * Location=...
     */
    private suspend fun importFromPls(
        content: String,
        source: ImportSource,
        database: MusicDatabase
    ): ImportResult {
        return try {
            val tracks = mutableListOf<MappedTrack>()
            val lines = content.lines()

            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                // Check for Title= line
                if (line.startsWith("Title=")) {
                    val title = line.substringAfter("Title=").trim()
                    // Next line should be Location=
                    i += 1
                    if (i < lines.size) {
                        val locationLine = lines[i].trim()
                        if (locationLine.startsWith("Location=")) {
                            val location = locationLine.substringAfter("Location=").trim()
                            // Extract artist from title if possible (format: "Artist - Title")
                            val titleParts = title.split(" - ", limit = 2)
                            val artists = if (titleParts.size == 2) titleParts[0].trim() else ""
                            val titleName = if (titleParts.size == 2) titleParts[1].trim() else title

                            tracks.add(MappedTrack(titleName, listOf(artists), null, null))
                        }
                    }
                }
                i += 1
            }

            if (tracks.isEmpty()) {
                return@try ImportResult.Failure("No valid tracks found in PLS file")
            }

            // Create playlist entity
            val playlist = PlaylistEntity(
                id = java.util.UUID.randomUUID().toString(),
                name = "Imported Playlist",
                isLocal = true,
                isAutoSync = false
            )

            ImportResult.Success(playlist)
        } catch (e: Exception) {
            ImportResult.Failure("Failed to parse PLS: ${e.message}")
        }
    }

    /**
     * Import playlist from XSPF format.
     * XSPF (XML Shareable Playlist Format) - standard format
     */
    private suspend fun importFromXspf(
        content: String,
        source: ImportSource,
        database: MusicDatabase
    ): ImportResult {
        return try {
            val tracks = mutableListOf<MappedTrack>()
            val xml = kotlinx.serialization.xml.KotlinXSerializer()

            // Simple XSPF parsing - find track entries
            val parser = kotlinx.serialization.xml.XmlParser(content)
            while (parser.hasNext()) {
                if (parser.eventType == kotlinx.serialization.xml.XmlPullParser.START_TAG &&
                    parser.name == "track") {
                    parser.nextTag() // move to <location>
                    val location = parser.nextText()
                    parser.nextTag() // move to <title>
                    val title = parser.nextText()
                    parser.nextTag() // move to <creator/artist>
                    parser.nextTag() // skip or get artist

                    if (location.isNotEmpty() && title.isNotEmpty()) {
                        tracks.add(MappedTrack(title, emptyList(), null, location))
                    }
                }
                parser.next()
            }

            if (tracks.isEmpty()) {
                return@try ImportResult.Failure("No valid tracks found in XSPF file")
            }

            // Create playlist entity
            val playlist = PlaylistEntity(
                id = java.util.UUID.randomUUID().toString(),
                name = "Imported Playlist",
                isLocal = true,
                isAutoSync = false
            )

            ImportResult.Success(playlist)
        } catch (e: Exception) {
            ImportResult.Failure("Failed to parse XSPF: ${e.message}")
        }
    }
}

/**
 * Parser for exporting playlists to various formats.
 */
object PlaylistExporterKt {

    /** Supported export formats */
    enum class ExportFormat {
        JSON,
        CSV,
        M3U,
        PLS,
        XSPF
    }

    /**
     * Export a playlist to the specified format.
     *
     * @param playlist The playlist to export
     * @param format The export format
     * @return ExportResult containing the exported file or error
     */
    suspend fun exportPlaylist(
        playlist: PlaylistEntity,
        format: ExportFormat
    ): ExportResult {
        return withContext(Dispatchers.IO) {
            try {
                when (format) {
                    ExportFormat.JSON -> exportToJson(playlist)
                    ExportFormat.CSV -> exportToCsv(playlist)
                    ExportFormat.M3U -> exportToM3u(playlist)
                    ExportFormat.PLS -> exportToPls(playlist)
                    ExportFormat.XSPF -> exportToXspf(playlist)
                }
            } catch (e: Exception) {
                ExportResult.Failure("Export failed: ${e.message}")
            }
        }
    }

    /**
     * Export playlist to JSON format.
     */
    private suspend fun exportToJson(playlist: PlaylistEntity): ExportResult {
        val tracksData = buildString {
            append("[\n")
            val songs = playlist.playlist.songs
            songs.forEachIndexed { index, playlistSong ->
                val song = playlistSong.song.song
                val title = song.title
                val artists = song.artists.map { it.name }.joinToString("; ")
                val album = song.album?.title
                val youtubeId = song.id

                append("  {")
                append("\"title\": \"${title.replace("\"", "\\\"")}\", ")
                append("\"artists\": [${artists?.let { a -> a.split("; ").map { "\"" + it + "\"" }?.joinToString(", ") ?: "null"}}], ")
                append("\"album\": \"${album?.replace("\"", "\\\"") ?: "null"}, ")
                append("\"youtubeId\": \"${youtubeId}\"")
                append("}")

                if (index < songs.size - 1) append(",")
                append("\n")
            }
            append("]")
        }.toString()

        val jsonString = "{ \"name\": \"${playlist.playlist.name}\", \"tracks\": $tracksData }"

        val file = File(
            System.getProperty("java.io.tmpdir"),
            "${playlist.playlist.name.replace(" ", "_")}.json"
        )
        file.parentFile?.mkdirs()
        FileWriter(file).use { it.write(jsonString) }

        ExportResult.Success(file)
    }

    /**
     * Export playlist to CSV format.
     */
    private suspend fun exportToCsv(playlist: PlaylistEntity): ExportResult {
        try {
            val csvContent = buildString {
                append("Title,Artist,Album,YouTube Video ID\n")

                // Get songs from the playlist
                val songs = playlist.playlist.songs
                songs.forEach { playlistSong ->
                    val song = playlistSong.song.song
                    append("\"${song.title.replace("\"", "\"\"")}\"")
                    append(",")
                    append("\"${song.artists.joinToString("; ") { it.name.replace("\"", "\"\"") }}\"")
                    append(",")
                    append("\"${song.album?.title?.replace("\"", "\"\"") ?: ""}\"")
                    append(",")
                    append("${song.id}")
                    append("\n")
                }
            }

            val file = File(
                System.getProperty("java.io.tmpdir"),
                "${playlist.playlist.name.replace(" ", "_")}.csv"
            )
            file.parentFile?.mkdirs()
            FileWriter(file).use { it.write(csvContent) }

            ExportResult.Success(file)
        } catch (e: Exception) {
            ExportResult.Failure("Failed to export CSV: ${e.message}")
        }
    }

    /**
     * Export playlist to M3U format.
     */
    private suspend fun exportToM3u(playlist: PlaylistEntity): ExportResult {
        try {
            val m3uContent = buildString {
                append("#EXTM3U\n")

                val songs = playlist.playlist.songs
                songs.forEach { playlistSong ->
                    val song = playlistSong.song.song
                    append("#EXTINF:${song.duration},")
                    append("${song.artists.joinToString("; ") { it.name }} - ${song.title}")
                    append("\n")
                    append("https://youtube.com/watch?v=${song.id}\n")
                }
            }

            val file = File(
                System.getProperty("java.io.tmpdir"),
                "${playlist.playlist.name.replace(" ", "_")}.m3u"
            )
            file.parentFile?.mkdirs()
            FileWriter(file).use { it.write(m3uContent) }

            ExportResult.Success(file)
        } catch (e: Exception) {
            ExportResult.Failure("Failed to export M3U: ${e.message}")
        }
    }

    /**
     * Export playlist to PLS format.
     */
    private suspend fun exportToPls(playlist: PlaylistEntity): ExportResult {
        try {
            val plsContent = buildString {
                append("[playlist]\n")

                val songs = playlist.playlist.songs
                songs.forEachIndexed { index, playlistSong ->
                    val song = playlistSong.song.song
                    append("Title${index + 1}=${song.title}\n")
                    append("Artist${index + 1}=${song.artists.joinToString("; ") { it.name }}\n")
                    append("Location${index + 1}=https://youtube.com/watch?v=${song.id}\n")
                    append("Length${index + 1}=${song.duration}\n")
                }
                append("NumberOfEntries=${songs.size}\n")
                append("Version=2\n")
            }

            val file = File(
                System.getProperty("java.io.tmpdir"),
                "${playlist.playlist.name.replace(" ", "_")}.pls"
            )
            file.parentFile?.mkdirs()
            FileWriter(file).use { it.write(plsContent) }

            ExportResult.Success(file)
        } catch (e: Exception) {
            ExportResult.Failure("Failed to export PLS: ${e.message}")
        }
    }

    /**
     * Export playlist to XSPF format.
     */
    private suspend fun exportToXspf(playlist: PlaylistEntity): ExportResult {
        try {
            val xspfContent = buildString {
                append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                append("<playlist version=\"1\" xmlns=\"http://xspf.org/ns/0/\">\n")
                append("  <title>${playlist.playlist.name}</title>\n")
                append("  <trackList>\n")

                val songs = playlist.playlist.songs
                songs.forEach { playlistSong ->
                    val song = playlistSong.song.song
                    append("    <track>\n")
                    append("      <location>https://youtube.com/watch?v=${song.id}</location>\n")
                    append("      <title>${song.title}</title>\n")
                    // Add artist if available
                    if (song.artists.isNotEmpty()) {
                        append("      <creator>${song.artists[0].name}</creator>\n")
                    }
                    append("    </track>\n")
                }

                append("  </trackList>\n")
                append("</playlist>\n")
            }

            val file = File(
                System.getProperty("java.io.tmpdir"),
                "${playlist.playlist.name.replace(" ", "_")}.xspf"
            )
            file.parentFile?.mkdirs()
            FileWriter(file).use { it.write(xspfContent) }

            ExportResult.Success(file)
        } catch (e: Exception) {
            ExportResult.Failure("Failed to export XSPF: ${e.message}")
        }
    }
}